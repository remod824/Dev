package com.fieldvision

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Offline TFLite image super-resolution wrapper. A compatible esrgan.tflite asset is required. */
class LocalAiEnhancer(context: Context) : AutoCloseable {
    private val interpreter: Interpreter? = try {
        val file = File(context.filesDir, "esrgan.tflite")
        if (!file.exists()) {
            context.assets.open("esrgan.tflite").use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output) }
            }
        }
        Interpreter(file, Interpreter.Options().apply { setNumThreads(3) })
    } catch (e: Exception) {
        Log.w("FieldVisionAI", "Local TFLite model unavailable", e)
        null
    }

    fun isReady(): Boolean = interpreter != null

    /** Runs local super-resolution. Returns null for absent/incompatible model. */
    fun enhance(bitmap: Bitmap): Bitmap? {
        val model = interpreter ?: return null
        return try {
            val inputTensor = model.getInputTensor(0)
            val shape = inputTensor.shape()
            require(shape.size == 4 && shape[0] == 1 && shape[3] == 3)
            val inputWidth = shape[2]
            val inputHeight = shape[1]
            val scaled = Bitmap.createScaledBitmap(bitmap, inputWidth, inputHeight, true)
            val pixels = IntArray(inputWidth * inputHeight)
            scaled.getPixels(pixels, 0, inputWidth, 0, 0, inputWidth, inputHeight)
            val input = ByteBuffer.allocateDirect(inputTensor.numBytes()).order(ByteOrder.nativeOrder())
            val quant = inputTensor.quantizationParams()
            for (pixel in pixels) {
                val rgb = intArrayOf((pixel shr 16) and 255, (pixel shr 8) and 255, pixel and 255)
                for (channel in rgb) {
                    if (inputTensor.dataType() == DataType.FLOAT32) input.putFloat(channel / 255f)
                    else {
                        val scale = if (quant.scale > 0f) quant.scale else 1f
                        val zero = quant.zeroPoint
                        input.put(((channel / 255f / scale + zero).toInt().coerceIn(0, 255)).toByte())
                    }
                }
            }
            input.rewind()
            val outTensor = model.getOutputTensor(0)
            val outShape = outTensor.shape()
            require(outShape.size == 4 && outShape[0] == 1 && outShape[3] == 3)
            val output = ByteBuffer.allocateDirect(outTensor.numBytes()).order(ByteOrder.nativeOrder())
            model.run(input, output)
            output.rewind()
            val outW = outShape[2]
            val outH = outShape[1]
            val outPixels = IntArray(outW * outH)
            val outQuant = outTensor.quantizationParams()
            for (i in outPixels.indices) {
                val channels = IntArray(3)
                for (c in 0..2) {
                    channels[c] = if (outTensor.dataType() == DataType.FLOAT32) {
                        (output.float * 255f).toInt().coerceIn(0, 255)
                    } else {
                        (((output.get().toInt() and 255) - outQuant.zeroPoint) * outQuant.scale * 255f)
                            .toInt().coerceIn(0, 255)
                    }
                }
                outPixels[i] = android.graphics.Color.rgb(channels[0], channels[1], channels[2])
            }
            Bitmap.createBitmap(outPixels, outW, outH, Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            Log.e("FieldVisionAI", "Local enhancement failed", e)
            null
        }
    }

    override fun close() { interpreter?.close() }
}
