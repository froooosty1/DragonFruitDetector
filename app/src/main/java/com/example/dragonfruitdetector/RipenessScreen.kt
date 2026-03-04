package com.example.dragonfruitdetector

import androidx.camera.core.Preview
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLifecycleOwner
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
    status: String,
    confidence: Float,
    onSurfaceProviderReady: (Preview.SurfaceProvider) -> Unit,
    onMockTest: () -> Unit = {} // Added for testing
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightGreenBg)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(48.dp))

        // Camera Preview Circle
        Box(
            modifier = Modifier
                .size(180.dp)
                .background(MediumGreen, shape = CircleShape)
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { context ->
                    PreviewView(context).apply {
                        this.scaleType = PreviewView.ScaleType.FILL_CENTER
                        onSurfaceProviderReady(this.surfaceProvider)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            color = DarkGreen,
            shape = RoundedCornerShape(50),
            modifier = Modifier.width(220.dp).height(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "Live Scanning...",
                    fontSize = 18.sp,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(30.dp))

        // Results Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Text("Ripeness Status:", fontSize = 14.sp, color = Color.Gray)
                Text(
                    text = status,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = DarkGreen
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text("Confidence Level:", fontSize = 14.sp, color = Color.Gray)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LinearProgressIndicator(
                        progress = { confidence },
                        modifier = Modifier
                            .weight(1f)
                            .height(12.dp),
                        color = DarkGreen,
                        trackColor = LightGreenBg.copy(alpha = 0.5f),
                        strokeCap = StrokeCap.Round
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "${(confidence * 100).toInt()}%",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = DarkGreen
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text("Harvest Alert:", fontSize = 14.sp, color = Color.Gray)
                Text(
                    text = if (status == "RIPE") "Ready to pick" else "Waiting for ripeness...",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (status == "RIPE") DarkGreen else Color.Gray
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // MOCK TEST BUTTON (Only for your testing!)
        OutlinedButton(
            onClick = onMockTest,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = DarkGreen),
            border = ButtonDefaults.outlinedButtonBorder.copy(brush = androidx.compose.ui.graphics.SolidColor(DarkGreen))
        ) {
            Text("Simulate Ripe Detection (Mock)")
        }
    }
}
