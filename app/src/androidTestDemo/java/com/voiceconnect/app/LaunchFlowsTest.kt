package com.voiceconnect.app

import android.Manifest
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import java.io.File

/**
 * End-to-end run of the demo app on an emulator, as a person would use it:
 * caller signs up, browses, calls and rates; then a listener signs up, sees the selfie gate,
 * takes the demo incoming call and sees the earning. Screenshots of each step are saved for review.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class LaunchFlowsTest {
    private val permissions: GrantPermissionRule = if (Build.VERSION.SDK_INT >= 33) {
        GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
    } else GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)

    private val compose = createAndroidComposeRule<MainActivity>()

    // Takes a screenshot of whatever is on screen when a step fails, while the activity is still alive.
    private val onFail = object : TestWatcher() {
        override fun failed(e: Throwable?, description: Description?) {
            runCatching { shot("FAILED-${description?.methodName}") }
        }
    }

    @get:Rule val rules: RuleChain = RuleChain.outerRule(permissions).around(compose).around(onFail)

    // AGP pulls this folder to app/build/outputs/connected_android_test_additional_output before uninstalling.
    private val shots = File(
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            ?: InstrumentationRegistry.getInstrumentation().targetContext.filesDir.path,
        "shots"
    ).apply { mkdirs() }

    companion object { private var shotNo = 0 }

    private fun shot(name: String) {
        compose.waitForIdle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(shots, "%02d-%s.png".format(++shotNo, name)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitText(text: String, timeoutMs: Long = 15_000, substring: Boolean = false) =
        compose.waitUntilAtLeastOneExists(hasText(text, substring = substring), timeoutMs)

    private fun tapText(text: String): SemanticsNodeInteraction =
        compose.onAllNodesWithText(text).onFirst().apply { runCatching { performScrollTo() }; performClick() }

    private fun signUp(mobile: String, roleLabel: String, name: String) {
        waitText("Continue with mobile number")
        shot("welcome")
        tapText("Continue with mobile number")
        waitText("Send code")
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput(mobile)
        compose.onAllNodes(isToggleable()).onFirst().performClick()
        shot("mobile")
        tapText("Send code")
        waitText("Enter the code")
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("123456")
        waitText(roleLabel)
        tapText(roleLabel)
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput(name)
        tapText("Date of birth")
        compose.waitUntilAtLeastOneExists(hasSetTextAction() and hasAnyAncestor(isDialog()), 5_000)
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextInput("04021995")
        compose.onAllNodesWithText("OK").onLast().performClick()
        tapText("English")
        shot("about-you-$roleLabel".replace(' ', '-'))
        tapText("Start talking")
    }

    @Test
    fun callerAndListenerFlows() {
        // ---- Caller ----
        signUp("9876543210", "I want to talk", "Ravi Kumar")
        waitText("Priya")
        shot("caller-home")
        compose.onNodeWithContentDescription("Call Priya").performClick()
        waitText("Start call")
        shot("pre-call")
        tapText("Start call")
        compose.waitUntilAtLeastOneExists(hasContentDescription("End call"), 15_000)
        Thread.sleep(6_000) // rings ~3 s in the demo, then connects
        shot("in-call")
        compose.onNodeWithContentDescription("End call").performClick()
        waitText("Call with Priya ended")
        compose.onNodeWithContentDescription("5 stars").performClick()
        waitText("Thanks for rating")
        shot("call-summary-rated")
        tapText("Problem with this call?")
        waitText("What went wrong?")
        tapText("Call dropped")
        tapText("Send")
        tapText("Done")
        waitText("Priya")

        // Wallet shows packs and bonus.
        tapText("Wallet")
        waitText("Recharge", substring = true)
        shot("wallet")

        // Log out.
        tapText("Home")
        compose.onNodeWithContentDescription("Your profile").performClick()
        // Test-only voice room screen opens from Profile.
        waitText("Voice test")
        tapText("Voice test")
        waitText("Join room")
        shot("voice-test")
        compose.onNodeWithContentDescription("Back").performClick()
        waitText("Log out")
        tapText("Log out")
        compose.onAllNodesWithText("Log out").onLast().performClick()

        // ---- Listener ----
        signUp("9876500001", "I want to listen", "Meena Iyer")
        waitText("You're a listener")
        shot("listener-home-selfie-gate")
        compose.onNodeWithText("Add a selfie to go live").assertExists()
        tapText("Earnings")
        waitText("Ready to withdraw")
        shot("earnings-empty")
        tapText("Home")
        // The demo rings a new listener about 25 s after sign-up.
        waitText("Incoming voice call", timeoutMs = 60_000)
        shot("incoming-call")
        compose.onNodeWithText("First call with you", substring = true).assertExists()
        compose.onNodeWithContentDescription("Accept").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("End call"), 15_000)
        Thread.sleep(65_000) // just over a minute, so one minute is earned
        compose.onNodeWithContentDescription("End call").performClick()
        waitText("ended", substring = true)
        shot("listener-call-summary")
        tapText("Done")
        tapText("Earnings")
        waitText("Ready to withdraw")
        // History sits below the payout form in a lazy list, so scroll it into view first.
        compose.waitUntil(10_000) {
            runCatching {
                compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Call with Arjun", substring = true))
            }.isSuccess
        }
        waitText("Call with Arjun", substring = true, timeoutMs = 10_000)
        shot("earnings-after-call")
    }
}
