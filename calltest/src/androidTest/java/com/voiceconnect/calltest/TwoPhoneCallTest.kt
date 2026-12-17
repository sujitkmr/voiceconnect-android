package com.voiceconnect.calltest

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/**
 * One side of a real two-device call. CI runs this on two separate emulators at the same time:
 * one with -e side listener, one with -e side speaker, both with the same -e lobby.
 * They find each other through Agora Signaling, call, accept, and both must report "Voice connected".
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TwoPhoneCallTest {
    private val args = InstrumentationRegistry.getArguments()
    private val side = args.getString("side") ?: "speaker"
    init { CallTestConfig.lobby = args.getString("lobby") ?: "vc-ci-lobby" }

    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)).around(compose)

    private val shots = File(args.getString("additionalTestOutputDir") ?: InstrumentationRegistry.getInstrumentation().targetContext.filesDir.path, "shots").apply { mkdirs() }
    private var n = 0
    private fun shot(name: String) {
        compose.waitForIdle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(shots, "%s-%02d-%s.png".format(side, ++n, name)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(timeoutMs: Long, what: String, cond: () -> Boolean) {
        try { compose.waitUntil(timeoutMs) { cond() } } catch (e: Throwable) {
            shot("FAILED-$what")
            val err = compose.onAllNodes(hasTestTag("error")).fetchSemanticsNodes().firstOrNull()
            throw AssertionError("Timed out waiting for $what. Error on screen: ${err?.config?.toString()}", e)
        }
    }

    private fun exists(m: androidx.compose.ui.test.SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    private fun goOnline(name: String, role: Role) {
        compose.onNodeWithTag("name").performTextClearance()
        compose.onNodeWithTag("name").performTextInput(name)
        compose.onNodeWithTag("role_${role.name}").performClick()
        shot("setup")
        compose.onNodeWithTag("goOnline").performClick()
        waitFor(60_000, "online") { exists(hasTestTag("status")) || exists(hasTestTag("error")) }
        if (!exists(hasTestTag("status"))) waitFor(1, "online-without-error") { false }
        shot("online")
    }

    @Test
    fun callBetweenTwoDevices() {
        if (side == "listener") {
            goOnline("Lena", Role.LISTENER)
            waitFor(8 * 60_000L, "incoming call") { exists(hasTestTag("incoming")) }
            shot("incoming")
            compose.onNodeWithTag("accept").performClick()
            waitFor(90_000, "voice connected") { exists(hasText("Voice connected", substring = true)) }
            shot("in-call")
            // Stay in the call until the speaker hangs up.
            waitFor(3 * 60_000L, "speaker hang-up") { exists(hasText("hung up", substring = true)) }
            shot("ended")
        } else {
            goOnline("Sam", Role.SPEAKER)
            waitFor(8 * 60_000L, "listener online") { exists(hasTestTag("call_Lena")) }
            shot("sees-listener")
            compose.onNodeWithTag("call_Lena").performClick()
            waitFor(90_000, "voice connected") { exists(hasText("Voice connected", substring = true)) }
            shot("in-call")
            Thread.sleep(15_000)
            shot("in-call-15s")
            compose.onNodeWithTag("hang_up").performClick()
            waitFor(20_000, "back online") { exists(hasText("Call ended", substring = true)) }
            shot("ended")
        }
    }
}
