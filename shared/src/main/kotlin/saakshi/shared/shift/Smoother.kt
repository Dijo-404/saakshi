package saakshi.shared.shift

class Smoother(val votes: Int = 5, val minMs: Long = 30_000) {
    private val recent = ArrayDeque<Motion>()
    private var current: Span? = null
    private var candidate: Span? = null

    fun push(window: Window, motion: Motion): List<Span> {
        recent.addLast(motion)
        if (recent.size > votes) recent.removeFirst()
        val cur = current
        if (cur == null) {
            current = Span(window.start, window.end, motion)
            return emptyList()
        }
        val cand = candidate
        val label = vote(cand?.motion ?: cur.motion)
        when {
            cand == null && label == cur.motion -> current = cur.copy(end = window.end)
            cand == null -> candidate = Span(cur.end, window.end, label)
            label == cand.motion -> candidate = cand.copy(end = window.end)
            label == cur.motion -> {
                current = cur.copy(end = window.end)
                candidate = null
            }
            else -> {
                current = cur.copy(end = cand.end)
                candidate = Span(cand.end, window.end, label)
            }
        }
        val next = candidate ?: return emptyList()
        if (next.end - next.start < minMs) return emptyList()
        val closed = current ?: return emptyList()
        current = next
        candidate = null
        return listOf(closed)
    }

    fun open(): Span? = current?.let { cur -> candidate?.let { cur.copy(end = it.end) } ?: cur }

    fun flush(): List<Span> {
        val last = open()
        current = null
        candidate = null
        recent.clear()
        return listOfNotNull(last)
    }

    private fun vote(previous: Motion): Motion {
        val counts = recent.groupingBy { it }.eachCount()
        val top = counts.values.max()
        val tied = counts.filterValues { it == top }.keys
        return if (previous in tied) previous else recent.last { it in tied }
    }
}
