package saakshi.rider.replay

import kotlinx.coroutines.flow.StateFlow
import saakshi.rider.Graph

data class ReplayState(val running: Boolean = false, val percent: Int = 0)

class Replay(private val graph: Graph) {
    val state: StateFlow<ReplayState> get() = TODO()

    fun start(speed: Int) {
        TODO()
    }

    fun stop() {
        TODO()
    }

    suspend fun loadHistory() {
        TODO()
    }
}
