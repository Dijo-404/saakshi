package saakshi.rider.lender

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// A passport file is a few KB; the cap keeps a wrong file from exhausting memory or the saved state.
private const val MAX_CHARS = 128 * 1024

suspend fun readShared(context: Context, intent: Intent): String? = when (intent.action) {
    Intent.ACTION_VIEW -> intent.data?.let { readUri(context, it) }
    Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        ?.let { readUri(context, it) } ?: intent.getStringExtra(Intent.EXTRA_TEXT)?.take(MAX_CHARS)
    else -> null
}

suspend fun readUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(MAX_CHARS)
            var n = 0
            while (n < MAX_CHARS) {
                val read = stream.read(buf, n, MAX_CHARS - n)
                if (read < 0) break
                n += read
            }
            buf.decodeToString(0, n)
        }
    }.getOrNull()
}
