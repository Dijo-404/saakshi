package saakshi.rider.voice

import android.content.Context
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import saakshi.rider.models.Models
import saakshi.rider.telemetry.Reading
import saakshi.rider.telemetry.Telemetry
import java.io.File

data class Whisper(val encoder: String, val decoder: String, val tokens: String)

fun whisper(files: List<String>): Whisper? {
    fun pick(part: String, ext: String) = files.filter { File(it).name.let { n -> part in n && n.endsWith(ext) } }
        .minWithOrNull(compareBy({ ".int8." !in it }, { it }))
    return Whisper(pick("encoder", ".onnx") ?: return null, pick("decoder", ".onnx") ?: return null, pick("tokens", ".txt") ?: return null)
}

class Stt(private val context: Context) {
    private var lang: String? = null
    private var recognizer: OfflineRecognizer? = null

    fun available(lang: String): Boolean =
        Models.stt(context, lang)?.listFiles()?.map { it.path }?.let(::whisper) != null

    @Synchronized
    fun transcribe(samples: FloatArray, lang: String): String? {
        val r = load(lang) ?: return null
        val started = SystemClock.elapsedRealtime()
        val stream = r.createStream()
        try {
            // sherpa-onnx stops Whisper after 6 tokens per second of audio by default; Tamil and Hindi need about 15,
            // so their transcripts were cut off mid-sentence. The decoder still caps the total at 224 tokens.
            stream.setOption("max_tokens_per_second", "30")
            stream.acceptWaveform(samples, Recorder.RATE)
            r.decode(stream)
            Telemetry.record(Reading("stt", SystemClock.elapsedRealtime() - started, "cpu"))
            return r.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    @Synchronized
    fun release() {
        recognizer?.release()
        recognizer = null
        lang = null
    }

    private fun load(lang: String): OfflineRecognizer? {
        if (lang == this.lang) return recognizer
        release()
        val files = whisper(Models.stt(context, lang)?.listFiles()?.map { it.path }.orEmpty()) ?: return null
        val config = OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = files.encoder,
                    decoder = files.decoder,
                    language = lang,
                    task = "transcribe",
                ),
                tokens = files.tokens,
                numThreads = 2,
            ),
        )
        return OfflineRecognizer(config = config).also {
            recognizer = it
            this.lang = lang
        }
    }
}
