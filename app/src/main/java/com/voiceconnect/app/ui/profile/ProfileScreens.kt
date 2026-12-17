package com.voiceconnect.app.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voiceconnect.app.BuildConfig
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.Avatar
import com.voiceconnect.app.ui.components.ConfirmDialog
import com.voiceconnect.app.ui.components.GradientTopBar
import com.voiceconnect.app.ui.components.InfoStrip
import com.voiceconnect.app.ui.components.OutlineButton
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.SelectChip
import com.voiceconnect.app.ui.components.SettingRow
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.components.VcTextField
import com.voiceconnect.app.ui.components.FieldLabel
import com.voiceconnect.app.ui.onboarding.LegalDoc
import com.voiceconnect.app.ui.onboarding.PrivacySettingsBlock
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.core.domain.Validators
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import com.voiceconnect.app.ui.components.TextLinkButton
import com.voiceconnect.core.model.AccountStatus
import com.voiceconnect.core.model.INTERESTS
import com.voiceconnect.core.model.Language
import com.voiceconnect.core.model.PrivacySettings
import com.voiceconnect.core.model.VerificationStatus
import com.voiceconnect.core.safety.ContentScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** P1 Profile and settings. */
@Composable
fun MyProfileScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onVerify: () -> Unit,
    onHelp: () -> Unit,
    onPrivacy: () -> Unit,
    onLegal: (LegalDoc) -> Unit,
    onDelete: () -> Unit,
    onLoggedOut: () -> Unit,
    onVoiceTest: () -> Unit = {},
    onSafety: () -> Unit = {},
    onWallet: () -> Unit = {},
) {
    val container = appContainer()
    val me by container.profile.me.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var confirmLogout by remember { mutableStateOf(false) }
    var photoMessage by remember { mutableStateOf<String?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: android.net.Uri? ->
        if (uri != null) scope.launch {
            photoMessage = try { container.profile.updateAvatar(uri); "Photo updated" } catch (e: AppException) { e.userMessage }
        }
    }
    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Profile", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val p = me
            if (p != null) {
                Avatar(
                    p.avatarUrl, p.displayName.ifBlank { "Me" }, p.id, 96.dp,
                    modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Change photo") {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                )
                TextLinkButton("Change photo", { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                photoMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary) }
                Text(p.fullName, style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary)
                Text(
                    when (p.status) {
                        AccountStatus.UNDER_REVIEW -> "Profile under review"
                        AccountStatus.ACTIVE -> if (p.selfieStatus == VerificationStatus.VERIFIED) "Verified profile" else "Active"
                        AccountStatus.SUSPENDED -> "Account suspended. Contact support."
                        AccountStatus.PENDING_DELETION -> "Account scheduled for deletion"
                        AccountStatus.ONBOARDING -> "Finish signing up"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = VcColors.Primary,
                )
                Spacer(Modifier.height(6.dp))
            }
            Column(Modifier.widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (p?.status == AccountStatus.SUSPENDED) {
                    InfoStrip(Icons.Outlined.Lock, "Your account is suspended after a safety review, so you can't make or receive calls. Write to ${BuildConfig.SUPPORT_EMAIL} if you think this is a mistake.")
                }
                me?.role?.let { r ->
                    SettingRow(
                        Icons.Outlined.Person,
                        r.label,
                        subtitle = "Set at sign-up and can't be changed" +
                            if (r == com.voiceconnect.core.model.UserRole.LISTENER) " · ₹${me?.ratePerMinuteChips}/min" else "",
                    )
                }
                SettingRow(Icons.Outlined.Edit, "Edit profile", subtitle = "Languages, about me, interests", onClick = onEdit)
                if (p?.isListener == false) {
                    SettingRow(Icons.Outlined.AccountBalanceWallet, "Wallet", subtitle = "Balance, add money, transactions", onClick = onWallet)
                    SettingRow(Icons.Outlined.Shield, "Safety", subtitle = "Blocked people, reports, guidelines", onClick = onSafety)
                }
                SettingRow(
                    Icons.Outlined.VerifiedUser, "Get verified",
                    subtitle = when (p?.selfieStatus) {
                        VerificationStatus.VERIFIED -> "You're verified"
                        VerificationStatus.PENDING -> "Selfie submitted, under review"
                        VerificationStatus.REJECTED -> "Not accepted. Tap to try again"
                        else -> "Take a selfie to get the blue tick"
                    },
                    onClick = onVerify,
                )
                if (BuildConfig.AGORA_TEST_APP_ID.isNotBlank()) {
                    SettingRow(Icons.Outlined.Phone, "Voice test", subtitle = "Test a real call between two phones", onClick = onVoiceTest)
                }
                SettingRow(Icons.AutoMirrored.Outlined.HelpOutline, "Help and support", subtitle = "Common questions and contact", onClick = onHelp)
                SettingRow(Icons.Outlined.Lock, "Privacy and calls", subtitle = "Who can call me, online status, notifications", onClick = onPrivacy)
                SettingRow(Icons.Outlined.Policy, "Privacy Policy", onClick = { onLegal(LegalDoc.PRIVACY) })
                SettingRow(Icons.Outlined.Description, "Terms of Service", onClick = { onLegal(LegalDoc.TERMS) })
                SettingRow(Icons.Outlined.Gavel, "Community Guidelines", onClick = { onLegal(LegalDoc.GUIDELINES) })
                SettingRow(Icons.AutoMirrored.Outlined.Logout, "Log out", onClick = { confirmLogout = true })
                SettingRow(Icons.Outlined.DeleteForever, "Delete account", subtitle = "Permanently delete your account and data", onClick = onDelete, tint = VcColors.Danger)
                Text(
                    "VoiceConnect ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = VcColors.TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
    if (confirmLogout) {
        ConfirmDialog(
            title = "Log out?",
            message = "You can log back in with your mobile number.",
            confirmText = "Log out",
            onConfirm = {
                confirmLogout = false
                scope.launch {
                    container.endSession(notifyServer = true)
                    // Navigation must happen on the main thread, whichever thread the session clear resumed on.
                    withContext(Dispatchers.Main.immediate) { onLoggedOut() }
                }
            },
            onDismiss = { confirmLogout = false },
        )
    }
}

/** Edit languages, about me and interests after onboarding. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileScreen(snackbar: SnackbarHostState, onBack: () -> Unit) {
    val container = appContainer()
    val me by container.profile.me.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var languages by remember(me) { mutableStateOf(me?.languages?.toSet() ?: emptySet()) }
    var bio by remember(me) { mutableStateOf(me?.bio ?: "") }
    var interests by remember(me) { mutableStateOf(me?.interests?.toSet() ?: emptySet()) }
    var bioError by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val screen = remember { ContentScreen() }
    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Edit profile", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            FieldLabel("Languages", required = true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Language.entries.forEach { l ->
                    SelectChip(l.displayName, l.code in languages, { languages = if (l.code in languages) languages - l.code else languages + l.code })
                }
            }
            VcTextField(bio, { bio = it; bioError = null }, "About me", singleLine = false, minLines = 3, maxLength = Validators.BIO_MAX, error = bioError)
            FieldLabel("Interests", required = false)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                INTERESTS.forEach { i ->
                    SelectChip(i, i in interests, { interests = if (i in interests) interests - i else if (interests.size < 6) interests + i else interests })
                }
            }
            InfoStrip(Icons.Outlined.Lock, "Changes to your About me are reviewed before others see them.")
            PrimaryButton("Save", {
                val issue = screen.screen(bio).firstOrNull()
                if (issue != null) { bioError = issue.message; return@PrimaryButton }
                saving = true
                scope.launch {
                    try {
                        container.profile.saveDetails(languages.toList(), bio, interests.toList())
                        snackbar.showSnackbar("Profile saved")
                        onBack()
                    } catch (e: AppException) {
                        snackbar.showSnackbar(e.userMessage)
                    } finally { saving = false }
                }
            }, loading = saving, enabled = languages.isNotEmpty())
        }
    }
}

/** Privacy settings after onboarding; each change is saved straight away. */
@Composable
fun PrivacySettingsScreen(snackbar: SnackbarHostState, onBack: () -> Unit) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<PrivacySettings?>(null) }
    LaunchedEffect(Unit) { settings = runCatching { container.profile.privacy() }.getOrDefault(PrivacySettings()) }
    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Privacy and calls", onBack)
        Column(Modifier.padding(16.dp)) {
            settings?.let { s ->
                PrivacySettingsBlock(s) { updated ->
                    settings = updated
                    scope.launch {
                        try { container.profile.updatePrivacy(updated) } catch (e: AppException) { snackbar.showSnackbar(e.userMessage); settings = s }
                    }
                }
            }
        }
    }
}

/**
 * P3 Delete account. Required by Google Play: deletion starts in the app, with a public web page
 * for people who no longer have the app. A 30-day grace period lets people change their mind.
 */
@Composable
fun DeleteAccountScreen(snackbar: SnackbarHostState, onBack: () -> Unit, onDeleted: () -> Unit) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var scheduled by remember { mutableStateOf<Long?>(null) }
    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Delete account", if (scheduled != null) onDeleted else onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (scheduled != null) {
                VcCard {
                    Text("Your account will be deleted", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Deletion completes on ${DateFormat.getDateInstance(DateFormat.LONG).format(Date(scheduled!!))}. " +
                            "Until then your profile is hidden. Log in before that date if you change your mind.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                PrimaryButton("Done", onDeleted)
                return@Column
            }
            VcCard {
                Text("What we delete", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Bullet("Your profile, photos, About me, languages and interests")
                Bullet("Verification selfies and ID images")
                Bullet("Your favourites, blocks and settings")
                Bullet("Your phone number and email, after the retention period below")
            }
            VcCard {
                Text("What we keep, and for how long", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Bullet("Purchase and call billing records: up to 8 years, as Indian tax and company law require")
                Bullet("Reports and moderation decisions about your account: 1 year, to prevent abuse and banned users rejoining")
                Bullet("These are kept separately and are not used for anything else")
            }
            InfoStrip(Icons.Outlined.Payments, "Unused balance is lost when the account is deleted and can't be refunded, except where the law requires.")
            VcTextField(typed, { typed = it.uppercase().take(6) }, "Type DELETE to confirm", required = true)
            PrimaryButton("Delete my account", {
                busy = true
                scope.launch {
                    try {
                        val r = container.profile.requestAccountDeletion()
                        container.endSession(notifyServer = false)
                        scheduled = r.scheduledForEpochMs
                    } catch (e: AppException) {
                        snackbar.showSnackbar(e.userMessage)
                    } finally { busy = false }
                }
            }, enabled = typed == "DELETE", loading = busy)
            OutlineButton("Delete from the web instead", {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.DELETE_ACCOUNT_URL))) }
            })
        }
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.padding(top = 6.dp)) {
        Text("•  ", style = MaterialTheme.typography.bodyMedium)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextPrimary)
    }
}
