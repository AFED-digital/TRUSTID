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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
private val BgDark        = Color(0xFF121212)
private val AccentLime    = Color(0xFFE5FF60)
private val FieldBorder   = Color.White.copy(alpha = 0.08f)
private val FieldBg       = Color(0xFF1E1E1E)
private val LabelGray     = Color.Gray
private val TextLight     = Color.White
private val SubtleGray    = Color.Gray
private val GreenCheck    = Color(0xFF00C853)
private val ProgressTrack = Color.White.copy(alpha = 0.15f)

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
            .background(BgDark)
    ) {
        // ── Scrollable content ────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // Extra bottom padding so content clears the sticky CTA
                .padding(bottom = 120.dp)
        ) {

            // ── Segmented Top Progress Indicators ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .background(AccentLime, RoundedCornerShape(1.5.dp))
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .background(AccentLime, RoundedCornerShape(1.5.dp))
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(1.5.dp))
                )
            }

            // ── Top Bar ───────────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    "Verify Details",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = Color.White
                )
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.width(48.dp))
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ── Progress Info Row ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "STEP 2 OF 3",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentLime,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        "Confirm Captured Details",
                        fontSize = 14.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    "66%",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentLime
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Subtitle ──────────────────────────────────────────────────────
            Text(
                "Please verify that the auto-extracted information below matches your official identity card exactly. Tap on any field to make edits.",
                modifier = Modifier.padding(horizontal = 24.dp),
                fontSize = 13.sp,
                color = Color.Gray,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            // ── Side-by-Side Review Images ──
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Captured Document Photos",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                    TextButton(onClick = onRetake) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = AccentLime, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Retake", color = AccentLime, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Front Photo
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(110.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1E1E1E))
                            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val front = document.frontImage ?: capturedImage
                        if (front != null) {
                            Image(
                                bitmap = front.asImageBitmap(),
                                contentDescription = "Front Image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("FRONT", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Text("Missing Front", color = Color.Gray, fontSize = 11.sp)
                        }
                    }

                    // Back Photo (if applicable)
                    if (document.backImage != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(110.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1E1E1E))
                                .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = document.backImage!!.asImageBitmap(),
                                contentDescription = "Back Image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .background(Color.Black.copy(alpha = 0.6f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("BACK", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // ── Extracted Information ─────────────────────────────────────────
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Extracted Information",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color.White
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
                            verified = dateOfBirth.isNotBlank()
                        )
                    }
                    if (document is MyKad || document is Passport) {
                        Box(modifier = Modifier.weight(1f)) {
                            VerifyField(
                                label = "GENDER",
                                value = gender,
                                onValueChange = { gender = it },
                                verified = gender.isNotBlank()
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
                        verified = address.isNotBlank(),
                        minLines = 2,
                        maxLines = 4,
                        showInfoIcon = true
                    )
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // ── Legal notice ──────────────────────────────────────────────────
            Column(
                modifier = Modifier.padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "By clicking confirm, you certify that the information provided above is accurate and matches your official identity document.",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    textAlign = TextAlign.Center,
                    lineHeight = 16.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color.Gray,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "END-TO-END ENCRYPTED SECURE CONNECTION",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray,
                        letterSpacing = 1.sp
                    )
                }
            }
        }

        // ── Sticky CTA — Lime Yellow Button ────────────────────────────
        Button(
            onClick = {
                val edited = EditableFields(fullName, icNumber, dateOfBirth, gender, address, "")
                onConfirm(document.withEditedFields(edited))
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .height(52.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentLime,
                contentColor = Color.Black
            )
        ) {
            Text(
                "Confirm & Continue",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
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
                focusedBorderColor    = AccentLime,
                unfocusedBorderColor  = FieldBorder,
                focusedContainerColor    = FieldBg,
                unfocusedContainerColor  = FieldBg,
                focusedTextColor   = TextLight,
                unfocusedTextColor = TextLight
            ),
            trailingIcon = {
                when {
                    verified    -> Icon(Icons.Default.CheckCircle, contentDescription = "Verified", tint = GreenCheck, modifier = Modifier.size(20.dp))
                    showInfoIcon -> Icon(Icons.Default.Info, contentDescription = "Info", tint = SubtleGray, modifier = Modifier.size(18.dp))
                }
            },
            textStyle = TextStyle(fontSize = 15.sp, color = TextLight)
        )
    }
}