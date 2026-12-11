package com.voiceconnect.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.runtime.LaunchedEffect
import com.voiceconnect.app.BuildConfig
import com.voiceconnect.app.ui.components.InfoStrip
import com.voiceconnect.app.ui.components.LogoMark
import com.voiceconnect.app.ui.components.OtpField
import com.voiceconnect.app.ui.components.OutlineButton
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.TextLinkButton
import com.voiceconnect.app.ui.components.VcTextField
import com.voiceconnect.app.ui.theme.VcColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Welcome. One button for everyone: new and returning users both continue with their mobile number,
 * and the server knows which they are.
 */
@Composable
fun WelcomeScreen(onContinue: () -> Unit) {
    Box(Modifier.fillMaxSize().background(VcColors.softBrush)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .widthIn(max = 480.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(36.dp))
            LogoMark(size = 84.dp, tint = VcColors.Primary)
            Spacer(Modifier.height(8.dp))
            Text("VoiceConnect", style = MaterialTheme.typography.headlineSmall, color = VcColors.Primary)
            Text("Talk • Connect • Make Friends", style = MaterialTheme.typography.bodyMedium, color = VcColors.PrimaryDark)
            Spacer(Modifier.height(28.dp))
            HeroIcon(Icons.Filled.Forum, size = 180.dp)
            Spacer(Modifier.height(28.dp))
            Text(
                "A safe and trusted place for voice calls",
                style = MaterialTheme.typography.titleLarge,
                color = VcColors.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Promise(Icons.Filled.VerifiedUser, "Real people, reviewed by our team")
                Promise(Icons.Filled.PhonelinkLock, "Your number is never shown to anyone")
                Promise(Icons.Filled.Flag, "Report or block anyone, any time")
            }
            Spacer(Modifier.height(28.dp))
            PrimaryButton("Continue with mobile number", onContinue, icon = Icons.Filled.Call)
            Spacer(Modifier.height(12.dp))
            Text(
                "New here or coming back, it's the same quick step. For adults aged 18 and over only.",
                style = MaterialTheme.typography.bodySmall,
                color = VcColors.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Promise(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = VcColors.Primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextPrimary)
    }
}

private val DOB_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * Date of birth field with a neutral picker: any date can be chosen and the minimum age isn't
 * shown, so people can't simply pick a qualifying year.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DobField(value: LocalDate?, error: String?, onPick: (LocalDate) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
                .border(1.dp, if (error != null) VcColors.Danger else VcColors.LavenderStrong, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClickLabel = "Choose date of birth") { showPicker = true }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = VcColors.PrimaryDark)
            Spacer(Modifier.width(12.dp))
            Text(
                value?.format(DOB_FORMAT) ?: "Date of birth",
                style = MaterialTheme.typography.bodyLarge,
                color = if (value == null) VcColors.TextSecondary else VcColors.TextPrimary,
            )
        }
        error?.let { Text(it, color = VcColors.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, top = 4.dp)) }
    }
    if (showPicker) {
        val thisYear = LocalDate.now().year
        val pickerState = rememberDatePickerState(initialDisplayMode = DisplayMode.Input, yearRange = (thisYear - 100)..thisYear)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = pickerState) }
    }
}

/** Step 1 of 2 (sign-up) or 1 of 1 (log in): mobile number, plus one tick for 18+ and the legal terms. */
@Composable
fun MobileScreen(vm: OnboardingViewModel, state: OnboardingState, onBack: () -> Unit, onOpenLegal: (LegalDoc) -> Unit, onSent: () -> Unit) {
    OnboardingScaffold(
        title = "Enter your mobile number",
        subtitle = "We'll send a 6-digit code by SMS. That's all you need to log in.",
        step = null,
        onBack = onBack,
        error = state.error,
        onErrorShown = vm::clearError,
        hero = Icons.Filled.Sms,
        bottom = { PrimaryButton("Send code", { vm.sendOtp(onSent) }, loading = state.loading, enabled = state.mobile.length == 10 && state.agreed) },
    ) {
        VcTextField(
            value = state.mobile,
            onValueChange = vm::setMobile,
            label = "Mobile number",
            placeholder = "10-digit number",
            required = true,
            error = state.mobileError,
            keyboardType = KeyboardType.Phone,
            imeAction = ImeAction.Done,
            onDone = { vm.sendOtp(onSent) },
            trailing = null,
            leadingIcon = null,
            modifier = Modifier,
        )
        Text("+91 India", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Checkbox(checked = state.agreed, onCheckedChange = vm::setAgreed, colors = CheckboxDefaults.colors(checkedColor = VcColors.Primary))
            Text(
                "I'm 18 or older and I agree to the Terms, Privacy Policy and Community Guidelines.",
                style = MaterialTheme.typography.bodyMedium,
                color = VcColors.TextPrimary,
                modifier = Modifier.weight(1f).clickable(role = Role.Checkbox) { vm.setAgreed(!state.agreed) }.padding(vertical = 8.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            LegalLink("Terms") { onOpenLegal(LegalDoc.TERMS) }
            LegalLink("Privacy") { onOpenLegal(LegalDoc.PRIVACY) }
            LegalLink("Guidelines") { onOpenLegal(LegalDoc.GUIDELINES) }
        }
        InfoStrip(Icons.Outlined.Shield, "Your number is safe with us. It is never shown to other users.")
        if (BuildConfig.DEMO_BACKEND) {
            Text("Demo build: use any valid number and code ${BuildConfig.DEMO_OTP_HINT}.", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
        }
    }
}

@Composable
private fun LegalLink(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = VcColors.Primary,
        modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Read $text", onClick = onClick).padding(vertical = 6.dp),
    )
}

/** Code entry. It checks the code as soon as the sixth digit is typed, so there is nothing to tap. */
@Composable
fun OtpScreen(vm: OnboardingViewModel, state: OnboardingState, onBack: () -> Unit, onVerified: (Boolean, Boolean) -> Unit) {
    LaunchedEffect(state.otp) {
        if (state.otp.length == 6 && !state.loading && state.otpError == null) vm.verifyOtp(onVerified)
    }
    OnboardingScaffold(
        title = "Enter the code",
        subtitle = "We sent a 6-digit code to ${state.otpDestination}",
        step = null,
        onBack = onBack,
        error = state.error,
        onErrorShown = vm::clearError,
        hero = Icons.Filled.MarkEmailRead,
        bottom = {
            PrimaryButton("Verify", { vm.verifyOtp(onVerified) }, loading = state.loading, enabled = state.otp.length == 6)
            TextLinkButton("Change mobile number", onBack)
        },
    ) {
        OtpField(state.otp, vm::setOtp, isError = state.otpError != null)
        state.otpError?.let { Text(it, color = VcColors.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally)) }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (state.resendIn > 0) {
                Text("Resend code in 00:${state.resendIn.toString().padStart(2, '0')}", style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary)
            } else {
                TextLinkButton("Resend code", { vm.sendOtp {} })
            }
        }
    }
}
