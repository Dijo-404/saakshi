package saakshi.check

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status
import saakshi.shared.passport.Verdict
import saakshi.shared.passport.Verifier

data class Outcome(val verdict: Verdict, val ms: Long, val at: Long)

class Check(context: Context) {
    private val prefs = context.getSharedPreferences("check", Context.MODE_PRIVATE)
    private val verifier by lazy {
        Verifier(Verifier.googleRoots(), RIDER_PKG, pins(BuildConfig.RIDER_CERT_SHA256), ::isKnown)
    }

    suspend fun run(text: String): Outcome = withContext(Dispatchers.Default) {
        val v = verifier
        val at = System.currentTimeMillis()
        val start = System.nanoTime()
        val verdict = runCatching { v.verify(text.trim(), at) }
            .getOrElse { Verdict(Status.INVALID, Reason.UNREADABLE) }
        val ms = (System.nanoTime() - start) / 1_000_000
        if (verdict.status == Status.VALID && verdict.attestedNow) verdict.subject?.let(::remember)
        Outcome(verdict, ms, at)
    }

    private fun known(): Set<String> = prefs.getStringSet(KEY, emptySet()).orEmpty()

    private fun isKnown(subject: String) = subject in known()

    private fun remember(subject: String) = prefs.edit { putStringSet(KEY, known() + subject) }

    private companion object {
        const val RIDER_PKG = "in.saakshi.rider"
        const val KEY = "subjects"
    }
}

fun pins(csv: String): List<ByteArray> = csv.split(',')
    .map { it.filter(Char::isLetterOrDigit) }
    .filter { it.isNotEmpty() }
    .map { it.hexToByteArray() }
