package com.afeddigital.trustid.ui.faceverification.components


import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.afeddigital.trustid.core.FaceVerificationStep
import kotlin.math.*

@Composable
fun FaceGuideOverlay(
    currentStep: FaceVerificationStep,
    progress: Float,
    isProcessing: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val center = size.center
        val ovalWidth = size.width * 0.5f
        val ovalHeight = size.height * 0.7f

        // Semi-transparent overlay
        drawRect(
            color = Color.Black.copy(alpha = 0.5f),
            size = size
        )

        // Clear oval area
        drawOval(
            color = Color.Transparent,
            topLeft = Offset(
                center.x - ovalWidth / 2,
                center.y - ovalHeight / 2
            ),
            size = Size(ovalWidth, ovalHeight),
            blendMode = BlendMode.Clear
        )

        // Oval guide ring
        val ringColor = when {
            isProcessing -> Color(0xFF4CAF50)
            progress > 0f -> Color(0xFF00BCD4)
            else -> Color.White.copy(alpha = 0.8f)
        }

        drawOval(
            color = ringColor,
            topLeft = Offset(
                center.x - ovalWidth / 2,
                center.y - ovalHeight / 2
            ),
            size = Size(ovalWidth, ovalHeight),
            style = Stroke(width = 4.dp.toPx())
        )

        // Progress arc
        if (progress > 0f && !isProcessing) {
            drawArc(
                color = Color(0xFF00BCD4),
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = Offset(
                    center.x - ovalWidth / 2 - 8.dp.toPx(),
                    center.y - ovalHeight / 2 - 8.dp.toPx()
                ),
                size = Size(
                    ovalWidth + 16.dp.toPx(),
                    ovalHeight + 16.dp.toPx()
                ),
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Direction indicators
        drawDirectionIndicators(currentStep, center, ovalWidth, ovalHeight)
    }
}

private fun DrawScope.drawDirectionIndicators(
    currentStep: FaceVerificationStep,
    center: Offset,
    ovalWidth: Float,
    ovalHeight: Float
) {
    val arrowSize = 40.dp.toPx()
    val arrowDistance = ovalWidth / 2 + 60.dp.toPx()

    when (currentStep) {
        FaceVerificationStep.LEFT_TURN -> {
            // Left arrow
            drawArrow(
                center = Offset(center.x - arrowDistance, center.y),
                size = arrowSize,
                direction = -90f, // Point left
                color = Color(0xFF00BCD4)
            )
        }
        FaceVerificationStep.RIGHT_TURN -> {
            // Right arrow
            drawArrow(
                center = Offset(center.x + arrowDistance, center.y),
                size = arrowSize,
                direction = 90f, // Point right
                color = Color(0xFF00BCD4)
            )
        }
        else -> {}
    }
}

private fun DrawScope.drawArrow(
    center: Offset,
    size: Float,
    direction: Float,
    color: Color
) {
    translate(center.x, center.y) {
        rotate(direction) {
            val path = Path().apply {
                moveTo(0f, -size / 2)
                lineTo(-size / 3, size / 6)
                lineTo(-size / 6, size / 6)
                lineTo(-size / 6, size / 2)
                lineTo(size / 6, size / 2)
                lineTo(size / 6, size / 6)
                lineTo(size / 3, size / 6)
                close()
            }
            drawPath(path, color)
        }
    }
}