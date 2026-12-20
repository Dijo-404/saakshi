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
import com.google.ai.edge.litertlm.ThinkingConfig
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

/** [broken]: accelerators that loaded but then failed at inference (e.g. an OpenCL kernel this GPU cannot run); CPU is never skipped. */
fun order(forceCpu: Boolean, broken: Set<Accel> = emptySet()): List<Accel> =
    (if (forceCpu) listOf(Accel.CPU) else Accel.entries).filter { it == Accel.CPU || it !in broken }

fun idle(lastUse: Long, now: Long): Boolean = now - lastUse >= IDLE_MS

// shortcut: ~4 characters per token and the whole call as the denominator, until the API reports decode counts.
fun tokensPerSec(reply: String, ms: Long): Int = ((reply.length + 3) / 4 * 1000 / ms.coerceAtLeast(1)).toInt()

class Gemma(private val context: Context) : Llm {
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var engine: Engine? = null
    private var accel = Accel.CPU
    private var cpuOnly = false
    private val broken = mutableSetOf<Accel>()
    private var lastUse = 0L

    override suspend fun parse(title: String, text: String): Parsed? =
        infer(prompt(title, text), MAX_TOKENS)?.fold({ RegexParser.acceptLlm(it, title, text) }, { Parsed(null, 0, false) })

    override suspend fun generate(prompt: String, maxTokens: Int): String? = infer(prompt, maxTokens)?.getOrNull()

    private suspend fun infer(prompt: String, maxTokens: Int): Result<String>? = lock.withLock {
        withContext(Dispatchers.IO) {
            if (engine != null && cpuOnly != Telemetry.forceCpu.value) unload()
            var engine = engine ?: load() ?: return@withContext null
            var start = System.nanoTime()
            var reply = runCatching { chat(engine, prompt, maxTokens) }
                .onFailure { Log.w(TAG, "inference failed on $accel", it) }
            if (reply.isFailure && accel != Accel.CPU) {
                // Loaded is not the same as works: fall back to the next accelerator for the rest of this process.
                broken += accel
                unload()
                engine = load() ?: return@withContext reply
                start = System.nanoTime()
                reply = runCatching { chat(engine, prompt, maxTokens) }
                    .onFailure { Log.w(TAG, "inference failed on $accel", it) }
            }
            val ms = (System.nanoTime() - start) / 1_000_000
            lastUse = SystemClock.elapsedRealtime()
            scope.launch {
                delay(IDLE_MS)
                lock.withLock { if (idle(lastUse, SystemClock.elapsedRealtime())) unload() }
            }
            reply.onSuccess { Telemetry.record(Reading("llm", ms, accel.name, tokensPerSec(it, ms))) }
        }
    }

    private fun chat(engine: Engine, prompt: String, maxTokens: Int): String =
        // Thinking models (Qwen3) otherwise spend the whole token budget in the thought channel and return no text.
        engine.createConversation(ConversationConfig(samplerConfig = GREEDY, maxOutputToken = maxTokens, thinkingConfig = NO_THINKING)).use { chat ->
            chat.sendMessage(prompt).contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
        }

    private fun load(): Engine? {
        val model = Models.llm(context) ?: return null
        val force = Telemetry.forceCpu.value
        for (candidate in order(force, broken)) {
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
        val NO_THINKING = ThinkingConfig(enableThinking = false)
    }
}
