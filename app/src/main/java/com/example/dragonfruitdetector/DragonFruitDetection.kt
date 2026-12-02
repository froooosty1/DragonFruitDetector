package com.example.dragonfruitdetector

import android.graphics.RectF

data class DragonFruitDetection(
    val label: String,
    val score: Float,
    val boundingBox: RectF
)
