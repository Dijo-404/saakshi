package saakshi.rider.earnings

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import saakshi.rider.models.Models
import saakshi.rider.telemetry.Reading
import saakshi.rider.telemetry.Telemetry
import saakshi.shared.earnings.Parsed
import saakshi.shared.earnings.RegexParser

const val IDLE_MS = 120_000L
const val MAX_TOKENS = 40

enum class Accel { NPU, GPU, CPU }

fun order(forceCpu: Boolean): List<Accel> = if (forceCpu) listOf(Accel.CPU) else Accel.entries

fun idle(lastUse: Long, now: Long): Boolean = now - lastUse >= IDLE_MS

// shortcut: ~4 characters per token and the whole call as the denominator, until the API reports decode counts.
fun tokensPerSec(reply: String, ms: Long): Int = ((reply.length + 3) / 4 * 1000 / ms.coerceAtLeast(1)).toInt()

class Gemma(private val context: Context) : Llm {
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var engine: Engine? = null
    private var accel = Accel.CPU
    private var cpuOnly = false
    private var lastUse = 0L

    override suspend fun parse(title: String, text: String): Parsed? = lock.withLock {
        withContext(Dispatchers.IO) {
            if (engine != null && cpuOnly != Telemetry.forceCpu.value) unload()
            val engine = engine ?: load() ?: return@withContext null
            val start = System.nanoTime()
            val reply = runCatching { generate(engine, prompt(title, text)) }
                .onFailure { Log.w(TAG, "inference failed", it) }
                .getOrNull()
            val ms = (System.nanoTime() - start) / 1_000_000
            lastUse = SystemClock.elapsedRealtime()
            scope.launch {
                delay(IDLE_MS)
                lock.withLock { if (idle(lastUse, SystemClock.elapsedRealtime())) unload() }
            }
            if (reply == null) return@withContext Parsed(null, 0, false)
            Telemetry.record(Reading("llm", ms, accel.name, tokensPerSec(reply, ms)))
            RegexParser.acceptLlm(reply, title, text)
        }
    }

    private fun generate(engine: Engine, prompt: String): String =
        engine.createConversation(ConversationConfig(samplerConfig = GREEDY, maxOutputToken = MAX_TOKENS)).use { chat ->
            chat.sendMessage(prompt).contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
        }

    private fun load(): Engine? {
        val model = Models.llm(context) ?: return null
        val force = Telemetry.forceCpu.value
        for (candidate in order(force)) {
            val config = EngineConfig(modelPath = model.path, backend = backend(candidate), cacheDir = context.cacheDir.path)
            val loaded = Engine(config)
            if (runCatching { loaded.initialize() }.onFailure { Log.w(TAG, "$candidate unavailable", it) }.isSuccess) {
                engine = loaded
                accel = candidate
                cpuOnly = force
                return loaded
            }
            runCatching { loaded.close() }.onFailure { Log.w(TAG, "close failed", it) }
        }
        return null
    }

    private fun backend(accel: Accel): Backend = when (accel) {
        Accel.NPU -> Backend.NPU(context.applicationInfo.nativeLibraryDir)
        Accel.GPU -> Backend.GPU()
        Accel.CPU -> Backend.CPU()
    }

    private fun unload() {
        engine?.close()
        engine = null
    }

    private companion object {
        const val TAG = "Gemma"
        val GREEDY = SamplerConfig(1, 1.0, 0.0, 0)
    }
}
