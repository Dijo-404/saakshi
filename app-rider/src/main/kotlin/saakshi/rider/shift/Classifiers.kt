package saakshi.rider.shift

import android.content.Context
import android.util.Log
import saakshi.shared.shift.Classifier
import saakshi.shared.shift.Heuristic

object Classifiers {
    private val MODEL = Regex("activity_v(\\d+)\\.tflite")

    fun load(context: Context): Classifier {
        val newest = context.assets.list(DIR).orEmpty()
            .mapNotNull { name -> MODEL.matchEntire(name)?.let { it.groupValues[1].toInt() to name } }
            .maxByOrNull { it.first }?.second
            ?: return Heuristic()
        return runCatching { Cnn.open(context.assets, DIR, newest) }
            .onFailure { Log.w("Classifiers", "model $newest failed, using heuristic", it) }
            .getOrElse { Heuristic() }
    }

    private const val DIR = "models"
}
