package com.voiceconnect.simple

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.firebase.auth.PhoneAuthProvider
import com.voiceconnect.core.profile.Avatars
import com.voiceconnect.core.profile.Gender
import com.voiceconnect.core.profile.Onboarding
import com.voiceconnect.core.profile.Profile
import com.voiceconnect.core.profile.Step
import kotlinx.coroutines.delay

private val Purple = Color(0xFF4A1D96)
private val Lavender = Color(0xFFEDE7F8)
private val Pink = Color(0xFFFCE7F3)
private val Ink = Color(0xFF1F1A2E)
private val Muted = Color(0xFF6B6478)
private val Green = Color(0xFF16A34A)
private val Red = Color(0xFFDC2626)

/** Shows the onboarding screen the profile needs next. Each screen saves as soon as it's done. */
@Composable
fun OnboardingFlow(p: Profile, otp: Boolean, vm: CallViewModel) {
    val step = Onboarding.next(p, otp)
    val (pos, total) = Onboarding.position(p, otp)
    val canGoBack = pos > 1 && Onboarding.back(p, otp) != p
    BackHandler(enabled = canGoBack) { vm.onboardingBack() }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF6F0FF), Color(0xFFFFF5FA)))).safeDrawingPadding().imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 22.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                if (canGoBack) TextButton(onClick = vm::onboardingBack, modifier = Modifier.testTag("back")) { Text("‹ Back", color = Purple, fontSize = 16.sp) }
                Spacer(Modifier.weight(1f))
                if (total > 1) Text("Step $pos of $total", color = Muted, fontSize = 13.sp)
            }
            if (total > 1) {
                LinearProgressIndicator(
                    progress = { pos / total.toFloat() }, color = Purple, trackColor = Lavender,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                )
            }
            Spacer(Modifier.height(18.dp))
            AnimatedContent(step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "step") { s ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    when (s) {
                        Step.PHONE -> PhoneStep(onDone = { vm.updateProfile(p.copy(phone = it)) })
                        Step.CHOOSE_PROFILE -> ChooseProfile { g -> vm.updateProfile(Onboarding.choose(p, g)) }
                        Step.FACE_CHECK -> FaceCheckStep { vm.updateProfile(p.copy(faceChecked = true)) }
                        Step.AVATAR -> AvatarStep(p.gender, p.avatar) { vm.updateProfile(p.copy(avatar = it)) }
                        Step.ABOUT -> AboutStep(p) { name, langs -> vm.updateProfile(p.copy(name = name, languages = langs)) }
                        Step.PLEDGE -> PledgeStep { vm.updateProfile(p.copy(pledged = true)) }
                        Step.DONE -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun Title(text: String, sub: String? = null) {
    Text(text, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Ink)
    if (sub != null) {
        Spacer(Modifier.height(6.dp))
        Text(sub, fontSize = 15.sp, color = Muted)
    }
    Spacer(Modifier.height(22.dp))
}

@Composable
private fun MainButton(text: String, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Purple),
        modifier = Modifier.fillMaxWidth().height(54.dp).testTag(tag),
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
}

// ---------------------------------------------------------------- Phone OTP

@Composable
private fun PhoneStep(onDone: (String) -> Unit) {
    val activity = LocalContext.current as Activity
    var number by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var sentTo by rememberSaveable { mutableStateOf<String?>(null) }
    var verificationId by rememberSaveable { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableIntStateOf(0) }
    LaunchedEffect(wait > 0) { while (wait > 0) { delay(1000); wait-- } }

    val handle: (PhoneLogin.Event) -> Unit = { e ->
        busy = false
        when (e) {
            is PhoneLogin.Event.CodeSent -> { verificationId = e.verificationId; resendToken = e.resend; error = null; wait = 30 }
            is PhoneLogin.Event.SignedIn -> onDone(e.phone)
            is PhoneLogin.Event.Failed -> error = e.message
        }
    }
    fun send(resend: Boolean) {
        val phone = Onboarding.indianMobile(number) ?: run { error = "Enter a 10-digit mobile number"; return }
        busy = true; error = null; sentTo = phone
        PhoneLogin.sendCode(activity, phone, if (resend) resendToken else null, handle)
    }

    if (verificationId == null) {
        Title("Your mobile number", "We'll send a 6-digit code by SMS. Your number stays private: other users never see it.")
        OutlinedTextField(
            number, { number = it.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(16) },
            label = { Text("Mobile number") }, prefix = { Text("+91 ") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth().testTag("phone_input"),
        )
        Spacer(Modifier.height(18.dp))
        MainButton(if (busy) "Sending…" else "Send code", "phone_send", enabled = !busy) { send(false) }
    } else {
        Title("Enter the code", "Sent to ${sentTo.orEmpty()}")
        OutlinedTextField(
            code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("6-digit code") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth().testTag("code_input"),
        )
        Spacer(Modifier.height(18.dp))
        MainButton(if (busy) "Checking…" else "Verify", "code_verify", enabled = !busy && code.length == 6) {
            busy = true; error = null
            PhoneLogin.checkCode(activity, verificationId!!, code, sentTo.orEmpty(), handle)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { verificationId = null; code = ""; error = null }) { Text("Change number", color = Purple) }
            TextButton(onClick = { send(true) }, enabled = wait == 0 && !busy) { Text(if (wait > 0) "Resend in ${wait}s" else "Resend code", color = if (wait > 0) Muted else Purple) }
        }
    }
    error?.let {
        Spacer(Modifier.height(12.dp))
        Text(it, color = Red, fontSize = 14.sp, modifier = Modifier.testTag("otp_error"))
    }
}

// ---------------------------------------------------------------- Choose your profile

@Composable
private fun ChooseProfile(onPick: (Gender) -> Unit) {
    Title("Choose your profile", "Pick one to set up your VoiceConnect profile. You'll get a matching avatar: no photos, ever.")
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
        ProfileCard("Male", "m1", Color(0xFFE0ECFF), "Quick setup", "profile_male", Modifier.weight(1f)) { onPick(Gender.MALE) }
        ProfileCard("Female", "f1", Pink, "Includes a quick face check", "profile_female", Modifier.weight(1f)) { onPick(Gender.FEMALE) }
    }
}

