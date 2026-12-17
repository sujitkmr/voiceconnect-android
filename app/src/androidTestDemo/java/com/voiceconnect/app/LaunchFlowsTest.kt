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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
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
        waitText("Get OTP")
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput(mobile)
        shot("login")
        tapText("Get OTP")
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


    private fun codeField() = compose.onAllNodes(hasSetTextAction())[0]
    private fun tokenField() = compose.onAllNodes(hasSetTextAction())[1]

    /** Voice test room: positive and negative cases. Logs the Agora outcome for the report. */
    private fun voiceTestCases() {
        shot("voice-test")
        // Negative: join with no code.
        tapText("Join room")
        waitText("Enter the 6-digit room code")
        // Negative: letters and spaces are dropped, five digits is still wrong.
        codeField().performTextInput("12a 45")
        compose.onNodeWithText("1245").assertExists()
        tapText("Join room")
        waitText("Room codes have 6 digits")
        shot("voice-test-bad-code")
        // Positive: New room makes a 6-digit code.
        tapText("New room")
        waitText("Share code", substring = true)
        val code = Regex("\\d{6}").find(
            compose.onAllNodes(hasText("Share code", substring = true))[0].fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString { it.text },
        )!!.value
        shot("voice-test-new-room")
        // Negative: a made-up token. Projects with a certificate refuse it; testing-mode projects ignore it.
        tokenField().performTextInput("not-a-real-token")
        tapText("Join room")
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasText("In the room", substring = true)).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodes(hasText("Agora needs a token", substring = true)).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodes(hasText("Couldn't connect", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        shot("voice-test-bad-token")
        tapText("Leave")
        waitText("Left the room.")
        // Positive: join with the App ID alone.
        tokenField().performTextClearance()
        tapText("Join room")
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasText("In the room", substring = true)).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodes(hasText("Agora needs a token", substring = true)).fetchSemanticsNodes().isNotEmpty() ||
                compose.onAllNodes(hasText("Couldn't connect", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        val testingMode = compose.onAllNodes(hasText("In the room", substring = true)).fetchSemanticsNodes().isNotEmpty()
        android.util.Log.i("VoiceTestResult", "room=$code appIdOnly=${if (testingMode) "joined" else "token-required"}")
        File(shots.parentFile ?: shots, "voice-result.txt").writeText(if (testingMode) "joined-with-app-id-only" else "token-required")
        shot(if (testingMode) "voice-test-joined" else "voice-test-token-required")
        if (testingMode) {
            // Positive: mute, speaker and leave work while in a room.
            tapText("Mute"); waitText("Unmute")
            tapText("Earpiece"); waitText("Speaker")
            shot("voice-test-controls")
        }
        tapText("Leave")
        waitText("Left the room.")
    }

    @Test
    fun callerAndListenerFlows() {
        // ---- Caller ----
        signUp("9876543210", "I want to talk", "Ravi Kumar")
        waitText("Priya")
        shot("caller-home")
        compose.onNodeWithTag("call_p1").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("End call"), 15_000)
        Thread.sleep(6_000) // rings ~3 s in the demo (ringing tone plays), then connects
        shot("in-call")
        compose.onNodeWithContentDescription("End call").performClick()
        waitText("Call with Priya ended")
        compose.onNodeWithText("Amount charged", substring = true).assertExists() // short call: within the free first 10 s
        compose.onNodeWithContentDescription("5 stars").performClick()
        waitText("Thanks for rating")
        shot("call-summary-rated")
        tapText("Problem with this call?")
        waitText("What went wrong?")
        tapText("Call dropped")
        tapText("Send")
        tapText("Done")
        waitText("Priya")
        // ₹100 demo balance; this short call was inside the free first 10 seconds.
        waitText("₹100.00")

        // Wallet: tap the ₹ balance, add ₹300 (no extra), see it in Transactions.
        compose.onNodeWithTag("balancePill").performClick()
        waitText("My Balance")
        compose.onNodeWithText("Extra", substring = true).assertDoesNotExist()
        shot("wallet")
        compose.onNodeWithTag("addBalance").performClick()
        waitText("Demo recharge", substring = true)
        waitText("₹400.00")
        tapText("Transactions")
        waitText("Recharge of ₹300")
        compose.onNodeWithText("Welcome balance").assertExists()
        shot("transactions")
        compose.onNodeWithContentDescription("Back").performClick()
        waitText("My Balance")
        compose.onNodeWithContentDescription("Back").performClick()

        // Recents lists the call.
        waitText("Recents")
        tapText("Recents")
        waitText("Priya")
        shot("recents")
        tapText("Home")
        waitText("Featured listeners")

        // Safety has no emergency section.
        compose.onNodeWithContentDescription("Your profile").performClick()
        waitText("Safety")
        tapText("Safety")
        waitText("Blocked", substring = true)
        compose.onNodeWithText("112", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()

        // Log out.
        // Test-only voice room screen opens from Profile.
        waitText("Voice test")
        tapText("Voice test")
        waitText("Join room")
        voiceTestCases()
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
