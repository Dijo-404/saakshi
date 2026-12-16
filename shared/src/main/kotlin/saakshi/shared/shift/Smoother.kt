package saakshi.shared.shift

class Smoother(val votes: Int = 5, val minMs: Long = 30_000) {
    fun push(window: Window, motion: Motion): List<Span> = TODO()

    fun open(): Span? = TODO()

    fun flush(): List<Span> = TODO()
}
