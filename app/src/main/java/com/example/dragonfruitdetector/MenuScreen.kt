package com.example.dragonfruitdetector

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun MenuScreen(
    onStartCamera: () -> Unit,
    onViewRecords: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightGreenBg)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Dragon Fruit Detector",
            fontSize = 32.sp,
            fontWeight = FontWeight.ExtraBold,
            color = DarkGreen,
            modifier = Modifier.padding(bottom = 48.dp)
        )

        // Start Camera Button
        Button(
            onClick = onStartCamera,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DarkGreen)
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text("Start Scanning", fontSize = 20.sp)
        }

        Spacer(Modifier.height(24.dp))

        // View Records Button
        OutlinedButton(
            onClick = onViewRecords,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            shape = RoundedCornerShape(16.dp),
            border = ButtonDefaults.outlinedButtonBorder.copy(width = 2.dp)
        ) {
            Icon(Icons.Default.History, contentDescription = null, tint = DarkGreen)
            Spacer(Modifier.width(12.dp))
            Text("Scanned Records", fontSize = 20.sp, color = DarkGreen)
        }
    }
}
