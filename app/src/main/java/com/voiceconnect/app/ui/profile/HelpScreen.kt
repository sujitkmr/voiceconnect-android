package com.voiceconnect.app.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.BuildConfig
import com.voiceconnect.app.ui.components.GradientTopBar
import com.voiceconnect.app.ui.components.SettingRow
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.onboarding.LegalDoc
import com.voiceconnect.app.ui.theme.VcColors

private val FAQ = listOf(
    "How do calls cost?" to "Each person shows a rate in chips per minute. You pay per started minute once the call connects, and the first 10 seconds are free. Receiving calls is always free.",
    "Why didn't my call connect?" to "The other person may be offline, on another call, or only taking calls from verified users or favourites. You're never charged for a call that doesn't connect.",
    "How do I get the blue tick?" to "Open Profile, tap Get verified and take a selfie. Our team checks it, usually within a day.",
    "I bought chips but don't see them" to "Purchases are confirmed with Google Play first. If chips don't appear within a few minutes, reopen the Wallet tab, which retries automatically.",
    "Someone made me uncomfortable" to "Tap Report or Block on their profile or during the call. Blocked people can't find or call you, and our team reviews every report.",
    "How do I stop getting calls?" to "Profile > Privacy and calls > turn off Available for calls, or choose who can call you.",
    "How do I delete my account?" to "Profile > Delete account. You have 30 days to change your mind by logging in again.",
)

/** Help and support: common questions, then contact by email. */
@Composable
fun HelpScreen(onBack: () -> Unit, onLegal: (LegalDoc) -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Help and support", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FAQ.forEach { (q, a) -> FaqItem(q, a) }
            SettingRow(Icons.Outlined.MailOutline, "Email support", subtitle = BuildConfig.SUPPORT_EMAIL, onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${BuildConfig.SUPPORT_EMAIL}"))
                            .putExtra(Intent.EXTRA_SUBJECT, "VoiceConnect help (app ${BuildConfig.VERSION_NAME})"),
                    )
                }
            })
            SettingRow(Icons.Outlined.Payments, "Payments and Refunds", onClick = { onLegal(LegalDoc.REFUNDS) })
            SettingRow(Icons.Outlined.Gavel, "Community Guidelines", onClick = { onLegal(LegalDoc.GUIDELINES) })
        }
    }
}

@Composable
private fun FaqItem(question: String, answer: String) {
    var open by remember { mutableStateOf(false) }
    VcCard(Modifier.animateContentSize(), onClick = { open = !open }) {
        Text(question, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = VcColors.TextPrimary)
        if (open) Text(answer, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary, modifier = Modifier.padding(top = 6.dp))
    }
}
