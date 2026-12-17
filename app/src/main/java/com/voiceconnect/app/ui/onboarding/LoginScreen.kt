package com.voiceconnect.app.ui.onboarding

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.identity.GetPhoneNumberHintIntentRequest
import com.google.android.gms.auth.api.identity.Identity
import com.voiceconnect.app.BuildConfig
import com.voiceconnect.app.ui.components.LogoMark
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.theme.VcColors
import kotlinx.coroutines.delay

private data class Slide(val icon: androidx.compose.ui.graphics.vector.ImageVector, val text: String)

private val SLIDES = listOf(
    Slide(Icons.Filled.RecordVoiceOver, "Your voice is your identity"),
    Slide(Icons.Filled.Forum, "Talk and make friends"),
    Slide(Icons.Filled.VerifiedUser, "Your number stays private"),
)

/**
 * One-screen login (v1.5.0): logo, a short slide, +91 mobile number, Get OTP. Tapping the number box offers
 * Google's phone-number picker, so most people never type. Tapping Get OTP accepts the terms (line below it).
 */
@Composable
fun LoginScreen(vm: OnboardingViewModel, state: OnboardingState, onOpenLegal: (LegalDoc) -> Unit, onSent: () -> Unit) {
    val context = LocalContext.current
    var hintAsked by remember { mutableStateOf(false) }
    // The Google picker would cover the screen during emulator tests, so it's skipped there.
    val underTest = remember { runCatching { Class.forName("androidx.test.platform.app.InstrumentationRegistry") }.isSuccess }
    val hintLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            runCatching { Identity.getSignInClient(context).getPhoneNumberFromIntent(result.data) }
                .getOrNull()?.let { vm.setMobile(it.filter(Char::isDigit).takeLast(10)) }
        }
    }
    val askHint = {
        if (!hintAsked && state.mobile.isEmpty() && !underTest) {
            hintAsked = true
            Identity.getSignInClient(context)
                .getPhoneNumberHintIntent(GetPhoneNumberHintIntentRequest.builder().build())
                .addOnSuccessListener { pi -> runCatching { hintLauncher.launch(IntentSenderRequest.Builder(pi).build()) } }
        }
    }
    LaunchedEffect(state.error) { if (state.error != null) { delay(4000); vm.clearError() } }
    val submit = {
        vm.setAgreed(true)
        vm.sendOtp(onSent)
    }

    Box(Modifier.fillMaxSize().background(Color.White)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .widthIn(max = 480.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(28.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LogoMark(size = 36.dp, tint = VcColors.Primary)
                Spacer(Modifier.width(8.dp))
                Text("VoiceConnect", style = MaterialTheme.typography.headlineSmall, color = VcColors.Primary)
            }
            Spacer(Modifier.height(36.dp))
            SlideShow()
            Spacer(Modifier.height(40.dp))
            PhoneBox(state.mobile, vm::setMobile, error = state.mobileError != null || state.error != null, onFocus = askHint, onDone = submit)
            (state.mobileError ?: state.error)?.let {
                Text(it, color = VcColors.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp))
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(
                "Get OTP",
                submit,
                loading = state.loading,
                enabled = state.mobile.length == 10,
                modifier = Modifier.widthIn(max = 260.dp).testTag("getOtp"),
            )
            Spacer(Modifier.height(14.dp))
            TermsLine(onOpenLegal)
            if (BuildConfig.DEMO_BACKEND) {
                Spacer(Modifier.height(10.dp))
                Text("Demo: any number, code ${BuildConfig.DEMO_OTP_HINT}", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SlideShow() {
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(3000); index = (index + 1) % SLIDES.size } }
    AnimatedContent(targetState = index, label = "slide") { i ->
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            HeroIcon(SLIDES[i].icon, size = 200.dp)
            Spacer(Modifier.height(16.dp))
            Text(SLIDES[i].text, style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary, textAlign = TextAlign.Center)
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SLIDES.indices.forEach { i ->
            Box(Modifier.size(if (i == index) 8.dp else 6.dp).clip(CircleShape).background(if (i == index) VcColors.Primary else VcColors.LavenderStrong))
        }
    }
}

@Composable
private fun PhoneBox(value: String, onChange: (String) -> Unit, error: Boolean, onFocus: () -> Unit, onDone: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFFFBF8FF))
            .border(1.5.dp, if (error) VcColors.Danger else VcColors.Primary.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🇮🇳 +91", fontSize = 18.sp, color = VcColors.TextPrimary, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(1.dp).height(24.dp).background(VcColors.LavenderStrong))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Your mobile number", fontSize = 18.sp, color = VcColors.TextSecondary)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, color = VcColors.TextPrimary, letterSpacing = 1.sp),
                cursorBrush = SolidColor(VcColors.Primary),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (value.length == 10) onDone() }),
                modifier = Modifier.fillMaxWidth().testTag("mobile").onFocusChanged { if (it.isFocused) onFocus() },
            )
        }
    }
}

@Composable
private fun TermsLine(onOpenLegal: (LegalDoc) -> Unit) {
    val link = TextLinkStyles(SpanStyle(color = VcColors.Primary, textDecoration = TextDecoration.Underline))
    val text = buildAnnotatedString {
        append("By tapping Get OTP you confirm you're 18+ and agree to our ")
        withLink(LinkAnnotation.Clickable("terms", link) { onOpenLegal(LegalDoc.TERMS) }) { append("Terms of Use") }
        append(", ")
        withLink(LinkAnnotation.Clickable("privacy", link) { onOpenLegal(LegalDoc.PRIVACY) }) { append("Privacy Policy") }
        append(" and ")
        withLink(LinkAnnotation.Clickable("guidelines", link) { onOpenLegal(LegalDoc.GUIDELINES) }) { append("Guidelines") }
        append(". Your number is never shown to anyone.")
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary, textAlign = TextAlign.Center)
}
