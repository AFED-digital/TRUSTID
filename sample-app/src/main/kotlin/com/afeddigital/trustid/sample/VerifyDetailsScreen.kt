package com.afeddigital.trustid.sample

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afeddigital.trustid.core.Document
import com.afeddigital.trustid.core.IMM13
import com.afeddigital.trustid.core.MyKAS
import com.afeddigital.trustid.core.MyKad
import com.afeddigital.trustid.core.MyPR
import com.afeddigital.trustid.core.MyTentera
import com.afeddigital.trustid.core.Passport
import com.afeddigital.trustid.core.Gender

// ── Colour tokens ─────────────────────────────────────────────────────────────
private val BgLight       = Color(0xFFF0F4F4)
private val Teal          = Color(0xFF0D6E6E)
private val FieldBorder   = Color(0xFFD4DCDC)
private val FieldBg       = Color(0xFFFFFFFF)
private val LabelGray     = Color(0xFF7A9090)
private val TextDark      = Color(0xFF0A2020)
private val SubtleGray    = Color(0xFF8AACAC)
private val GreenCheck    = Color(0xFF1B9E6E)
private val ProgressTrack = Color(0xFFD0E4E4)

// ── Helper — pull common OCR fields out of any Document subclass ──────────────
private data class EditableFields(
    val fullName: String,
    val icNumber: String,
    val dateOfBirth: String,
    val gender: String,
    val address: String,
    val nationality: String
)

private fun Document.editableFields() = when (this) {
    is MyKad     -> EditableFields(fullName ?: "", icNumber ?: "", dateOfBirth ?: "", gender?.name ?: "", address ?: "", nationality ?: "")
    is MyKAS     -> EditableFields(fullName ?: "", "", dateOfBirth ?: "", "", "", "")
    is MyPR      -> EditableFields(fullName ?: "", prNumber ?: "", dateOfBirth ?: "", "", "", nationality ?: "")
    is MyTentera -> EditableFields(fullName ?: "", militaryNumber ?: "", dateOfBirth ?: "", "", "", "")
    is Passport  -> EditableFields(fullName ?: "", passportNumber ?: "", dateOfBirth ?: "", gender?.name ?: "", "", nationality ?: "")
    is IMM13     -> EditableFields(fullName ?: "", immigrationNumber ?: "", dateOfBirth ?: "", "", "", nationality ?: "")
    else         -> EditableFields("", "", "", "", "", "")
}

/** Returns a copy of the Document with updated OCR fields. */
private fun Document.withEditedFields(f: EditableFields): Document = when (this) {
    is MyKad     -> copy(fullName = f.fullName.ifBlank { null }, icNumber = f.icNumber.ifBlank { null }, dateOfBirth = f.dateOfBirth.ifBlank { null }, gender = f.gender.takeIf { it.isNotBlank() }?.let { Gender.fromString(it) }, address = f.address.ifBlank { null }, nationality = f.nationality.ifBlank { null })
    is MyKAS     -> copy(fullName = f.fullName.ifBlank { null }, dateOfBirth = f.dateOfBirth.ifBlank { null })
    is MyPR      -> copy(fullName = f.fullName.ifBlank { null }, prNumber = f.icNumber.ifBlank { null }, dateOfBirth = f.dateOfBirth.ifBlank { null }, nationality = f.nationality.ifBlank { null })
    is MyTentera -> copy(fullName = f.fullName.ifBlank { null }, militaryNumber = f.icNumber.ifBlank { null }, dateOfBirth = f.dateOfBirth.ifBlank { null })
    is Passport  -> copy(fullName = f.fullName.ifBlank { null }, passportNumber = f.icNumber.ifBlank { null }, dateOfBirth = f.dateOfBirth.ifBlank { null }, gender = f.gender.takeIf { it.isNotBlank() }?.let { Gender.fromString(it) }, nationality = f.nationality.ifBlank { null })
    is IMM13     -> copy(fullName = f.fullName.ifBlank { null }, immigrationNumber = f.icNumber.ifBlank { null }, dateOfBirth = f.dateOfBirth.ifBlank { null }, nationality = f.nationality.ifBlank { null })
    else         -> this
}

// ── Main Screen ───────────────────────────────────────────────────────────────

