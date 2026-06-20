package com.afeddigital.trustid.sample

import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afeddigital.trustid.camera.CameraPermissionHelper
import com.afeddigital.trustid.core.Document
import com.afeddigital.trustid.ml.DocumentDetector
import com.afeddigital.trustid.ml.OCREngine
import com.afeddigital.trustid.ml.QualityChecker
import com.afeddigital.trustid.ml.face.FaceEmbeddingExtractor
import com.afeddigital.trustid.ml.face.FaceMatcher
import com.afeddigital.trustid.ml.face.MyKadFaceExtractor
import timber.log.Timber

// ── Navigation state machine ──────────────────────────────────────────────────

private sealed class Screen {
    object Splash : Screen()
    object Home : Screen()
    object GetReady : Screen()
    object Scan : Screen()
    data class Verify(val document: Document, val capturedImage: Bitmap? = null) : Screen()
    data class Selfie(val document: Document) : Screen()
    data class FaceResult(
        val document: Document,
        val selfie: Bitmap,
        val isMatch: Boolean,
        val similarity: Float
    ) : Screen()
    data class Complete(val document: Document) : Screen()
}

// ── Activity ──────────────────────────────────────────────────────────────────

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) navigateTo(Screen.Scan)
        else Toast.makeText(this, "Camera permission required", Toast.LENGTH_SHORT).show()
    }

    private val currentScreen = mutableStateOf<Screen>(Screen.Splash)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Timber.plant(Timber.DebugTree())

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }

    private fun handleVerificationComplete(capturedImages: List<ByteArray>) {
        uploadFaceImages(capturedImages)
    }

    private fun uploadFaceImages(images: List<ByteArray>) {
        // Upload the JPEG bytes to your server
        images.forEachIndexed { index, imageBytes ->
            if (imageBytes.isNotEmpty()) {
                val stepName = when (index) {
                    0 -> "center_face"
                    1 -> "left_turn_face"
                    2 -> "right_turn_face"
                    else -> "face_$index"
                }
                Timber.d("📤 Ready to upload face image: $stepName (${imageBytes.size} bytes)")
                // TODO: Call your API endpoint here with imageBytes and stepName
            }
        }
    }

    @Composable
    private fun AppNavigation() {
        val screen by currentScreen

        when (val s = screen) {
            
            // ── 0. Splash ─────────────────────────────────────────────────────────
            is Screen.Splash -> {
                SplashScreen(
                    onSplashFinished = { navigateTo(Screen.Home) }
                )
            }

            // ── 1. Home ───────────────────────────────────────────────────────
            is Screen.Home -> {
                VerificationHomeScreen(
                    onStartVerification = { navigateTo(Screen.GetReady) }
                )
            }

            // ── 1.5 Get Ready Guidelines ──────────────────────────────────────
            is Screen.GetReady -> {
                GetReadyScreen(
                    onStartScan = { checkPermissionAndScan() },
                    onBack = { navigateTo(Screen.Home) }
                )
            }

            // ── 2. Scan (back camera, MyKad detection + OCR) ──────────────────
            is Screen.Scan -> {
                val context = LocalContext.current

                // ── MANUAL INSTANTIATION with OCR support ────────────────────
                val scanViewModel = remember(context) {
                    ScanViewModel(
                        detector       = DocumentDetector(context),
                        qualityChecker = QualityChecker(),
                        ocrEngine      = OCREngine(),
                        context        = context
                    )
                }

                DisposableEffect(scanViewModel) {
                    onDispose {
                        // ViewModel cleanup handled automatically by framework
                        Timber.d("Leaving scan screen")
                    }
                }

                ScanScreen(
                    viewModel = scanViewModel,
                    onScanComplete = { document ->
                        Timber.d("Scan complete: $document, frontImage=${document.frontImage != null}")
                        navigateTo(Screen.Verify(document, document.frontImage))
                    },
                    onCancel = { navigateTo(Screen.Home) }
                )
            }

            // ── 3. Verify — review/correct OCR fields ─────────────────────────
            is Screen.Verify -> {
                VerifyDetailsScreen(
                    document      = s.document,
                    capturedImage = s.capturedImage,
                    onRetake      = { navigateTo(Screen.Scan) },
                    onConfirm     = { confirmedDoc ->
                        navigateTo(Screen.Selfie(confirmedDoc))
                    },
                    onBack        = { navigateTo(Screen.Scan) }
                )
            }

            // ── 4. Selfie capture + face match ────────────────────────────────
            is Screen.Selfie -> {
                val context = LocalContext.current

                val faceMatchViewModel = remember(context, s.document) {
                    FaceMatchViewModel(
                        faceMatcher = FaceMatcher(
                            faceEmbeddingExtractor = FaceEmbeddingExtractor(context),
                            myKadFaceExtractor     = MyKadFaceExtractor()
                        )
                    ).apply {
                        // Use faceImage (full overlay crop containing the ID photo)
                        // not frontImage (display crop that may clip the face region)
                        setIdFaceImage(s.document.faceImage ?: s.document.frontImage)
                    }
                }

                SelfieCaptureScreen(
                    viewModel = faceMatchViewModel,
                    onMatchComplete = { isMatch, similarity, selfie ->
                        navigateTo(
                            Screen.FaceResult(
                                document   = s.document,
                                selfie     = selfie,
                                isMatch    = isMatch,
                                similarity = similarity
                            )
                        )
                    },
                    onCancel = { navigateTo(Screen.Verify(s.document)) }
                )
            }

            // ── 5. Face match result ──────────────────────────────────────────
            is Screen.FaceResult -> {
                FaceMatchResultScreen(
                    document   = s.document,
                    selfie     = s.selfie,
                    isMatch    = s.isMatch,
                    similarity = s.similarity,
                    onProceed  = { navigateTo(Screen.Complete(s.document)) },
                    onRetry    = { navigateTo(Screen.Selfie(s.document)) },
                    onCancel   = { navigateTo(Screen.Home) }
                )
            }

            // ── 6. Verification complete ──────────────────────────────────────
            is Screen.Complete -> {
                CompletionScreen(
                    document  = s.document,
                    onDone    = { navigateTo(Screen.Home) },
                    onScanNew = { navigateTo(Screen.Scan) }
                )
            }
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun checkPermissionAndScan() {
        if (CameraPermissionHelper.hasPermission(this)) navigateTo(Screen.Scan)
        else requestPermissionLauncher.launch(CameraPermissionHelper.CAMERA_PERMISSION)
    }

    private fun navigateTo(screen: Screen) {
        currentScreen.value = screen
        Timber.d("Navigation: ${screen::class.simpleName}")
    }
}

// ── FIXED: Working VerifyDetailsScreen implementation ─────────────────────────


@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            color = Color(0xFF6AACAC),
            fontSize = 14.sp
        )
        Text(
            value,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

// ── Home screen ───────────────────────────────────────────────────────────────


// ── Verification complete screen ──────────────────────────────────────────────

@Composable
fun CompletionScreen(
    document: Document,
    onDone: () -> Unit,
    onScanNew: () -> Unit
) {
    val teal       = Color(0xFF0D6E6E)
    val green      = Color(0xFF00C853)
    val bgDark     = Color(0xFF0A1A1A)
    val cardDark   = Color(0xFF122020)
    val subtleText = Color(0xFF6AACAC)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgDark)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Success",
                tint = Color(0xFF00E676),
                modifier = Modifier.size(64.dp)
            )

            Text(
                "Verification Complete",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp
            )

            Text(
                "Identity has been successfully verified",
                color = subtleText,
                fontSize = 14.sp
            )

            // Summary card
            Card(
                colors = CardDefaults.cardColors(containerColor = cardDark),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {

                    // Verified badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        androidx.compose.material3.Surface(
                            color = green.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("", fontSize = 12.sp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "VERIFIED",
                                    color = green,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    letterSpacing = 1.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        Text(
                            document.type.name,
                            color = subtleText,
                            fontSize = 12.sp
                        )
                    }

                    HorizontalDivider(color = Color(0xFF1A3434), thickness = 0.5.dp)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Document type-specific field display
                    when (document) {
                        is com.afeddigital.trustid.core.MyKad -> {
                            document.fullName?.let     { DataRow("Full Name",    it) }
                            document.icNumber?.let     { DataRow("IC Number",    it) }
                            document.dateOfBirth?.let  { DataRow("Date of Birth", it) }
                            document.gender?.let       { DataRow("Gender",      it.name) }
                            document.nationality?.let  { DataRow("Nationality",  it) }
                            document.address?.let      { DataRow("Address",     it.take(50) + "...") }
                            document.religion?.let     { DataRow("Religion",    it) }
                        }
                        is com.afeddigital.trustid.core.MyKAS -> {
                            document.fullName?.let     { DataRow("Full Name",    it) }
                            document.icNumber?.let     { DataRow("IC Number",    it) }
                            document.dateOfBirth?.let  { DataRow("Date of Birth", it) }
                            document.expiryDate?.let   { DataRow("Expiry Date",  it) }
                        }
                        is com.afeddigital.trustid.core.MyPR -> {
                            document.fullName?.let     { DataRow("Full Name",    it) }
                            document.prNumber?.let     { DataRow("PR Number",    it) }
                            document.dateOfBirth?.let  { DataRow("Date of Birth", it) }
                            document.nationality?.let  { DataRow("Nationality",  it) }
                        }
                        is com.afeddigital.trustid.core.MyTentera -> {
                            document.fullName?.let       { DataRow("Full Name",      it) }
                            document.militaryNumber?.let { DataRow("Military No",    it) }
                            document.dateOfBirth?.let    { DataRow("Date of Birth",  it) }
                        }
                        is com.afeddigital.trustid.core.Passport -> {
                            document.fullName?.let      { DataRow("Full Name",      it) }
                            document.passportNumber?.let { DataRow("Passport No",   it) }
                            document.dateOfBirth?.let   { DataRow("Date of Birth", it) }
                            document.gender?.let        { DataRow("Gender",        it.name) }
                            document.nationality?.let   { DataRow("Nationality",  it) }
                            document.expiryDate?.let    { DataRow("Expiry Date",  it) }
                            if (document.mrzValid) {
                                DataRow("MRZ Status", "Valid")
                            }
                        }
                        is com.afeddigital.trustid.core.IMM13 -> {
                            document.fullName?.let           { DataRow("Full Name",        it) }
                            document.immigrationNumber?.let  { DataRow("Immigration No",  it) }
                            document.dateOfBirth?.let        { DataRow("Date of Birth",   it) }
                            document.nationality?.let        { DataRow("Nationality",     it) }
                            document.expiryDate?.let         { DataRow("Expiry Date",     it) }
                        }
                        else -> {
                            DataRow("Document Type", document.type.name)
                            DataRow("Confidence", "${(document.confidence * 100).toInt()}%")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = teal)
            ) {
                Text("Done", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }

            OutlinedButton(
                onClick = onScanNew,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = subtleText)
            ) {
                Text("Scan Another", fontSize = 15.sp)
            }
        }
    }
}

@Composable
private fun DataRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color(0xFF4A8080), fontSize = 13.sp)
        Text(
            value,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}