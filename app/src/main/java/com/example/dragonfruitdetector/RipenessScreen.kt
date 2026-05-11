package com.example.dragonfruitdetector

import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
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
    onSurfaceProviderReady: (Preview.SurfaceProvider) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LightGreenBg)
    ) {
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

        // 2. Bounding Boxes Overlay
        DetectionOverlay(detections = detections)

        // 3. UI Controls Overlay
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
                            val isDragonFruit = !detection.label.contains("NOT", true)
                            val displayText = if (isDragonFruit) {
                                "${detection.label}: ${(detection.score * 100).toInt()}%"
                            } else {
                                detection.label
                            }
                            
                            Text(
                                text = displayText,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (detection.label.contains("RIPE", true) && isDragonFruit) DarkGreen else Color.Red
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DetectionOverlay(detections: List<DragonFruitDetection>) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        detections.forEach { detection ->
            val rect = detection.boundingBox
            
            // Draw the box
            drawRect(
                color = if (detection.label.contains("RIPE", true)) Color.Green else Color.Red,
                topLeft = Offset(rect.left * size.width, rect.top * size.height),
                size = Size(
                    (rect.right - rect.left) * size.width,
                    (rect.bottom - rect.top) * size.height
                ),
                style = Stroke(width = 4.dp.toPx())
            )
        }
    }
}
