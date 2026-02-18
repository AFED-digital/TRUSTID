package com.afeddigital.trustid.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afeddigital.trustid.core.Gender
import com.afeddigital.trustid.core.MyKad

// Brand Colors matching HTML design
private val PrimaryColor = Color(0xFF006275)
private val BackgroundLight = Color(0xFFF5F8F8)
private val BackgroundDark = Color(0xFF0F2023)
private val TextDark = Color(0xFF0C1A1D)
private val SlateGray = Color(0xFF64748B)
private val EmeraldGreen = Color(0xFF10B981)

/**
 * Verification screen to review and edit extracted MyKad data
 * Matches HTML design with teal theme (#006275)
 *
 * Shows:
 * - Progress bar (Step 2 of 3 - 66%)
 * - Captured MyKad image with retake option
 * - Editable form fields
 * - Confirm & Proceed button
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerifyDetailsScreen(
    myKad: MyKad,
    onConfirm: (MyKad) -> Unit,
    onRetake: () -> Unit,
    onBack: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val backgroundColor = if (isDark) BackgroundDark else BackgroundLight
    val textColor = if (isDark) Color.White else TextDark

    // Editable state for form fields
    var fullName by remember { mutableStateOf(myKad.fullName ?: "") }
    var icNumber by remember { mutableStateOf(myKad.icNumber ?: "") }
    var dateOfBirth by remember { mutableStateOf(myKad.dateOfBirth ?: "") }
    var gender by remember { mutableStateOf(myKad.gender ?: "") }
    var address by remember { mutableStateOf(myKad.address ?: "") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
        ) {
            // TopAppBar
            CustomTopAppBar(
                onBack = onBack,
                isDark = isDark
            )

            // Scrollable content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 100.dp) // Space for fixed button
            ) {
                // Progress Bar
                ProgressSection(
                    currentStep = 2,
                    totalSteps = 3,
                    progress = 0.66f,
                    isDark = isDark
                )

                // Instruction
                InstructionText(isDark = isDark)

                // Captured Image Section
                CapturedImageSection(
                    image = myKad.frontImage,
                    onRetake = onRetake,
                    isDark = isDark
                )

                // Form Section Header
                FormSectionHeader(isDark = isDark)

                // Form Fields
                FormFields(
                    fullName = fullName,
                    onFullNameChange = { fullName = it },
                    icNumber = icNumber,
                    onIcNumberChange = { icNumber = it },
                    dateOfBirth = dateOfBirth,
                    onDateOfBirthChange = { dateOfBirth = it },
                    gender = gender as String,
                    onGenderChange = { gender = it },
                    address = address,
                    onAddressChange = { address = it },
                    isDark = isDark
                )

                // Disclaimer
                DisclaimerSection(isDark = isDark)
            }
        }

        // Fixed bottom button
        FixedBottomButton(
            onClick = {
                val updatedMyKad = myKad.copy(
                    fullName = fullName,
                    icNumber = icNumber,
                    dateOfBirth = dateOfBirth,
                    gender = gender as Gender?,
                    address = address
                )
                onConfirm(updatedMyKad)
            },
            isDark = isDark
        )
    }
}

@Composable
private fun CustomTopAppBar(
    onBack: () -> Unit,
    isDark: Boolean
) {
    val backgroundColor = if (isDark) BackgroundDark.copy(alpha = 0.8f) else BackgroundLight.copy(alpha = 0.8f)
    val textColor = if (isDark) Color.White else TextDark

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = backgroundColor,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Back button
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = PrimaryColor
                )
            }

            // Title (centered with padding to account for back button)
            Text(
                text = "Verify Details",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 40.dp), // Balance the back button
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ProgressSection(
    currentStep: Int,
    totalSteps: Int,
    progress: Float,
    isDark: Boolean
) {
    val textColor = if (isDark) Color.White else TextDark

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = "STEP $currentStep OF $totalSteps",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryColor,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = "Verification Progress",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor
                )
            }
            Text(
                text = "${(progress * 100).toInt()}%",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = PrimaryColor
            )
        }

        // Progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(9999.dp))
                .background(PrimaryColor.copy(alpha = 0.2f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .clip(RoundedCornerShape(9999.dp))
                    .background(PrimaryColor)
            )
        }
    }
}

@Composable
private fun InstructionText(isDark: Boolean) {
    val textColor = if (isDark) SlateGray.copy(alpha = 0.7f) else SlateGray

    Text(
        text = "Please ensure the information below matches your MyKad exactly. Correct any errors if found.",
        fontSize = 14.sp,
        color = textColor,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        lineHeight = 20.sp
    )
}

@Composable
private fun CapturedImageSection(
    image: Bitmap?,
    onRetake: () -> Unit,
    isDark: Boolean
) {
    val textColor = if (isDark) Color.White else TextDark

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp, bottom = 8.dp)
    ) {
        // Section header with retake button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Captured MyKad Image",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            Row(
                modifier = Modifier.clickable(onClick = onRetake),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = PrimaryColor
                )
                Text(
                    text = "Retake",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryColor
                )
            }
        }

        // Image card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.58f)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = 2.dp,
                    color = PrimaryColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable { /* TODO: Show full screen */ }
        ) {
            if (image != null) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = "Captured MyKad",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Hover overlay effect (zoom icon)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Zoom",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(40.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isDark) Color(0xFF1A2E32) else Color(0xFFF1F5F9)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = SlateGray.copy(alpha = 0.4f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "No image captured",
                            color = SlateGray.copy(alpha = 0.6f),
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormSectionHeader(isDark: Boolean) {
    val textColor = if (isDark) Color.White else TextDark

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 32.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Edit,
            contentDescription = null,
            tint = PrimaryColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = "Extracted Information",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}

@Composable
private fun FormFields(
    fullName: String,
    onFullNameChange: (String) -> Unit,
    icNumber: String,
    onIcNumberChange: (String) -> Unit,
    dateOfBirth: String,
    onDateOfBirthChange: (String) -> Unit,
    gender: String,
    onGenderChange: (String) -> Unit,
    address: String,
    onAddressChange: (String) -> Unit,
    isDark: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Full Name with verification checkmark
        VerifiedTextField(
            label = "Full Name",
            value = fullName,
            onValueChange = onFullNameChange,
            isVerified = fullName.isNotBlank(),
            isDark = isDark
        )

        // IC Number with verification checkmark
        VerifiedTextField(
            label = "IC Number",
            value = icNumber,
            onValueChange = onIcNumberChange,
            isVerified = icNumber.isNotBlank() && icNumber.contains("-"),
            isDark = isDark
        )

        // Date of Birth & Gender (2 columns)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                StandardTextField(
                    label = "Date of Birth",
                    value = dateOfBirth,
                    onValueChange = onDateOfBirthChange,
                    isDark = isDark
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                StandardTextField(
                    label = "Gender",
                    value = gender.uppercase(),
                    onValueChange = onGenderChange,
                    isDark = isDark
                )
            }
        }

        // Address (multi-line)
        AddressTextField(
            label = "Address",
            value = address,
            onValueChange = onAddressChange,
            isDark = isDark
        )
    }
}

