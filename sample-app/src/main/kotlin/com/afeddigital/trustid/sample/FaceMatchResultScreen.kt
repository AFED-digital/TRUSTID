package com.afeddigital.trustid.sample

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afeddigital.trustid.core.Document

// Colour tokens (same as VerifyDetailsScreen)
private val Teal       = Color(0xFF0D6E6E)
private val GreenPass  = Color(0xFF00C853)
private val RedFail    = Color(0xFFE53935)
private val BgDark     = Color(0xFF0A1A1A)
private val CardDark   = Color(0xFF122020)
private val SubtleText = Color(0xFF6AACAC)

@Composable
fun FaceMatchResultScreen(
    document: Document,
    selfie: Bitmap,
    isMatch: Boolean,
    similarity: Float,
    onProceed: () -> Unit,     // next step (e.g. success / complete flow)
    onRetry: () -> Unit,       // try selfie again
    onCancel: () -> Unit       // abandon verification
) {
    val resultColor = if (isMatch) GreenPass else RedFail
    val resultEmoji = if (isMatch) "✅" else "❌"
    val resultTitle = if (isMatch) "Identity Verified" else "Verification Failed"
    val resultDesc  = if (isMatch)
        "Your face matches the photo on your MyKad. You may proceed."
    else
        "The selfie did not match your MyKad photo. Please try again in better lighting."

    // Animate similarity bar on entry
    var animTrigger by remember { mutableStateOf(false) }
    val animatedSim by animateFloatAsState(
        targetValue = if (animTrigger) similarity else 0f,
        animationSpec = tween(durationMillis = 1000),
        label = "similarityBar"
    )
    LaunchedEffect(Unit) { animTrigger = true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // ── Step label ────────────────────────────────────────────────────
            Text(
                "STEP 3 OF 3",
                color = Teal,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            // ── Big result icon ───────────────────────────────────────────────
            Text(resultEmoji, fontSize = 64.sp)

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                resultTitle,
                color = resultColor,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                resultDesc,
                color = SubtleText,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(28.dp))

            // ── Selfie preview + similarity card ─────────────────────────────
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Selfie circle
                    Image(
                        bitmap = selfie.asImageBitmap(),
                        contentDescription = "Your selfie",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(100.dp)
                            .clip(CircleShape)
                            .border(3.dp, resultColor, CircleShape)
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Match label
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Face Similarity",
                            color = SubtleText,
                            fontSize = 13.sp
                        )
                        Text(
                            "${(similarity * 100).toInt()}%",
                            color = resultColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LinearProgressIndicator(
                        progress = { animatedSim },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = resultColor,
                        trackColor = Color(0xFF1E3434),
                        strokeCap = StrokeCap.Round
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Threshold info
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Threshold: 60%", color = Color(0xFF3A6060), fontSize = 11.sp)
                        Text(
                            if (isMatch) "PASS" else "FAIL",
                            color = resultColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Document summary mini-card ────────────────────────────────────
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Verified Identity",
                        color = SubtleText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    document.fullName?.let {
                        SummaryRow("Name", it)
                    }
                    document.icNumber?.let {
                        SummaryRow("IC Number", it)
                    }
                    SummaryRow("Document", document.type.name)
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // ── Action buttons ────────────────────────────────────────────────
            if (isMatch) {
                Button(
                    onClick = onProceed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Teal)
                ) {
                    Text(
                        "Complete Verification",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("→", fontSize = 16.sp)
                }
            } else {
                Button(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Teal)
                ) {
                    Text(
                        "Try Again",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SubtleText)
                ) {
                    Text("Cancel", fontSize = 15.sp)
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = SubtleText, fontSize = 13.sp)
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}