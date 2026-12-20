package saakshi.rider.backup

import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import saakshi.rider.BuildConfig
import saakshi.rider.Graph
import saakshi.rider.data.Added
import saakshi.rider.lender.ownCerts
import saakshi.shared.backup.Backup
import saakshi.shared.backup.Problem
import saakshi.shared.backup.Refused
import saakshi.shared.passport.Reason
import saakshi.shared.passport.Verifier
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

sealed interface Outcome {
    data object Working : Outcome
    data class Saved(val rows: Int) : Outcome
    data class Restored(val added: Added, val demo: Boolean) : Outcome

    /** [problem] null: the file could not be read or written. */
    data class Failed(val problem: Problem?, val reason: Reason? = null) : Outcome
}

/**
 * Backup files for the rider's records (D53). Signed with the passport key, checked like a `.saakshi` file.
 * Runs in its own scope so leaving Settings or rotating the phone neither cancels the work nor loses the result.
 */
class Vault(private val graph: Graph) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val verifier by lazy { Verifier(Verifier.googleRoots(), graph.app.packageName, ownCerts(graph.app)) { false } }
    private val _state = MutableStateFlow<Outcome?>(null)
    val state: StateFlow<Outcome?> = _state.asStateFlow()

    fun save(uri: Uri, passphrase: CharArray) = run(passphrase) {
        try {
            val tables = graph.store.tables()
            val bytes = Backup.seal(tables, System.currentTimeMillis(), graph.signer, passphrase)
            // Restore reads at most MAX_BYTES, so a larger file could never come back.
            if (bytes.size > MAX_BYTES) throw IOException("backup too large")
            graph.app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: throw IOException("no output stream")
            Outcome.Saved(tables.values.sumOf { it.size })
        } catch (e: Exception) {
            delete(uri)
            throw e
        }
    }

    fun restore(uri: Uri, passphrase: CharArray) = run(passphrase) {
        val bytes = graph.app.contentResolver.openInputStream(uri)?.use(::bounded) ?: throw IOException("no input stream")
        val opened = Backup.open(bytes, passphrase, verifier, System.currentTimeMillis(), allowSoftware = BuildConfig.TOOLS)
        val added = try {
            graph.store.restore(opened.tables, opened.demo, opened.subject)
        } catch (e: IllegalArgumentException) {
            // Signed, but a row that does not decode (also SerializationException).
            throw Refused(Problem.UNREADABLE)
        }
        // A passport on screen was scored without the restored rows.
        graph.issuer.last.value = null
        Outcome.Restored(added, opened.demo)
    }

    /** The user cancelled after the picker made an empty file. */
    fun discard(uri: Uri) {
        scope.launch { delete(uri) }
    }

    private fun run(passphrase: CharArray, block: suspend () -> Outcome) {
        if (_state.value == Outcome.Working) {
            passphrase.fill(' ')
            return
        }
        _state.value = Outcome.Working
        scope.launch {
            _state.value = try {
                block()
            } catch (e: Exception) {
                Log.w("Backup", "backup failed", e)
                (e as? Refused)?.let { Outcome.Failed(it.problem, it.reason) } ?: Outcome.Failed(null)
            } finally {
                passphrase.fill(' ')
            }
        }
    }

    private fun delete(uri: Uri) {
        runCatching { DocumentsContract.deleteDocument(graph.app.contentResolver, uri) }
    }

    // Not readNBytes: that needs API 33.
    private fun bounded(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) return out.toByteArray()
            out.write(buf, 0, n)
            if (out.size() > MAX_BYTES) throw Refused(Problem.UNREADABLE)
        }
    }

    private companion object {
        const val MAX_BYTES = 32 * 1024 * 1024
    }
}
