package com.voiceconnect.app.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.BuildConfig
import com.voiceconnect.app.ui.components.GradientTopBar
import com.voiceconnect.app.ui.onboarding.LegalDoc
import com.voiceconnect.app.ui.theme.VcColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * P2 Legal pages, bundled in the app so they open offline and match the version the user accepted.
 * The same text is published at the public URLs listed in the store listing.
 */
@Composable
fun LegalScreen(doc: LegalDoc, onBack: () -> Unit) {
    val context = LocalContext.current
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(doc) {
        lines = withContext(Dispatchers.IO) {
            runCatching { context.assets.open(doc.asset).bufferedReader().readLines() }.getOrDefault(listOf("This page couldn't be opened."))
        }
    }
    val url = when (doc) {
        LegalDoc.PRIVACY -> BuildConfig.PRIVACY_POLICY_URL
        LegalDoc.TERMS -> BuildConfig.TERMS_URL
        else -> null
    }
    Column(Modifier.fillMaxSize().background(Color.White)) {
        GradientTopBar(doc.title, onBack) {
            if (url != null) {
                IconButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }) {
                    Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "Open on the web", tint = Color.White)
                }
            }
        }
        LazyColumn(contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(lines) { line -> MarkdownLine(line) }
        }
    }
}

/** Minimal Markdown: #, ## and ### headings, "- " bullets, **bold** markers removed, paragraphs. */
@Composable
private fun MarkdownLine(raw: String) {
    val line = raw.replace("**", "")
    when {
        line.startsWith("### ") -> Text(line.removePrefix("### "), style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary, modifier = Modifier.padding(top = 8.dp))
        line.startsWith("## ") -> Text(line.removePrefix("## "), style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary, modifier = Modifier.padding(top = 12.dp))
        line.startsWith("# ") -> Text(line.removePrefix("# "), style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary)
        line.startsWith("- ") -> Text("•  " + line.removePrefix("- "), style = MaterialTheme.typography.bodyMedium, color = VcColors.TextPrimary, modifier = Modifier.padding(start = 8.dp))
        line.isBlank() -> Unit
        else -> Text(line, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextPrimary)
    }
}