@Composable
private fun ProfileCard(label: String, avatar: String, tint: Color, note: String, tag: String, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(Color.White).border(1.dp, Color(0xFFECE6F5), RoundedCornerShape(24.dp))
            .clickable(onClick = onClick).testTag(tag).padding(vertical = 22.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(120.dp).clip(CircleShape).background(tint), contentAlignment = Alignment.Center) {
            AvatarPicture(avatar, 112.dp, animated = true)
        }
        Spacer(Modifier.height(14.dp))
        Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(4.dp))
        Text(note, fontSize = 12.sp, color = Muted, textAlign = TextAlign.Center)
    }
}

// ---------------------------------------------------------------- Female: face check

@Composable
private fun FaceCheckStep(onPassed: () -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var started by rememberSaveable { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf(false) }
    var passed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok; denied = !ok; if (ok) started = true
    }
    LaunchedEffect(passed) { if (passed) { delay(900); onPassed() } }
    LaunchedEffect(started) { if (started && FaceCheckConfig.fake) { delay(800); passed = true } }

    Title("Quick face check", "This keeps VoiceConnect safe by confirming a real person is setting up this profile.")
    if (!started) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Bullet("📷", "We need your camera for a few seconds.")
            Bullet("📱", "The check happens on your phone only.")
            Bullet("🔒", "No photo is saved, uploaded or shown to anyone.")
            Bullet("🙂", "Others only ever see your avatar.")
        }
        Spacer(Modifier.height(22.dp))
        if (denied) {
            Text("Camera permission is needed for the face check. Tap below to allow it, or turn it on in Settings › Apps › VoiceConnect.", color = Red, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
        }
        MainButton("Allow camera and start", "face_start") {
            if (granted || FaceCheckConfig.fake) started = true else ask.launch(Manifest.permission.CAMERA)
        }
    } else {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val ring = when { passed -> Green; looking -> Color(0xFFF59E0B); else -> Purple }
            Box(Modifier.size(250.dp).clip(CircleShape).border(5.dp, ring, CircleShape).background(Lavender), contentAlignment = Alignment.Center) {
                if (!FaceCheckConfig.fake && !passed) {
                    FaceCamera(
                        Modifier.size(240.dp).clip(CircleShape),
                        onLooking = { looking = it }, onFace = { passed = true }, onError = { error = it },
                    )
                } else if (passed) {
                    Text("✓", fontSize = 90.sp, color = Green, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                when { passed -> "Face found. Thank you!"; looking -> "Hold still…"; else -> "Look at the screen with your face inside the circle" },
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = if (passed) Green else Ink, textAlign = TextAlign.Center,
                modifier = Modifier.testTag("face_status"),
            )
            Spacer(Modifier.height(8.dp))
            Text("Good light helps. Nothing is recorded.", fontSize = 13.sp, color = Muted)
            error?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = Red, fontSize = 14.sp)
                TextButton(onClick = { error = null; started = false }) { Text("Try again", color = Purple) }
            }
        }
    }
}

