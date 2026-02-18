package com.afeddigital.trustid.sample


import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onSplashFinished: () -> Unit
) {
    // ── Colors ────────────────────────────────────────────────────────────────────
    val BgDark       = Color(0xFF0D1B2A) // Deep Navy/Black
    val TextBlue     = Color(0xFF2196F3) // Bright Blue for "Verify"
    val TextWhite    = Color.White
    val SubtitleColor = Color(0xFF1E88E5) // Slightly darker blue
    val ProgressTrack = Color(0xFF1C2A3A) // Darker track
    val IconGlow     = Color(0xFF2196F3).copy(alpha = 0.4f)
    
    // ── Animation State ───────────────────────────────────────────────────────────
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        // Animate progress bar over 2.5 seconds
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2500, easing = LinearEasing)
        )
        delay(200) // brief pause at 100%
        onSplashFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
    ) {
        // ── Background Decorative Circles ─────────────────────────────────────────
        // Faint circles to match design aesthetic
        Box(
            modifier = Modifier
                .size(400.dp)
                .offset(x = (-150).dp, y = 100.dp)
                .border(1.dp, Color.White.copy(alpha = 0.03f), CircleShape)
        )
        Box(
            modifier = Modifier
                .size(600.dp) // Larger circle
                .align(Alignment.Center)
                .offset(x = 100.dp, y = 100.dp)
                .border(1.dp, Color.White.copy(alpha = 0.03f), CircleShape)
        )

        // ── Center Content ────────────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // -- Logo Box --
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1A2C3E),
                                Color(0xFF0F1C29)
                            )
                        )
                    )
                    .border(1.dp, Color(0xFF2C3E50), RoundedCornerShape(30.dp))
                    .graphicsLayer {
                         shadowElevation = 20.dp.toPx()
                         spotShadowColor = IconGlow
                    },
                contentAlignment = Alignment.Center
            ) {
                 // Inner icon (Face / Fingerprint hybrid representation)
                 // Using Face icon for now as standard material icon
                 Icon(
                     imageVector = Icons.Default.Face,
                     contentDescription = null,
                     tint = Color.White,
                     modifier = Modifier.size(56.dp)
                 )
                 
                 // "Scan line" effect
                 Box(
                     modifier = Modifier
                         .fillMaxWidth()
                         .height(2.dp)
                         .background(
                             Brush.horizontalGradient(
                                 colors = listOf(
                                     Color.Transparent,
                                     TextBlue,
                                     Color.Transparent
                                 )
                             )
                         )
                         .align(Alignment.Center)
                 )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // -- Title: TrustID --
            Text(
                buildAnnotatedString {
                    withStyle(style = SpanStyle(color = TextWhite, fontWeight = FontWeight.Bold)) {
                        append("Trust")
                    }
                    withStyle(style = SpanStyle(color = TextBlue, fontWeight = FontWeight.Bold)) {
                        append("ID")
                    }
                },
                fontSize = 32.sp,
                letterSpacing = (-0.5).sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            // -- Subtitle --
            Text(
                text = "ADVANCED EKYC IDENTITY",
                color = SubtitleColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center
            )
        }

        // ── Bottom Content ────────────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 40.dp, vertical = 60.dp)
        ) {
            // Progress Label Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Initializing secure modules...",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "MYKAD OCR",
                    color = TextBlue,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Spacer(modifier = Modifier.height(10.dp))
            
            // Progress Bar
            LinearProgressIndicator(
                progress = { progress.value },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = TextBlue,
                trackColor = ProgressTrack
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            // Security Icons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center, // Centered icons
                verticalAlignment = Alignment.CenterVertically
            ) {
                SecurityIcon(Icons.Default.CheckCircle)
                Spacer(modifier = Modifier.width(16.dp))
                SecurityIcon(Icons.Default.Lock)
                 Spacer(modifier = Modifier.width(16.dp))
                SecurityIcon(Icons.Default.Info) // Fallback or use a known existing icon
            }
        }
    }
}

@Composable
private fun SecurityIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = Color.White.copy(alpha = 0.3f),
        modifier = Modifier.size(16.dp)
    )
}
