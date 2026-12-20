package saakshi.rider.backup

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import saakshi.rider.BuildConfig
import saakshi.rider.Graph
import saakshi.rider.data.Added
import saakshi.rider.lender.ownCerts
import saakshi.shared.backup.Backup
import saakshi.shared.backup.Problem
import saakshi.shared.backup.Refused
import saakshi.shared.passport.Verifier
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

data class Restored(val added: Added, val demo: Boolean)

/** Backup files for the rider's records (D53). Signed with the passport key, checked like a `.saakshi` file. */
class Vault(private val graph: Graph) {
    private val verifier by lazy { Verifier(Verifier.googleRoots(), graph.app.packageName, ownCerts(graph.app)) { false } }

    /** Returns the number of rows written. */
    suspend fun save(uri: Uri, passphrase: CharArray): Int = withContext(Dispatchers.IO) {
        val tables = graph.store.tables()
        val bytes = Backup.seal(tables, System.currentTimeMillis(), graph.signer, passphrase)
        graph.app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: throw IOException("no output stream")
        tables.values.sumOf { it.size }
    }

    suspend fun restore(uri: Uri, passphrase: CharArray): Restored = withContext(Dispatchers.IO) {
        val bytes = graph.app.contentResolver.openInputStream(uri)?.use(::bounded) ?: throw IOException("no input stream")
        val opened = Backup.open(bytes, passphrase, verifier, System.currentTimeMillis(), allowSoftware = BuildConfig.TOOLS)
        val added = graph.store.restore(opened.tables)
        // A passport on screen was scored without the restored rows.
        graph.issuer.last.value = null
        Restored(added, opened.demo)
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
