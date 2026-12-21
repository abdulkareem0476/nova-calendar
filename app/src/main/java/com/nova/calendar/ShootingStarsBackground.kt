package com.nova.calendar

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun ShootingStarsBackground(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "meteor")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "meteorPhase"
    )

    // Pre-generate a stable starfield
    val stars = remember {
        List(180) {
            Star(
                x = Random.nextFloat(),
                y = Random.nextFloat(),
                radius = Random.nextFloat() * 1.8f + 0.4f,
                alpha = Random.nextFloat() * 0.7f + 0.2f
            )
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Deep-space gradient backdrop
        drawRect(color = Color(0xFF05060F))

        // Static stars
        stars.forEach { star ->
            drawCircle(
                color = Color.White.copy(alpha = star.alpha),
                radius = star.radius,
                center = Offset(star.x * size.width, star.y * size.height)
            )
        }

        // Three meteors with different delays / trajectories
        repeat(3) { index ->
            val t = ((phase + index * 0.33f) % 1f)
            if (t > 0.15f) {
                val progress = (t - 0.15f) / 0.85f
                val startX = size.width * (0.15f + index * 0.3f)
                val startY = -size.height * 0.1f
                val endX = startX + size.width * 0.9f
                val endY = startY + size.height * 0.9f

                val head = Offset(
                    x = startX + (endX - startX) * progress,
                    y = startY + (endY - startY) * progress
                )
                val tailLength = 80f * (1f - progress)
                val angle = 35f * (Math.PI / 180f)
                val tail = Offset(
                    x = head.x - cos(angle).toFloat() * tailLength,
                    y = head.y - sin(angle).toFloat() * tailLength
                )

                drawLine(
                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF8EC5FF).copy(alpha = 0.9f),
                            Color.White
                        ),
                        start = tail,
                        end = head
                    ),
                    start = tail,
                    end = head,
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

private data class Star(
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float
)