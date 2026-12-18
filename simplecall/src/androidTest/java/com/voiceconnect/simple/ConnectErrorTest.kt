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
 * Against the real Agora service: if the app cannot connect, the error card says why in plain words and Try again works.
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
    fun connectionErrorIsExplained() {
        compose.waitUntil(60_000) { has("You're online") || compose.onAllNodes(hasTestTag("error")).fetchSemanticsNodes().isNotEmpty() }
        assumeTrue("Connected fine; nothing to test here", !has("You're online"))
        shot("connect-error")
        check(!has("Testing mode")) { "Error still mentions Testing mode" }
        compose.onNodeWithText("Try again").performClick()
        compose.waitUntil(60_000) { has("You're online") || has("Offline") }
        shot("after-retry")
    }
}