@Composable
private fun Bullet(icon: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(icon, fontSize = 20.sp)
        Spacer(Modifier.size(12.dp))
        Text(text, fontSize = 15.sp, color = Ink)
    }
}

// ---------------------------------------------------------------- Avatar

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AvatarGrid(gender: Gender?, selected: String?, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp), maxItemsInEachRow = 4) {
        Avatars.forGender(gender).forEach { id ->
            val on = id == selected
            Box(
                Modifier.size(72.dp).clip(CircleShape).border(if (on) 4.dp else 1.dp, if (on) Purple else Color(0xFFE5DEF2), CircleShape)
                    .clickable { onSelect(id) }.testTag("avatar_$id").padding(4.dp),
            ) { AvatarPicture(id, 64.dp) }
        }
    }
}

@Composable
private fun AvatarStep(gender: Gender?, current: String?, onDone: (String) -> Unit) {
    val choices = Avatars.forGender(gender)
    var pick by rememberSaveable { mutableStateOf(current ?: choices.first()) }
    Title("Pick your avatar", "Your avatar is your identity here. You can change it any time.")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(150.dp).clip(CircleShape).background(if (gender == Gender.FEMALE) Pink else Color(0xFFE0ECFF)), contentAlignment = Alignment.Center) {
            AvatarPicture(pick, 140.dp, animated = true)
        }
    }
    Spacer(Modifier.height(22.dp))
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { AvatarGrid(gender, pick) { pick = it } }
    Spacer(Modifier.height(24.dp))
    MainButton("Continue", "avatar_next") { onDone(pick) }
}

// ---------------------------------------------------------------- About you

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutStep(p: Profile, onDone: (String, List<String>) -> Unit) {
    var name by rememberSaveable { mutableStateOf(p.name.orEmpty()) }
    var langs by rememberSaveable { mutableStateOf(p.languages) }
    var tried by remember { mutableStateOf(false) }
    val valid = Onboarding.validName(name)
    Title("About you", "Choose a username and the languages you speak.")
    OutlinedTextField(
        name, { name = it.take(20) }, label = { Text("Username") }, singleLine = true,
        isError = tried && valid == null,
        supportingText = { Text(if (tried && valid == null) "2-20 letters or numbers" else "Shown to others instead of your real name") },
        modifier = Modifier.fillMaxWidth().testTag("name_input"),
    )
    Spacer(Modifier.height(16.dp))
    Text("Languages you speak (up to ${Onboarding.MAX_LANGUAGES})", fontWeight = FontWeight.SemiBold, color = Ink)
    Spacer(Modifier.height(10.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Onboarding.languages.forEach { l ->
            val on = l in langs
            Text(
                l, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) Color.White else Ink,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) Purple else Color.White)
                    .border(1.dp, if (on) Purple else Color(0xFFE5DEF2), RoundedCornerShape(50))
                    .clickable { langs = Onboarding.toggleLanguage(langs, l) }.testTag("lang_$l")
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
    if (tried && langs.isEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text("Pick at least one language", color = Red, fontSize = 13.sp)
    }
    Spacer(Modifier.height(24.dp))
    MainButton("Continue", "about_next") {
        tried = true
        if (valid != null && langs.isNotEmpty()) onDone(valid, langs)
    }
}

// ---------------------------------------------------------------- Safety pledge

@Composable
private fun PledgeStep(onAccept: () -> Unit) {
    var agreed by rememberSaveable { mutableStateOf(false) }
    Title("Community Safety & Respect", "VoiceConnect is for friendly, respectful conversations.")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Bullet("🤝", "Be kind and respectful to everyone.")
        Bullet("🚫", "No sexual talk, abuse, threats or hate.")
        Bullet("🔐", "Never ask for or share phone numbers, addresses, photos or money.")
        Bullet("🧒", "You must be 18 or older.")
        Bullet("⚠️", "Breaking these rules can get you removed.")
    }
    Spacer(Modifier.height(18.dp))
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { agreed = !agreed }.testTag("pledge_check").padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(agreed, { agreed = it })
        Text("I'm 18+ and I agree to follow these rules", fontSize = 15.sp, color = Ink)
    }
    Spacer(Modifier.height(16.dp))
    MainButton("Agree and continue", "pledge_continue", enabled = agreed, onClick = onAccept)
}
