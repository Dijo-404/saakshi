package saakshi.rider.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CompletableDeferred
import java.util.Locale

class Speaker(context: Context) {
    private val ready = CompletableDeferred<Boolean>()
    private val tts = TextToSpeech(context.applicationContext) { ready.complete(it == TextToSpeech.SUCCESS) }

    suspend fun speak(text: String, lang: String): Boolean {
        if (!ready.await()) return false
        if (tts.setLanguage(Locale.forLanguageTag("$lang-IN")) < TextToSpeech.LANG_AVAILABLE) return false
        val voice = tts.voice ?: return false
        if (voice.isNetworkConnectionRequired || TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED in voice.features.orEmpty()) return false
        return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "answer") == TextToSpeech.SUCCESS
    }

    fun shutdown() = tts.shutdown()
}
