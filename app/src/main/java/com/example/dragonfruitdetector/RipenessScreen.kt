package com.example.dragonfruitdetector

import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

// Color palette
val LightGreenBg = Color(0xFFC7F4AD)
val MediumGreen = Color(0xFF67B569)
val DarkGreen = Color(0xFF0C7836)

@Composable
fun RipenessScreen(
    detections: List<DragonFruitDetection>,
    imageWidth: Int = 480,
    imageHeight: Int = 640,
    onSurfaceProviderReady: (Preview.SurfaceProvider) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Live Camera Preview
        AndroidView(
            factory = { context ->
                PreviewView(context).apply {
                    this.scaleType = PreviewView.ScaleType.FILL_CENTER
                    onSurfaceProviderReady(this.surfaceProvider)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Bounding Boxes Overlay (Aligned with PreviewView FILL_CENTER)
        DetectionOverlay(
            detections = detections,
            imageWidth = imageWidth,
            imageHeight = imageHeight
        )

        // 3. UI Controls
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(48.dp))

            Surface(
                color = DarkGreen.copy(alpha = 0.8f),
                shape = RoundedCornerShape(50),
                modifier = Modifier.padding(8.dp)
            ) {
                Text(
                    text = if (detections.isEmpty()) "Scanning..." else "${detections.size} Fruits Detected",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Summary Card
            if (detections.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.9f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        detections.forEach { detection ->
                            val isRipe = detection.label.equals("RIPE", ignoreCase = true)
                            val isUnripe = detection.label.equals("UNRIPE", ignoreCase = true)
                            val labelColor = when {
                                isRipe -> DarkGreen
                                isUnripe -> Color.Red
                                else -> Color.Gray
                            }

                            Text(
                                text = "${detection.label}:${(detection.score * 100).toInt()}%",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = labelColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DetectionOverlay(
    detections: List<DragonFruitDetection>,
    imageWidth: Int,
    imageHeight: Int
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        if (detections.isEmpty() || imageWidth <= 0 || imageHeight <= 0) return@Canvas

        val imgW = imageWidth.toFloat()
        val imgH = imageHeight.toFloat()

        // Match PreviewView.ScaleType.FILL_CENTER scaling and crop offset
        val scale = maxOf(size.width / imgW, size.height / imgH)
        val scaledW = imgW * scale
        val scaledH = imgH * scale
        val offsetX = (size.width - scaledW) / 2f
        val offsetY = (size.height - scaledH) / 2f

        detections.forEach { detection ->
            val rect = detection.boundingBox
            val isRipe = detection.label.equals("RIPE", ignoreCase = true)
            val boxColor = if (isRipe) Color.Green else Color.Red

            drawRect(
                color = boxColor,
                topLeft = Offset(
                    x = offsetX + rect.left * scaledW,
                    y = offsetY + rect.top * scaledH
                ),
                size = Size(
                    width = (rect.right - rect.left) * scaledW,
                    height = (rect.bottom - rect.top) * scaledH
                ),
                style = Stroke(width = 4.dp.toPx())
            )
        }
    }
}