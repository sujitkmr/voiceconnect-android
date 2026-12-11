package com.voiceconnect.app.ui.onboarding

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.LocationCity
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.voiceconnect.app.ui.components.Avatar
import com.voiceconnect.app.ui.components.FieldLabel
import com.voiceconnect.app.ui.components.InfoStrip
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.SelectChip
import com.voiceconnect.app.ui.components.TextLinkButton
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.components.VcTextField
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.core.domain.Validators
import com.voiceconnect.core.model.INTERESTS
import com.voiceconnect.core.model.Language
import com.voiceconnect.core.model.VerificationStatus
import java.io.File
import java.time.format.DateTimeFormatter

val INDIAN_STATES = listOf(
    "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chhattisgarh", "Goa", "Gujarat", "Haryana",
    "Himachal Pradesh", "Jharkhand", "Karnataka", "Kerala", "Madhya Pradesh", "Maharashtra", "Manipur",
    "Meghalaya", "Mizoram", "Nagaland", "Odisha", "Punjab", "Rajasthan", "Sikkim", "Tamil Nadu", "Telangana",
    "Tripura", "Uttar Pradesh", "Uttarakhand", "West Bengal", "Andaman and Nicobar Islands", "Chandigarh",
    "Dadra and Nagar Haveli and Daman and Diu", "Delhi", "Jammu and Kashmir", "Ladakh", "Lakshadweep", "Puducherry",
)

