package saakshi.shared.shift

import org.junit.Assert.assertTrue
import org.junit.Test
import saakshi.shared.replay.LogCsv
import java.io.File
import java.util.Locale
import java.util.TreeMap
import kotlin.math.abs

// docs/baseline.md: the shipped Heuristic vs a speed-only threshold, per window, on the SYNTHETIC demo ride. Writes build/baseline/classifier.md.
class BaselineTest {
    // Plain baseline: GNSS speed alone. Same 4 m/s vehicle cut as Heuristic, so the difference is what the IMU adds.
    private object SpeedOnly : Classifier {
        override val name = "speed-only"
        override fun classify(window: Window): Motion {
            val speed = window.speedMps ?: return Motion.STATIONARY
            return when {
                speed >= 4f -> Motion.VEHICLE
                speed >= 0.5f -> Motion.WALKING
                else -> Motion.STATIONARY
            }
        }
    }

    private class Labelled(val window: Window, val truth: Motion)

    // Mirrors Pipeline: 25 Hz resample, 5 s windows, the last fix's speed if it is at most 30 s old.
    private fun windows(lines: List<String>, gps: Boolean): List<Labelled> {
        val labels = TreeMap<Long, Motion>()
        for (line in lines.drop(1)) {
            val c = line.split(',')
            labels[c[0].toLong()] = Motion.valueOf(c[10])
        }
        val resampler = Resampler(25)
        val windower = Windower()
        var lastFix: Fix? = null
        val out = ArrayList<Labelled>()
        for (row in LogCsv.parse(lines.asSequence())) {
            if (gps) row.fix?.let { lastFix = it }
            for (s in resampler.push(row.sample)) {
                val w = windower.push(s, lastFix?.takeIf { abs(s.t - it.t) <= 30_000 }?.speedMps) ?: continue
                val first = labels.floorEntry(w.start)!!.value
                val last = labels.floorEntry(w.end)!!.value
                if (first == last) out += Labelled(w, first) // windows across a phase change have no single truth
            }
        }
        return out
    }

    private fun rows(condition: String, data: List<Labelled>, c: Classifier): String {
        val predicted = data.map { c.classify(it.window) }
        val f1s = Motion.entries.map { m ->
            val tp = data.indices.count { data[it].truth == m && predicted[it] == m }
            val fp = data.indices.count { data[it].truth != m && predicted[it] == m }
            val fn = data.indices.count { data[it].truth == m && predicted[it] != m }
            if (tp == 0) 0.0 else 2.0 * tp / (2 * tp + fp + fn)
        }
        val correct = data.indices.count { data[it].truth == predicted[it] }
        return "| $condition | ${c.name} | ${data.size} | ${f(f1s[0])} | ${f(f1s[1])} | ${f(f1s[2])} | ${f(f1s.average())} | $correct/${data.size} |"
    }

    @Test
    fun classifierTables() {
        // BASELINE_DATASET=dir of `ml/synth.py --dataset` sessions (rotated phones, four positions and vehicles); default the demo ride.
        val files = System.getenv("BASELINE_DATASET")?.let { dir -> File(dir).listFiles { f -> f.extension == "csv" }!!.sorted() }
            ?: listOf(File("../ml/data/sample/demo-ride.csv"))
        val sessions = files.map { it.readLines() }
        val withGps = sessions.flatMap { windows(it, gps = true) }
        val noGps = sessions.flatMap { windows(it, gps = false) }
        assertTrue(withGps.isNotEmpty() && withGps.size == noGps.size)
        val counts = Motion.entries.joinToString { m -> "$m ${withGps.count { it.truth == m }}" }

        val report = buildString {
            appendLine("Data: ${files.joinToString { it.name }} (SYNTHETIC, ml/synth.py)")
            appendLine("Windows per class: $counts")
            appendLine()
            appendLine("| GNSS | Classifier | Windows | F1 VEHICLE | F1 WALKING | F1 STATIONARY | Macro F1 | Correct |")
            appendLine("|---|---|---|---|---|---|---|---|")
            for ((condition, data) in listOf("As logged (fix every 5 s)" to withGps, "None (location off or indoors)" to noGps)) {
                appendLine(rows(condition, data, Heuristic()))
                appendLine(rows(condition, data, SpeedOnly))
            }
        }
        File("build/baseline").mkdirs()
        File(if (files.size == 1) "build/baseline/classifier.md" else "build/baseline/classifier-dataset.md").writeText(report)
        println(report)
    }

    private fun f(x: Double) = String.format(Locale.ROOT, "%.3f", x)
}