@Composable
fun VerifyDetailsScreen(
    document: Document,
    capturedImage: Bitmap? = document.frontImage,   // defaults to bitmap stored in document
    onRetake: () -> Unit,
    onConfirm: (Document) -> Unit,
    onBack: () -> Unit
) {
    val initial = remember(document) { document.editableFields() }

    var fullName    by remember { mutableStateOf(initial.fullName) }
    var icNumber    by remember { mutableStateOf(initial.icNumber) }
    var dateOfBirth by remember { mutableStateOf(initial.dateOfBirth) }
    var gender      by remember { mutableStateOf(initial.gender) }
    var address     by remember { mutableStateOf(initial.address) }

    // Animate progress bar on entry
    var progressVisible by remember { mutableStateOf(false) }
    val animatedProgress by animateFloatAsState(
        targetValue = if (progressVisible) 0.66f else 0f,
        animationSpec = tween(durationMillis = 800),
        label = "stepProgress"
    )
    LaunchedEffect(Unit) { progressVisible = true }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgLight)
    ) {
        // ── Scrollable content ────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // Extra bottom padding so content clears the sticky CTA
                .padding(bottom = 120.dp)
        ) {

            // ── Top Bar ───────────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgLight)
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Teal)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    "Verify Details",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = TextDark
                )
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(48.dp))
            }

            // ── Step Progress ─────────────────────────────────────────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "STEP 2 OF 3",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Teal,
                            letterSpacing = 1.2.sp
                        )
                        Text(
                            "Verification Progress",
                            fontSize = 14.sp,
                            color = TextDark,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        "${(animatedProgress * 100).toInt()}%",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Teal
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = Teal,
                    trackColor = ProgressTrack,
                    strokeCap = StrokeCap.Round
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Subtitle ──────────────────────────────────────────────────────
            Text(
                "Please ensure the information below matches your MyKad exactly. Correct any errors if found.",
                modifier = Modifier.padding(horizontal = 20.dp),
                fontSize = 13.sp,
                color = SubtleGray,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            // ── Captured Image ────────────────────────────────────────────────
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Captured ${document.type.name} Image",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = TextDark
                    )
                    TextButton(onClick = onRetake) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Teal, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retake", color = Teal, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF122828)),
                    contentAlignment = Alignment.Center
                ) {
                    if (capturedImage != null) {
                        // ── Real captured bitmap ──────────────────────────────
                        Image(
                            bitmap = capturedImage.asImageBitmap(),
                            contentDescription = "Captured document",
                            contentScale = ContentScale.Fit,    // Fit keeps full card visible
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                        )
                    } else {
                        // Fallback placeholder (only shown if bitmap missing)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🪪", fontSize = 40.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "${document.type.name} image captured",
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // ── Extracted Information ─────────────────────────────────────────
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("≡", fontSize = 18.sp, color = Teal)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("✏", fontSize = 14.sp, color = Teal)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Extracted Information",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = TextDark
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                VerifyField(
                    label = "FULL NAME",
                    value = fullName,
                    onValueChange = { fullName = it },
                    verified = fullName.isNotBlank()
                )

                Spacer(modifier = Modifier.height(12.dp))

                VerifyField(
                    label = when (document) {
                        is Passport  -> "PASSPORT NUMBER"
                        is MyTentera -> "MILITARY NUMBER"
                        is MyKAS     -> "SERVICE NUMBER"
                        else         -> "IC NUMBER"
                    },
                    value = icNumber,
                    onValueChange = { icNumber = it },
                    verified = icNumber.isNotBlank()
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        VerifyField(
                            label = "DATE OF BIRTH",
                            value = dateOfBirth,
                            onValueChange = { dateOfBirth = it },
                            verified = false
                        )
                    }
                    if (document is MyKad || document is Passport) {
                        Box(modifier = Modifier.weight(1f)) {
                            VerifyField(
                                label = "GENDER",
                                value = gender,
                                onValueChange = { gender = it },
                                verified = false
                            )
                        }
                    }
                }

                if (document is MyKad) {
                    Spacer(modifier = Modifier.height(12.dp))
                    VerifyField(
                        label = "ADDRESS",
                        value = address,
                        onValueChange = { address = it },
                        verified = false,
                        minLines = 3,
                        maxLines = 5,
                        showInfoIcon = true
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // ── Legal notice ──────────────────────────────────────────────────
            Column(
                modifier = Modifier.padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "By clicking confirm, you certify that the information provided above is accurate and matches your official identity document.",
                    fontSize = 11.sp,
                    color = SubtleGray,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🔒", fontSize = 11.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "END-TO-END ENCRYPTED",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = SubtleGray,
                        letterSpacing = 1.sp
                    )
                }
            }
        }

        // ── Sticky CTA — sits above navigation bar ────────────────────────────
        Button(
            onClick = {
                val edited = EditableFields(fullName, icNumber, dateOfBirth, gender, address, "")
                onConfirm(document.withEditedFields(edited))
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()          // respects gesture / 3-button nav bar
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .height(56.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Teal)
        ) {
            Text(
                "Confirm & Proceed",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("→", fontSize = 18.sp, color = Color.White)
        }
    }
}

// ── Reusable labelled text field ──────────────────────────────────────────────

@Composable
private fun VerifyField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    verified: Boolean,
    minLines: Int = 1,
    maxLines: Int = 1,
    showInfoIcon: Boolean = false
) {
    Column {
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = LabelGray,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            minLines = minLines,
            maxLines = maxLines,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor    = Teal,
                unfocusedBorderColor  = FieldBorder,
                focusedContainerColor    = FieldBg,
                unfocusedContainerColor  = FieldBg,
                focusedTextColor   = TextDark,
                unfocusedTextColor = TextDark
            ),
            trailingIcon = {
                when {
                    verified    -> Icon(Icons.Default.CheckCircle, contentDescription = "Verified", tint = GreenCheck, modifier = Modifier.size(20.dp))
                    showInfoIcon -> Icon(Icons.Default.Info, contentDescription = "Info", tint = SubtleGray, modifier = Modifier.size(18.dp))
                }
            },
            textStyle = TextStyle(fontSize = 15.sp, color = TextDark)
        )
    }
}