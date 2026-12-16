package saakshi.rider.shift

import android.annotation.SuppressLint
import android.content.res.AssetManager
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import org.json.JSONArray
import org.json.JSONObject
import saakshi.shared.shift.Classifier
import saakshi.shared.shift.Motion
import saakshi.shared.shift.Window

class Cnn private constructor(
    private val model: CompiledModel,
    accelerator: Accelerator,
    private val mean: FloatArray,
    private val std: FloatArray,
    private val labels: List<Motion>,
) : Classifier {
    override val name = "cnn-${accelerator.name.lowercase()}"

    private val inputs = model.createInputBuffers()
    private val outputs = model.createOutputBuffers()

    // Graph.classifier is shared by the shift service and replay.
    @Synchronized
    override fun classify(window: Window): Motion {
        val n = window.data[0].size
        val input = FloatArray(window.data.size * n)
        window.data.forEachIndexed { c, channel ->
            for (i in 0 until n) input[c * n + i] = (channel[i] - mean[c]) / std[c]
        }
        inputs[0].writeFloat(input)
        model.run(inputs, outputs)
        val p = outputs[0].readFloat()
        return labels[p.indices.maxBy { p[it] }]
    }

    companion object {
        fun open(assets: AssetManager, dir: String, file: String, forceCpu: Boolean): Cnn {
            val norm = JSONObject(assets.open("$dir/norm.json").bufferedReader().use { it.readText() })
            val labels = JSONArray(assets.open("$dir/labels.json").bufferedReader().use { it.readText() })
            val (model, accelerator) = compile(assets, "$dir/$file", forceCpu)
            return Cnn(
                model, accelerator,
                floats(norm.getJSONArray("mean")), floats(norm.getJSONArray("std")),
                List(labels.length()) { Motion.valueOf(labels.getString(it)) },
            )
        }

        // Without disabling fallback an NPU/GPU request can silently run on CPU and mislabel the accelerator.
        @SuppressLint("RestrictedApi")
        private fun compile(assets: AssetManager, path: String, forceCpu: Boolean): Pair<CompiledModel, Accelerator> {
            var error: Exception? = null
            val order = if (forceCpu) listOf(Accelerator.CPU) else listOf(Accelerator.NPU, Accelerator.GPU, Accelerator.CPU)
            for (acc in order) {
                try {
                    val options = CompiledModel.Options(acc).apply { if (acc != Accelerator.CPU) disableAutoFallbackToCpu() }
                    return CompiledModel.create(assets, path, options) to acc
                } catch (e: Exception) {
                    error = e
                }
            }
            throw error!!
        }

        private fun floats(a: JSONArray) = FloatArray(a.length()) { a.getDouble(it).toFloat() }
    }
}
