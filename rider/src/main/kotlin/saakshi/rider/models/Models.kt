package saakshi.rider.models

import android.content.Context
import java.io.File

object Models {
    fun dir(context: Context, kind: String): File =
        File(context.getExternalFilesDir("models"), kind).apply { mkdirs() }

    fun llm(context: Context): File? =
        dir(context, "llm").listFiles { f -> f.name.endsWith(".litertlm") }?.maxByOrNull { it.lastModified() }

    fun stt(context: Context, lang: String): File? =
        dir(context, "stt/$lang").takeIf { it.listFiles()?.isNotEmpty() == true }
}
