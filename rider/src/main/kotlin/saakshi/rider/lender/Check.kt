package saakshi.rider.lender

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status
import saakshi.shared.passport.Verdict
import saakshi.shared.passport.Verifier
import java.security.MessageDigest

data class Outcome(val verdict: Verdict, val ms: Long, val at: Long)

// One app signs and verifies, so "the genuine app" is whatever package and signing cert this install has.
class Check(private val context: Context) {
    private val prefs = context.getSharedPreferences("check", Context.MODE_PRIVATE)
    private val verifier by lazy {
        Verifier(Verifier.googleRoots(), context.packageName, ownCerts(context), ::isKnown)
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

    fun forget() = prefs.edit { clear() }

    private fun known(): Set<String> = prefs.getStringSet(KEY, emptySet()).orEmpty()

    private fun isKnown(subject: String) = subject in known()

    private fun remember(subject: String) = prefs.edit { putStringSet(KEY, known() + subject) }

    private companion object {
        const val KEY = "subjects"
    }
}

fun ownCerts(context: Context): List<ByteArray> {
    val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
        ?: return emptyList()
    val signers = if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
    return signers.map { MessageDigest.getInstance("SHA-256").digest(it.toByteArray()) }
}
