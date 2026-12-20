package saakshi.rider.lender

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.edit
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import saakshi.rider.data.CheckRow
import saakshi.rider.data.Store
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Status
import saakshi.shared.passport.Verdict
import saakshi.shared.passport.Verifier

data class Outcome(val verdict: Verdict, val ms: Long, val at: Long, val file: Boolean = false)

/** Input that could not be read at all: a picking mistake, not a forged passport. */
val Outcome.notPassport get() = verdict.reason == Reason.UNREADABLE

// One app signs and verifies, so "the genuine app" is whatever package and signing cert this install has.
class Check(private val context: Context, private val store: () -> Store) {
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
        // An expired file still proved its key, so later QR scans of that rider can go green.
        if (verdict.status in setOf(Status.VALID, Status.EXPIRED) && verdict.attestedNow) verdict.subject?.let(::remember)
        // A full .saakshi file is JSON; a QR carries the compact form.
        Outcome(verdict, ms, at, file = text.trimStart().startsWith("{")).also { o ->
            if (o.notPassport) return@also
            // History is a convenience: a storage failure must not hide the verdict.
            runCatching { store().addCheck(historyRow(o), KEEP_CHECKS) }.onFailure { Log.w("Check", "history not saved", it) }
        }
    }

    // The store opens the database, which unwraps its key, so keep that off the main thread.
    fun history(): Flow<List<CheckRow>> = flow { emitAll(store().checks()) }.flowOn(Dispatchers.IO)

    suspend fun clearHistory() = withContext(Dispatchers.IO) { store().clearChecks() }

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
