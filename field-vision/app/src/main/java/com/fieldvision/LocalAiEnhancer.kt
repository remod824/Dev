package com.fieldvision

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Offline ESRGAN super-resolution runner.
 * The bundled model is optional at development time; the UI can report unavailable.
 * It only enhances rendered pixels, never sensor values or inferred RF measurements.
 */
class LocalAiEnhancer(context: Context) : AutoCloseable {
    private val interpreter: Interpreter? = try {
        val modelFile = File(context.filesDir, "esrgan.tflite")
        if (!modelFile.exists()) {
            context.assets.open("esrgan.tflite").use { input ->
                FileOutputStream(modelFile).use { output -> input.copyTo(output) }
            }
        }
        Interpreter(modelFile, Interpreter.Options().apply { setNumThreads(3) })
    } catch (e: Exception) {
        Log.w("FieldVisionAI", "Local ESRGAN model is not bundled or could not load", e)
        null
    }

    fun isReady(): Boolean = interpreter != null

    /** Runs one RGB image through the local model. Returns null if unavailable/unsupported. */
    fun enhance(source: Bitmap): Bitmap? {
        val model = interpreter ?: return null
        return try {
            val inputTensor = model.getInputTensor(0)
            val inputShape = inputTensor.shape()
            require(inputShape.size == 4 && inputShape[0] == 1 && inputShape[3] == 3)
            val inH = inputShape[1]
            val inW = inputShape[2]
            val scaled = Bitmap.createScaledBitmap(source, inW, inH, true)
            val pixels = IntArray(inW * inH)
            scaled.getPixels(pixels, 0, inW, 0, 0, inW, inH)
            val input = ByteBuffer.allocateDirect(inputTensor.numBytes()).order(ByteOrder.nativeOrder())
            when (inputTensor.dataType()) {
                org.tensorflow.lite.DataType.FLOAT32 -> {
                    for (p in pixels) {
                        input.putFloat(((p shr 16) and 255) / 255f)
                        input.putFloat(((p shr 8) and 255) / 255f)
                        input.putFloat((p and 255) / 255f)
                    }
                }
                org.tensorflow.lite.DataType.UINT8 -> {
                    for (p in pixels) {
                        input.put(((p shr 16) and 255).toByte())
                        input.put(((p shr 8) and 255).toByte())
                        input.put((p and 255).toByte())
                    }
                }
                else -> return null
            }
            input.rewind()
            val outTensor = model.getOutputTensor(0)
            val outShape = outTensor.shape()
            require(outShape.size == 4 && outShape[0] == 1 && outShape[3] == 3)
            val outH = outShape[1]
            val outW = outShape[2]
            val output = ByteBuffer.allocateDirect(outTensor.numBytes()).order(ByteOrder.nativeOrder())
            model.run(input, output)
            output.rewind()
            val outPixels = IntArray(outW * outH)
            when (outTensor.dataType()) {
                org.tensorflow.lite.DataType.FLOAT32 -> {
                    for (i in outPixels.indices) {
                        val r = (output.float * 255f).toInt().coerceIn(0, 255)
                        val g = (output.float * 255f).toInt().coerceIn(0, 255)
                        val b = (output.float * 255f).toInt().coerceIn(0, 255)
                        outPixels[i] = android.graphics.Color.rgb(r, g, b)
                    }
                }
                org.tensorflow.lite.DataType.UINT8 -> {
                    for (i in outPixels.indices) {
                        val r = output.get().toInt() and 255
                        val g = output.get().toInt() and 255
                        val b = output.get().toInt() and 255
                        outPixels[i] = android.graphics.Color.rgb(r, g, b)
                    }
                }
                else -> return null
            }
            Bitmap.createBitmap(outPixels, outW, outH, Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            Log.e("FieldVisionAI", "ESRGAN inference failed", e)
            null
        }
    }

    override fun close() {
        interpreter?.close()
    }
}
