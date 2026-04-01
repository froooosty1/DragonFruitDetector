package com.example.dragonfruitdetector

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.task.vision.detector.ObjectDetector
import org.tensorflow.lite.task.vision.detector.Detection

data class DragonFruitDetection(
    val label: String,
    val score: Float,
    val boundingBox: android.graphics.RectF
)

class DragonFruitRipenessAnalyzer(
    context: Context,
    private val onResults: (List<DragonFruitDetection>) -> Unit
) : ImageAnalysis.Analyzer {

    private val options = ObjectDetector.ObjectDetectorOptions.builder()
        .setScoreThreshold(0.5f) // Adjust based on model accuracy
        .setMaxResults(5) // Number of dragon fruits to detect at once
        .build()

    private val objectDetector = ObjectDetector.createFromFileAndOptions(
        context,
        "mode.tflite", // Ensure this is your Roboflow model name
        options
    )

    @androidx.camera.core.ExperimentalGetImage
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (mediaImage != null) {
            val bitmap = imageProxy.toBitmap()
            val tensorImage = TensorImage.fromBitmap(bitmap)

            val results = objectDetector.detect(tensorImage)
            
            val detections = results.map { detection ->
                val category = detection.categories.firstOrNull()
                DragonFruitDetection(
                    label = category?.label ?: "Unknown",
                    score = category?.score ?: 0f,
                    boundingBox = detection.boundingBox
                )
            }

            onResults(detections)
        }
        imageProxy.close()
    }
}
