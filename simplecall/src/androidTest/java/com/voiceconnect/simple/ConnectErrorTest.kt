package com.voiceconnect.simple

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/**
 * Against the real Agora service: when the project needs a token and the app has no certificate,
 * the error card explains it and offers an App Certificate box. A certificate typed there is used to sign
 * a token (Agora still refuses a made-up one, and the app must say so instead of crashing).
 * Skipped when the build already carries a working certificate (then the app simply connects).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class ConnectErrorTest {
    private val args = InstrumentationRegistry.getArguments()
    private val side = args.getString("side") ?: "a"
    init { SimpleCallConfig.room = (args.getString("room") ?: "vc-ci-room") + "-err" }

    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)).around(compose)

    private val shots = File(args.getString("additionalTestOutputDir") ?: InstrumentationRegistry.getInstrumentation().targetContext.filesDir.path, "shots").apply { mkdirs() }
    private var n = 0
    private fun shot(name: String) {
        compose.waitForIdle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(shots, "%s-err-%02d-%s.png".format(side, ++n, name)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun has(text: String) = compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun tokenErrorOffersCertificateBox() {
        compose.waitUntil(60_000) { has("You're online") || compose.onAllNodes(hasTestTag("error")).fetchSemanticsNodes().isNotEmpty() }
        assumeTrue("Build has a working certificate; nothing to test here", !has("You're online"))
        shot("token-error")
        // Plain-language message, no "Testing mode" advice, and the certificate box is there.
        compose.waitUntil(5_000) { has("needs a token") || has("didn't accept") }
        check(!has("Testing mode")) { "Error still mentions Testing mode" }
        compose.onNodeWithTag("cert").performTextInput("0123456789abcdef0123456789abcdef")
        compose.onNodeWithText("Connect").performClick()
        // The app signs a token with it; Agora refuses a made-up certificate and the app says so.
        compose.waitUntil(60_000) { has("didn't accept") || has("You're online") }
        shot("after-certificate")
        check(compose.onAllNodes(hasText("Offline") or hasText("You're online"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @org.junit.After
    fun forgetTestCertificate() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("simplecall", android.content.Context.MODE_PRIVATE).edit().remove("cert").remove("appId").commit()
    }
}