@Composable
private fun VerifiedTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isVerified: Boolean,
    isDark: Boolean
) {
    val textColor = if (isDark) Color.White else TextDark
    val bgColor = if (isDark) Color(0xFF1A2E32) else Color.White
    val borderColor = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label.uppercase(),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = SlateGray,
            letterSpacing = 1.5.sp,
            modifier = Modifier.padding(start = 4.dp)
        )

        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = bgColor,
                    unfocusedContainerColor = bgColor,
                    focusedBorderColor = PrimaryColor,
                    unfocusedBorderColor = borderColor,
                    focusedTextColor = textColor,
                    unfocusedTextColor = textColor
                ),
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            )

            // Verified checkmark
            if (isVerified) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Verified",
                    tint = EmeraldGreen,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 12.dp)
                        .size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun StandardTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isDark: Boolean
) {
    val textColor = if (isDark) Color.White else TextDark
    val bgColor = if (isDark) Color(0xFF1A2E32) else Color.White
    val borderColor = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label.uppercase(),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = SlateGray,
            letterSpacing = 1.5.sp,
            modifier = Modifier.padding(start = 4.dp)
        )

        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = bgColor,
                unfocusedContainerColor = bgColor,
                focusedBorderColor = PrimaryColor,
                unfocusedBorderColor = borderColor,
                focusedTextColor = textColor,
                unfocusedTextColor = textColor
            ),
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        )
    }
}

@Composable
private fun AddressTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isDark: Boolean
) {
    val textColor = if (isDark) Color.White else TextDark
    val bgColor = if (isDark) Color(0xFF1A2E32) else Color.White
    val borderColor = if (isDark) Color(0xFF334155) else Color(0xFFE2E8F0)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label.uppercase(),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = SlateGray,
            letterSpacing = 1.5.sp,
            modifier = Modifier.padding(start = 4.dp)
        )

        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = bgColor,
                    unfocusedContainerColor = bgColor,
                    focusedBorderColor = PrimaryColor,
                    unfocusedBorderColor = borderColor,
                    focusedTextColor = textColor,
                    unfocusedTextColor = textColor
                ),
                minLines = 3,
                maxLines = 4,
                textStyle = LocalTextStyle.current.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 20.sp
                )
            )

            // Info icon
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = if (isDark) SlateGray.copy(alpha = 0.4f) else Color(0xFFCBD5E1),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 12.dp, end = 12.dp)
                    .size(14.dp)
            )
        }
    }
}

@Composable
private fun DisclaimerSection(isDark: Boolean) {
    val textColor = if (isDark) SlateGray.copy(alpha = 0.5f) else Color(0xFF94A3B8)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "By clicking confirm, you certify that the information provided above is accurate and matches your official identity document.",
            fontSize = 11.sp,
            color = textColor,
            textAlign = TextAlign.Center,
            lineHeight = 16.sp
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = PrimaryColor.copy(alpha = 0.6f),
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "END-TO-END ENCRYPTED",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = PrimaryColor.copy(alpha = 0.6f),
                letterSpacing = 1.5.sp
            )
        }
    }
}

@Composable
private fun FixedBottomButton(
    onClick: () -> Unit,
    isDark: Boolean
) {
    val bgColor = if (isDark) BackgroundDark.copy(alpha = 0.9f) else BackgroundLight.copy(alpha = 0.9f)
    val borderColor = if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0)

    Surface(
        modifier = Modifier
            .fillMaxWidth(),
        color = bgColor,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Top border
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(borderColor)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Confirm button
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryColor,
                    contentColor = Color.White
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 8.dp,
                    pressedElevation = 4.dp
                )
            ) {
                Text(
                    text = "Confirm & Proceed",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}