/** O6 Personal details. The photo comes from the system Photo Picker, so no storage permission is needed. */
@Composable
fun PersonalDetailsScreen(vm: OnboardingViewModel, state: OnboardingState, onBack: () -> Unit, onNext: () -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) vm.setAvatar(uri)
    }
    OnboardingScaffold(
        title = "Your personal details",
        subtitle = "Only your first name, age and city are shown to others.",
        step = 4,
        onBack = onBack,
        error = state.error,
        onErrorShown = vm::clearError,
        bottom = { PrimaryButton("Next", { vm.savePersonal(onNext) }, loading = state.loading) },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Avatar(state.avatar?.toString(), state.fullName.ifBlank { "You" }, "me", 120.dp)
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 4.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(VcColors.headerBrush)
                        .clickable(role = Role.Button, onClickLabel = "Choose profile photo") {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
            TextLinkButton(if (state.avatar == null) "Add photo (optional)" else "Change photo", {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            })
        }
        VcTextField(state.fullName, vm::setFullName, "Full name", placeholder = "Priya Sharma", required = true, leadingIcon = Icons.Outlined.Person, error = state.fieldErrors["name"])
        Column {
            FieldLabel("Date of birth", required = true)
            Text(
                state.dateOfBirth?.format(DateTimeFormatter.ofPattern("d MMM yyyy")) ?: "",
                style = MaterialTheme.typography.bodyLarge,
                color = VcColors.TextSecondary,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        VcTextField(state.city, vm::setCity, "City", placeholder = "Bengaluru", required = true, leadingIcon = Icons.Outlined.LocationCity, error = state.fieldErrors["city"])
        StateDropdown(state.state, vm::setStateName, state.fieldErrors["state"])
        InfoStrip(Icons.Outlined.Lock, "We never ask for your exact location or your contacts.")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StateDropdown(value: String, onSelect: (String) -> Unit, error: String?) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        FieldLabel("State", required = true)
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
            OutlinedTextField(
                value = value,
                onValueChange = {},
                readOnly = true,
                placeholder = { Text("Select your state") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                shape = MaterialTheme.shapes.small,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = VcColors.Primary,
                    unfocusedBorderColor = VcColors.LavenderStrong,
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.exposedDropdownSize()) {
                INDIAN_STATES.forEach { s ->
                    DropdownMenuItem(text = { Text(s) }, onClick = { onSelect(s); expanded = false })
                }
            }
        }
    }
}

/** O7 Languages, About Me and interests. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileDetailsScreen(vm: OnboardingViewModel, state: OnboardingState, onBack: () -> Unit, onNext: () -> Unit) {
    OnboardingScaffold(
        title = "Complete your profile",
        subtitle = "Help others find someone who speaks their language.",
        step = 5,
        onBack = onBack,
        error = state.error,
        onErrorShown = vm::clearError,
        bottom = { PrimaryButton("Next", { vm.saveDetails(onNext) }, loading = state.loading, enabled = state.languages.isNotEmpty()) },
    ) {
        FieldLabel("Languages you speak (pick one or more)", required = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Language.entries.forEach { l ->
                SelectChip(l.displayName, l.code in state.languages, { vm.toggleLanguage(l.code) })
            }
        }
        VcTextField(
            value = state.bio,
            onValueChange = vm::setBio,
            label = "About me (optional)",
            placeholder = "A few words about yourself…",
            singleLine = false,
            minLines = 3,
            maxLength = Validators.BIO_MAX,
            error = state.bioError,
        )
        Text(
            "Don't include phone numbers, links, UPI IDs or social media handles.",
            style = MaterialTheme.typography.bodySmall,
            color = VcColors.TextSecondary,
        )
        FieldLabel("Interests (optional, up to 6)", required = false)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            INTERESTS.forEach { i -> SelectChip(i, i in state.interests, { vm.toggleInterest(i) }) }
        }
    }
}

/**
 * O8 Verification. The selfie is taken with the system camera app through a FileProvider URI,
 * so VoiceConnect needs no CAMERA permission. The ID is optional and chosen with the Photo Picker.
 */
@Composable
fun VerificationScreen(vm: OnboardingViewModel, state: OnboardingState, onBack: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    var pendingSelfie by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingSelfie
        if (ok && uri != null) vm.uploadSelfie(uri)
    }
    val idPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) vm.uploadId(uri)
    }
    OnboardingScaffold(
        title = "Show you're a real person",
        subtitle = "Verified profiles get a blue tick and more calls.",
        step = 6,
        onBack = onBack,
        error = state.error,
        onErrorShown = vm::clearError,
        bottom = {
            PrimaryButton("Next", onNext, loading = state.loading)
            if (state.selfieStatus == VerificationStatus.NOT_STARTED) TextLinkButton("Skip for now", onNext)
        },
    ) {
        VerificationRow(Icons.Filled.PhoneAndroid, "Mobile number", VerificationStatus.VERIFIED, null, null)
        VerificationRow(
            Icons.Filled.Email, "Email",
            if (state.emailVerified) VerificationStatus.VERIFIED else VerificationStatus.NOT_STARTED,
            null, null,
            notStartedText = "Not added",
        )
        VerificationRow(
            Icons.Filled.Face, "Selfie check", state.selfieStatus, "Take selfie",
            {
                val dir = File(context.cacheDir, "verification").apply { mkdirs() }
                val file = File(dir, "selfie.jpg")
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                pendingSelfie = uri
                camera.launch(uri)
            },
            notStartedText = "A photo our team compares with your profile",
        )
        VerificationRow(
            Icons.Filled.Badge, "ID check (optional)", state.idStatus, "Upload",
            { idPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            notStartedText = "Used only to confirm your age, deleted after review",
        )
        InfoStrip(Icons.Outlined.Lock, "Verification photos are reviewed by our team, never shown on your profile, and deleted within 30 days of a decision.")
    }
}

@Composable
private fun VerificationRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    status: VerificationStatus,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    notStartedText: String = "Not started",
) {
    VcCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = VcColors.Primary, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
                val (statusIcon, statusText, color) = when (status) {
                    VerificationStatus.VERIFIED -> Triple(Icons.Filled.CheckCircle, "Verified", VcColors.Success)
                    VerificationStatus.PENDING -> Triple(Icons.Filled.Schedule, "Submitted, under review", VcColors.Warning)
                    VerificationStatus.REJECTED -> Triple(Icons.Filled.Schedule, "Not accepted, please try again", VcColors.Danger)
                    VerificationStatus.NOT_STARTED -> Triple(null, notStartedText, VcColors.TextSecondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (statusIcon != null) {
                        Icon(statusIcon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(statusText, style = MaterialTheme.typography.bodySmall, color = color)
                }
            }
            if (onAction != null && actionLabel != null && (status == VerificationStatus.NOT_STARTED || status == VerificationStatus.REJECTED)) {
                Text(
                    actionLabel,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(VcColors.buttonBrush)
                        .clickable(role = Role.Button, onClick = onAction)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}
