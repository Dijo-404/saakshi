package saakshi.rider.models

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.annotation.StringRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import saakshi.rider.R
import java.io.File
import java.io.IOException

enum class Target(val kind: String, @param:StringRes val label: Int) {
    LLM("llm", R.string.models_llm),
    STT_EN("stt/en", R.string.models_stt_en),
    STT_TA("stt/ta", R.string.models_stt_ta),
    STT_HI("stt/hi", R.string.models_stt_hi),
    ;

    fun wants(name: String): Boolean = '/' !in name && !name.startsWith(".") && when (this) {
        LLM -> name.endsWith(".litertlm")
        else -> name.endsWith("tokens.txt") || (name.endsWith(".onnx") && ("encoder" in name || "decoder" in name || "joiner" in name))
    }

    fun complete(names: List<String>): Boolean = when (this) {
        LLM -> names.isNotEmpty()
        else -> names.none { "joiner" in it } && listOf("encoder", "decoder", "tokens").all { part -> names.any { part in it } }
    }
}

data class Entry(val uri: Uri, val name: String, val size: Long)

object Import {
    private const val MARGIN = 64L shl 20

    fun fits(needed: Long, free: Long): Boolean = needed + MARGIN <= free

    suspend fun list(context: Context, tree: Uri, target: Target): List<Entry> = withContext(Dispatchers.IO) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_MIME_TYPE)
        buildList {
            context.contentResolver.query(children, columns, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    if (c.getString(3) == Document.MIME_TYPE_DIR || !target.wants(name)) continue
                    add(Entry(DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)), name, c.getLong(2)))
                }
            }
        }
    }

    // Files land in a temp dir first so a half-copied model never appears where the loaders look.
    suspend fun copy(context: Context, files: List<Entry>, target: Target, progress: (Long) -> Unit) = withContext(Dispatchers.IO) {
        val dest = Models.dir(context, target.kind)
        val tmp = Models.dir(context, ".part").apply { deleteRecursively(); mkdirs() }
        try {
            var done = 0L
            val buf = ByteArray(1 shl 20)
            files.forEach { e ->
                val input = context.contentResolver.openInputStream(e.uri) ?: throw IOException("cannot open ${e.name}")
                input.use {
                    File(tmp, e.name).outputStream().use { out ->
                        while (true) {
                            ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (tmp.usableSpace < MARGIN) throw IOException("disk full")
                            progress(done)
                        }
                    }
                }
            }
            if (target != Target.LLM) dest.listFiles()?.forEach { it.delete() }
            files.forEach {
                val to = File(dest, it.name).apply { delete() }
                if (!File(tmp, it.name).renameTo(to)) throw IOException("cannot move ${it.name}")
            }
        } finally {
            tmp.deleteRecursively()
        }
    }
}
