package saakshi.rider.replay

import saakshi.rider.telemetry.Stats
import saakshi.rider.BuildConfig
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import saakshi.rider.Graph
import saakshi.rider.data.PayoutRow
import saakshi.rider.data.SegmentRow
import saakshi.rider.shift.Pipeline
import saakshi.shared.replay.History
import saakshi.shared.replay.LogCsv

data class ReplayState(val running: Boolean = false, val percent: Int = 0)

class Replay(private val graph: Graph) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(ReplayState())
    val state: StateFlow<ReplayState> = _state.asStateFlow()
    private var job: Job? = null

    fun start(speed: Int) {
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = ReplayState(running = true)
            val stats = if (BuildConfig.TOOLS) launch { Stats.sample(graph.app) } else null
            try {
                run(speed.coerceIn(1, 20))
            } finally {
                stats?.cancel()
                _state.value = _state.value.copy(running = false)
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    private suspend fun run(speed: Int) {
        val rows = graph.app.assets.open(ASSET).bufferedReader().useLines { LogCsv.parse(it).toList() }
        if (rows.isEmpty()) return
        val first = rows.first().sample.t
        val shift = System.currentTimeMillis() - rows.last().sample.t
        val pipeline = Pipeline(graph, demo = true)
        val began = SystemClock.elapsedRealtime()
        var paced = first
        try {
            rows.forEachIndexed { i, row ->
                val t = row.sample.t
                if (t - paced >= STEP_MS) {
                    paced = t
                    pipeline.save()
                    _state.value = ReplayState(running = true, percent = i * 100 / rows.size)
                    delay((t - first) / speed - (SystemClock.elapsedRealtime() - began))
                }
                row.fix?.let { pipeline.fix(it.copy(t = it.t + shift)) }
                pipeline.sample(row.sample.copy(t = t + shift))
            }
            _state.value = ReplayState(running = true, percent = 100)
        } finally {
            withContext(NonCancellable) { pipeline.close(rows.last().sample.t + shift) }
        }
    }

    suspend fun loadHistory() {
        withContext(Dispatchers.Default) { history() }
    }

    private suspend fun history() {
        val (segments, payouts) = History.generate(System.currentTimeMillis())
        if (segments.isNotEmpty()) {
            val have = graph.store.segments(segments.first().start, segments.last().end).first()
                .filter { it.demo }.map { it.start }.toSet()
            graph.store.addSegments(
                segments.filter { it.start !in have }.map { SegmentRow(start = it.start, end = it.end, kind = it.kind.name, demo = true, distanceM = it.distanceM) },
            )
        }
        graph.store.addPayouts(
            payouts.map {
                PayoutRow(
                    time = it.time, amountPaise = it.amountPaise, kind = it.kind.name, sourcePkg = it.sourcePkg,
                    status = PayoutRow.CONFIRMED, demo = true, dedupe = "${it.time}:${it.kind}:${it.amountPaise}",
                )
            },
        )
    }

    private companion object {
        const val ASSET = "demo-ride.csv"
        const val STEP_MS = 1_000L
    }
}
