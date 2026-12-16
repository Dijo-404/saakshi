package saakshi.rider.shift

import android.content.Context
import android.util.Log
import saakshi.rider.telemetry.Reading
import saakshi.rider.telemetry.Telemetry
import saakshi.shared.shift.Classifier
import saakshi.shared.shift.Heuristic
import saakshi.shared.shift.Motion
import saakshi.shared.shift.Window

object Classifiers {
    private val MODEL = Regex("activity_v(\\d+)\\.tflite")

    fun load(context: Context, forceCpu: Boolean): Classifier {
        val newest = context.assets.list(DIR).orEmpty()
            .mapNotNull { name -> MODEL.matchEntire(name)?.let { it.groupValues[1].toInt() to name } }
            .maxByOrNull { it.first }?.second
        val inner = newest?.let {
            runCatching { Cnn.open(context.assets, DIR, it, forceCpu) }
                .onFailure { e -> Log.w("Classifiers", "model $it failed, using heuristic", e) }
                .getOrNull()
        } ?: Heuristic()
        return Timed(inner)
    }

    private const val DIR = "models"
}

private class Timed(private val inner: Classifier) : Classifier by inner {
    override fun classify(window: Window): Motion {
        val start = System.nanoTime()
        return inner.classify(window).also {
            Telemetry.record(Reading("classifier", (System.nanoTime() - start) / 1_000_000, inner.name))
        }
    }
}
