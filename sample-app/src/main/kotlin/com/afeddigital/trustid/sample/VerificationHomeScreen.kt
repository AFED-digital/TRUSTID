package com.afeddigital.trustid.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.AccountBox // Replaces PermContactCalendar
import androidx.compose.material.icons.filled.Home // Replaces Shield if needed, or use Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerificationHomeScreen(
    onStartVerification: () -> Unit
) {
    val scrollState = rememberScrollState()
    
    // Theme Colors based on screenshot (Teals/Greens)
    val darkTeal = Color(0xFF004D40)
    val primaryTeal = Color(0xFF00695C)
    val lightTeal = Color(0xFFE0F2F1)
    val textLight = Color(0xFF546E7A)

    Scaffold(
//        topBar = {
//            CenterAlignedTopAppBar(
//                title = {
//                    Text(
//                        "Verification",
//                        fontWeight = FontWeight.Bold,
//                        color = darkTeal
//                    )
//                },
//                navigationIcon = {
//                    IconButton(onClick = { /* Handle back if needed */ }) {
//                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = darkTeal)
//                    }
//                },
//                actions = {
//                    IconButton(onClick = { /* Security info */ }) {
//                        Icon(Icons.Default.Lock, contentDescription = "Secure", tint = darkTeal)
//                    }
//                },
//                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
//                    containerColor = Color.White
//                )
//            )
//        },
        containerColor = Color(0xFFF5F7F8) // Light grey/white background
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // --- TITLE & DESCRIPTION ---
            Text(
                text = "Identity Verification",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = darkTeal
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Decorative line
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .background(Color(0xFFB2DFDB), RoundedCornerShape(2.dp))
            )
            
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Complete these two simple steps to securely verify your identity with MyKad OCR and biometric face matching.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = textLight,
                modifier = Modifier.padding(horizontal = 24.dp)
            )

            Spacer(modifier = Modifier.height(32.dp))

            // --- STEPS CARD ---
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    // Step 1
                    StepItem(
                        icon = Icons.Default.AccountBox, 
                        title = "Step 1: ID Scanning",
                        description = "Scan your MyKad for automatic, encrypted data capture.",
                        isLast = false
                    )
                    
                    // Step 2
                    StepItem(
                        icon = Icons.Default.Face,
                        title = "Step 2: Face Matching",
                        description = "A quick selfie to confirm you are the rightful owner of the ID.",
                        isLast = true
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // --- SECURITY BADGE ---
            Surface(
                color = lightTeal,
                shape = RoundedCornerShape(50),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = "Secured",
                        tint = primaryTeal,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "BANK-GRADE ENCRYPTION SECURED",
                        color = primaryTeal,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
            
            // --- FOOTER / TERMS ---
            Text(
                text = "By proceeding, you agree to our Privacy Policy and Terms of Use.",
                style = MaterialTheme.typography.bodySmall,
                color = textLight.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // --- ACTION BUTTON ---
            Button(
                onClick = onStartVerification,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00796B)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    "Start Verification",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )


            }
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(12.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "OFFICIAL AFED DIGITAL POWERED",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )
            }
            
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
fun StepItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    isLast: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        // Column 1: Icon + Line
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(48.dp)
        ) {
            // Icon Circle
            Surface(
                shape = CircleShape,
                color = Color(0xFFE0F2F1), // Light Teal
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color(0xFF00695C),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            
            // Vertical Line (if not last)
            if (!isLast) {
                 Box(
                    modifier = Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(Color(0xFFE0E0E0))
                )
            }
        }
        
        Spacer(modifier = Modifier.width(16.dp))
        
        // Column 2: Text
        Column(
            modifier = Modifier
                .padding(bottom = if (isLast) 0.dp else 32.dp) // Spacing for next item
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00695C)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF546E7A)
            )
        }
    }
}
