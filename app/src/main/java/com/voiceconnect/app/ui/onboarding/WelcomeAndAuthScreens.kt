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
import com.voiceconnect.app.BuildConfig
import com.voiceconnect.app.data.demo.DemoBackend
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

/** O1 Welcome. */
@Composable
fun WelcomeScreen(onRegister: () -> Unit, onLogin: () -> Unit) {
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
                Promise(Icons.Filled.VerifiedUser, "Verified profiles, reviewed by our team")
                Promise(Icons.Filled.PhonelinkLock, "Your number is never shown to anyone")
                Promise(Icons.Filled.Flag, "Report or block anyone, any time")
            }
            Spacer(Modifier.height(28.dp))
            PrimaryButton("Register with Mobile", onRegister, icon = Icons.Filled.Call)
            Spacer(Modifier.height(12.dp))
            OutlineButton("Log in", onLogin)
            Spacer(Modifier.height(16.dp))
            Text(
                "For adults aged 18 and over only.",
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
 * O2 Age gate. Neutral: the picker allows any date and does not reveal the minimum age, so
 * people can't simply pick a qualifying year. An under-18 answer ends onboarding with nothing stored.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgeGateScreen(vm: OnboardingViewModel, state: OnboardingState, onBack: () -> Unit, onAdult: () -> Unit) {
    if (state.blockedUnderage) {
        OnboardingScaffold(
            title = "Sorry, you can't use VoiceConnect",
            subtitle = "VoiceConnect is only for adults. We haven't saved any of your details.",
            step = null,
            onBack = null,
            hero = Icons.Filled.Block,
        ) {}
        return
    }
    var showPicker by remember { mutableStateOf(false) }
    OnboardingScaffold(
        title = "When were you born?",
        subtitle = "We ask everyone before they sign up. Your date of birth is never shown on your profile.",
        step = 0,
        onBack = onBack,
        hero = Icons.Filled.Cake,
        bottom = { PrimaryButton("Continue", { vm.confirmAge(onAdult) }, enabled = state.dateOfBirth != null) },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
                .border(1.dp, if (state.ageError != null) VcColors.Danger else VcColors.LavenderStrong, RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClickLabel = "Choose date of birth") { showPicker = true }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = VcColors.PrimaryDark)
            Spacer(Modifier.width(12.dp))
            Text(
                state.dateOfBirth?.format(DOB_FORMAT) ?: "Date of birth",
                style = MaterialTheme.typography.bodyLarge,
                color = if (state.dateOfBirth == null) VcColors.TextSecondary else VcColors.TextPrimary,
            )
        }
        state.ageError?.let { Text(it, color = VcColors.Danger, style = MaterialTheme.typography.bodySmall) }
    }
    if (showPicker) {
        val thisYear = LocalDate.now().year
        val pickerState = rememberDatePickerState(
            initialDisplayMode = DisplayMode.Input,
            yearRange = (thisYear - 100)..thisYear,
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        vm.setDateOfBirth(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = pickerState) }
    }
}

/** O3 Mobile number. */
@Composable
fun MobileScreen(vm: OnboardingViewModel, state: OnboardingState, onBack: () -> Unit, onSent: () -> Unit) {
    OnboardingScaffold(
        title = "Verify your mobile number",
        subtitle = "We'll send a 6-digit code by SMS.",
        step = 1,
        onBack = onBack,
        error = state.error,
        onErrorShown = vm::clearError,
        hero = Icons.Filled.Sms,
        bottom = { PrimaryButton("Send OTP", { vm.sendOtp(onSent) }, loading = state.loading) },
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
        InfoStrip(Icons.Outlined.Shield, "Your number is safe with us. It is never shown to other users.")
        if (BuildConfig.DEMO_BACKEND) {
            Text("Demo build: use any valid number and code ${DemoBackend.DEMO_OTP}.", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
        }
    }
}

/** O4 OTP. */
@Composable
fun OtpScreen(vm: OnboardingViewModel, state: OnboardingState, onBack: () -> Unit, onVerified: (Boolean, Boolean) -> Unit) {
    OnboardingScaffold(
        title = "Enter OTP",
        subtitle = "We sent a 6-digit code to ${state.otpDestination}",
        step = 2,
        onBack = onBack,
        error = state.error,
        onErrorShown = vm::clearError,
        hero = Icons.Filled.MarkEmailRead,
        bottom = {
            PrimaryButton("Verify & Continue", { vm.verifyOtp(onVerified) }, loading = state.loading, enabled = state.otp.length == 6)
            TextLinkButton("Change mobile number", onBack)
        },
    ) {
        OtpField(state.otp, vm::setOtp, isError = state.otpError != null)
        state.otpError?.let { Text(it, color = VcColors.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.CenterHorizontally)) }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (state.resendIn > 0) {
                Text("Resend OTP in 00:${state.resendIn.toString().padStart(2, '0')}", style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary)
            } else {
                TextLinkButton("Resend OTP", { vm.sendOtp {} })
            }
        }
    }
}

/** O5 Email, optional. */
@Composable
fun EmailScreen(vm: OnboardingViewModel, state: OnboardingState, onBack: () -> Unit, onNext: () -> Unit) {
    OnboardingScaffold(
        title = "Add your email",
        subtitle = "Optional. We use it for receipts and to help you recover your account.",
        step = 3,
        onBack = onBack,
        error = state.error,
        onErrorShown = vm::clearError,
        hero = Icons.Filled.Email,
        bottom = {
            when {
                state.emailVerified -> PrimaryButton("Next", onNext)
                state.emailRequestId == null -> PrimaryButton("Send code", vm::sendEmailOtp, loading = state.loading)
                else -> PrimaryButton("Verify email", { vm.verifyEmail(onNext) }, loading = state.loading, enabled = state.emailOtp.length == 6)
            }
            if (!state.emailVerified) TextLinkButton("Skip for now", onNext)
        },
    ) {
        VcTextField(
            value = state.email,
            onValueChange = vm::setEmail,
            label = "Email",
            placeholder = "you@example.com",
            error = state.emailError,
            keyboardType = KeyboardType.Email,
            imeAction = ImeAction.Done,
            readOnly = state.emailRequestId != null,
        )
        if (state.emailRequestId != null && !state.emailVerified) {
            Text("Enter the code we sent to ${state.email}", style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary)
            OtpField(state.emailOtp, vm::setEmailOtp)
        }
        if (state.emailVerified) InfoStrip(Icons.Filled.VerifiedUser, "Email verified")
    }
}
