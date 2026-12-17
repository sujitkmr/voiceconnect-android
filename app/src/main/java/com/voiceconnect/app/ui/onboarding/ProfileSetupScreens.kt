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
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.filled.Block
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

/**
 * The only sign-up form: photo (optional), first name, date of birth, languages and city (optional).
 * Bio, interests and verification can be added later from the profile, so nobody is slowed down here.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutYouScreen(vm: OnboardingViewModel, state: OnboardingState, onDone: () -> Unit) {
    if (state.blockedUnderage) {
        OnboardingScaffold(
            title = "Sorry, you can't use VoiceConnect",
            subtitle = "VoiceConnect is only for adults aged 18 and over. Your details have not been saved.",
            step = null,
            onBack = null,
            hero = Icons.Filled.Block,
        ) {}
        return
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) vm.setAvatar(uri)
    }
    OnboardingScaffold(
        title = "Tell us about you",
        subtitle = "Only your first name, age and city are shown to others.",
        step = null,
        onBack = null,
        error = state.error,
        onErrorShown = vm::clearError,
        bottom = { PrimaryButton("Start talking", { vm.finishSignup(onDone) }, loading = state.loading) },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                Avatar(state.avatar?.toString(), state.fullName.ifBlank { "You" }, "me", 104.dp)
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 4.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(VcColors.headerBrush)
                        .clickable(role = Role.Button, onClickLabel = "Choose profile photo") {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
            Text(if (state.avatar == null) "Add a photo (optional)" else "Looks good", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
        }
        FieldLabel("On VoiceConnect I want to", required = true)
        RolePicker(state.role, vm::setRole, state.fieldErrors["role"])
        if (state.role == com.voiceconnect.core.model.UserRole.LISTENER) {
            FieldLabel("Your rate", required = true)
            RateStepper(state.ratePerMinute, vm::setRate)
        }
        VcTextField(state.fullName, vm::setFullName, "Your name", placeholder = "Priya Sharma", required = true, leadingIcon = Icons.Outlined.Person, error = state.fieldErrors["name"])
        FieldLabel("Date of birth", required = true)
        DobField(state.dateOfBirth, state.fieldErrors["dob"]) { vm.setDateOfBirth(it) }
        FieldLabel("Languages you speak", required = true)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Language.entries.forEach { l ->
                SelectChip(l.displayName, l.code in state.languages, { vm.toggleLanguage(l.code) })
            }
        }
        VcTextField(state.city, vm::setCity, "City (optional)", placeholder = "Bengaluru", leadingIcon = Icons.Outlined.LocationCity)
        InfoStrip(Icons.Outlined.Lock, "We never ask for your exact location or your contacts. Your date of birth is never shown.")
    }
}

/**
 * O8 Verification. The selfie is taken with the system camera app through a FileProvider URI,
 * so VoiceConnect needs no CAMERA permission. The ID is optional and chosen with the Photo Picker.
 */
@Composable
fun VerificationScreen(vm: OnboardingViewModel, state: OnboardingState, onBack: () -> Unit, onNext: () -> Unit) {
    val me by com.voiceconnect.app.ui.appContainer().profile.me.collectAsStateWithLifecycle()
    LaunchedEffect(me?.selfieStatus, me?.idStatus) { me?.let { vm.loadVerification(it.selfieStatus, it.idStatus) } }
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
        title = "Get verified",
        subtitle = "Verified profiles get a blue tick and more calls. It takes a minute.",
        step = null,
        onBack = onBack,
        error = state.error,
        onErrorShown = vm::clearError,
        bottom = {
            PrimaryButton("Done", onNext, loading = state.loading)
        },
    ) {
        VerificationRow(Icons.Filled.PhoneAndroid, "Mobile number", VerificationStatus.VERIFIED, null, null)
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
