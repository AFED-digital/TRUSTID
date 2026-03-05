package com.afeddigital.trustid.ui.faceverification.components


import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afeddigital.trustid.core.FaceVerificationStep


@Composable
fun StepIndicator(
    currentStep: FaceVerificationStep,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(
            text = "STEP ${getStepNumber(currentStep)} OF 3",
            color = Color(0xFF00BCD4),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(3) { index ->
                StepDot(
                    isCompleted = index < getStepNumber(currentStep),
                    isCurrent = index == getStepNumber(currentStep) - 1
                )
            }
        }
    }
}

@Composable
private fun StepDot(
    isCompleted: Boolean,
    isCurrent: Boolean
) {
    val color = when {
        isCompleted -> Color(0xFF00BCD4)
        isCurrent -> Color(0xFF00BCD4)
        else -> Color.White.copy(alpha = 0.3f)
    }

    val size by animateDpAsState(
        targetValue = if (isCurrent) 12.dp else 8.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "step_dot_size"
    )

    Box(
        modifier = Modifier
            .size(size)
            .background(color, CircleShape)
    )
}

private fun getStepNumber(step: FaceVerificationStep): Int {
    return when (step) {
        FaceVerificationStep.CENTER -> 1
        FaceVerificationStep.LEFT_TURN -> 2
        FaceVerificationStep.RIGHT_TURN -> 3
        FaceVerificationStep.COMPLETED -> 3
    }
}