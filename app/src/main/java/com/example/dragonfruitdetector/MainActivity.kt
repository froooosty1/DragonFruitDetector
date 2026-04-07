package com.example.dragonfruitdetector

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import org.tensorflow.lite.Interpreter
import java.io.BufferedReader
import java.io.FileInputStream
import java.io.InputStreamReader
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var tfliteInterpreter: Interpreter? = null
    private var labels = listOf<String>()
    
    private var detections by mutableStateOf<List<DragonFruitDetection>>(emptyList())
    private var surfaceProvider by mutableStateOf<Preview.SurfaceProvider?>(null)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            surfaceProvider?.let { startCamera(it) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            tfliteInterpreter = Interpreter(loadModelFile())
            labels = loadLabels()
            Log.d("DragonFruit", "Labels loaded: $labels")
        } catch (e: Exception) {
            Log.e("DragonFruit", "Error loading model or labels", e)
        }

        setContent {
            RipenessScreen(
                detections = detections,
                onSurfaceProviderReady = { provider ->
                    surfaceProvider = provider
                    if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                        == PackageManager.PERMISSION_GRANTED) {
                        startCamera(provider)
                    } else {
                        requestPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
            )
        }
    }

    private fun loadModelFile(): MappedByteBuffer {
        val fileDescriptor = assets.openFd("mode.tflite")
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    private fun loadLabels(): List<String> {
        val labelsList = mutableListOf<String>()
        try {
            val reader = BufferedReader(InputStreamReader(assets.open("labels.txt")))
            var line: String? = reader.readLine()
            while (line != null) {
                if (line.isNotBlank()) {
                    // Roboflow labels are often just names, Teachable are "0 Name"
                    val cleaned = line.replace(Regex("^[0-9]+ "), "").trim()
                    labelsList.add(cleaned)
                }
                line = reader.readLine()
            }
            reader.close()
        } catch (e: Exception) {
            Log.e("DragonFruit", "labels.txt not found! using default labels")
            return listOf("Ripe", "Unripe", "Other Fruit", "Background")
        }
        return labelsList
    }

    private fun startCamera(sp: Preview.SurfaceProvider) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(sp) }

            val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { analysis ->
                    tfliteInterpreter?.let { interpreter ->
                        analysis.setAnalyzer(cameraExecutor, DragonFruitRipenessAnalyzer(interpreter, labels) { results ->
                            detections = results
                        })
                    }
                }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalyzer)
            } catch(exc: Exception) {
                Log.e("DragonFruit", "Use case binding failed", exc)
            }

        }, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        tfliteInterpreter?.close()
    }
}
