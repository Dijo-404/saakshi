package saakshi.rider.shift

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import saakshi.rider.Graph
import saakshi.rider.data.IntegrityRow
import saakshi.rider.data.SegmentRow
import saakshi.shared.integrity.Monitor
import saakshi.shared.model.CaptureMode
import saakshi.shared.model.IntegrityEvent
import saakshi.shared.model.IntegrityType
import saakshi.shared.shift.Classifier
import saakshi.shared.shift.Fix
import saakshi.shared.shift.Motion
import saakshi.shared.shift.Odometer
import saakshi.shared.shift.Resampler
import saakshi.shared.shift.Sample
import saakshi.shared.shift.Segmenter
import saakshi.shared.shift.Smoother
import saakshi.shared.shift.Span
import saakshi.shared.shift.Window
import saakshi.shared.shift.Windower
import kotlin.math.abs
import kotlin.math.roundToInt

interface Sink {
    suspend fun integrity(rows: List<IntegrityRow>)
    suspend fun segments(from: Long, demo: Boolean, rows: List<SegmentRow>)
}

/** Not thread-safe: drive it from one coroutine at a time. */
class Pipeline(
    private val classifier: Classifier,
    private val sink: Sink,
    private val demo: Boolean,
    private val stillIsWork: () -> Boolean = { false },
) {
    constructor(graph: Graph, demo: Boolean) : this(Live(graph), StoreSink(graph), demo, { graph.prefs.work.mode != CaptureMode.MOTION })

    private class Live(private val graph: Graph) : Classifier {
        override val name get() = graph.classifier.name
        override fun classify(window: Window) = graph.classifier.classify(window)
    }

    private val resampler = Resampler(25)
    private var windower = Windower()
    private val smoother = Smoother()
    private val monitor = Monitor(demo)
    private val odometer = Odometer()
    private val steps = ArrayList<Pair<Long, Long>>()
    private val spans = ArrayList<Span>()
    private val fixes = ArrayList<Fix>()
    private val events = ArrayList<IntegrityRow>()
    private var lastFix: Fix? = null
    private var lastSample: Long? = null

    private val _motion = MutableStateFlow<Motion?>(null)
    val motion: StateFlow<Motion?> = _motion.asStateFlow()

    fun sample(sample: Sample) {
        for (s in resampler.push(sample)) {
            if (lastSample.let { it != null && s.t - it > GAP_MS }) {
                close(smoother.flush())
                windower = Windower()
                _motion.value = null
            }
            lastSample = s.t
            val window = windower.push(s, lastFix?.takeIf { abs(s.t - it.t) <= FIX_AGE_MS }?.speedMps) ?: continue
            close(smoother.push(window, classifier.classify(window)))
            _motion.value = smoother.open()?.motion
        }
    }

    fun fix(fix: Fix) {
        val flagged = monitor.onFix(fix, _motion.value)
        events += flagged.map(::row)
        val metres = odometer.step(fix, teleport = flagged.any { it.type == IntegrityType.TELEPORT })
        if (metres > 0) steps += fix.t to metres
        val bare = fix.copy(lat = null, lon = null)
        fixes += bare
        lastFix = bare
    }

    suspend fun save(open: Boolean = true) {
        if (events.isNotEmpty()) {
            sink.integrity(events.toList())
            events.clear()
        }
        val all = spans + listOfNotNull(smoother.open()?.let(::gnss))
        if (all.isEmpty()) return
        val rows = Segmenter.label(all, open, stillIsWork()).map { (s, kind, provisional) ->
            SegmentRow(
                start = s.start, end = s.end, kind = kind.name, provisional = provisional,
                speedKmh = s.speedKmh, accuracyM = s.accuracyM, fixes = s.fixes, demo = demo, distanceM = s.distanceM,
            )
        }
        sink.segments(all.first().start, demo, rows)
    }

    suspend fun close(now: Long) {
        events += monitor.flush(now).map(::row)
        close(smoother.flush())
        _motion.value = null
        save(open = false)
    }

    private fun close(closed: List<Span>) {
        if (closed.isEmpty()) return
        spans += closed.map(::gnss)
        val end = closed.last().end
        fixes.removeAll { it.t < end }
        steps.removeAll { it.first < end }
    }

    private fun gnss(span: Span): Span {
        val inside = fixes.filter { it.t >= span.start && it.t < span.end }
        if (inside.isEmpty()) return span
        return span.copy(
            distanceM = steps.filter { it.first >= span.start && it.first < span.end }.sumOf { it.second },
            speedKmh = median(inside.map { it.speedMps * 3.6f }),
            accuracyM = median(inside.map { it.accuracyM }),
            fixes = inside.size,
        )
    }

    private fun median(values: List<Float>) = values.sorted()[values.size / 2].roundToInt()

    private fun row(e: IntegrityEvent) = IntegrityRow(time = e.time, type = e.type.name, minutes = e.minutes, demo = e.demo)

    private class StoreSink(private val graph: Graph) : Sink {
        override suspend fun integrity(rows: List<IntegrityRow>) = graph.store.addIntegrity(rows)
        override suspend fun segments(from: Long, demo: Boolean, rows: List<SegmentRow>) =
            graph.store.replaceSegments(from, demo, rows)
    }

    private companion object {
        const val FIX_AGE_MS = 30_000L
        const val GAP_MS = 1_000L
    }
}
