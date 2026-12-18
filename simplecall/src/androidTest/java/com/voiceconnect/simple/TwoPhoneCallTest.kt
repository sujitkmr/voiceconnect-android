package com.voiceconnect.simple

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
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
 * One side of a real two-device run. CI starts this on two separate emulators at the same time,
 * with -e side a and -e side b and the same -e room. The two sides only talk through the app itself,
 * and each step waits for what the other phone did:
 *  1. Both see each other online and available. B switches "Available for calls" off; A sees "Not taking calls".
 *  2. A calls B, B declines.
 *  3. B calls A, A answers, both connected, B hangs up.
 *  4. A calls B, nobody answers: A sees "No answer", B sees "Missed call".
 *  5. Both press Call at the same moment and still end up in one call.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TwoPhoneCallTest {
    private val args = InstrumentationRegistry.getArguments()
    private val side = args.getString("side") ?: "a"
    private val isA = side == "a"
    init {
        SimpleCallConfig.room = args.getString("room") ?: "vc-ci-room"
        SimpleCallConfig.ringTimeoutMs = 15_000
    }

    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(GrantPermissionRule.grant(Manifest.permission.RECORD_AUDIO)).around(compose)

    private val shots = File(args.getString("additionalTestOutputDir") ?: InstrumentationRegistry.getInstrumentation().targetContext.filesDir.path, "shots").apply { mkdirs() }
    private var n = 0
    private fun shot(name: String) {
        compose.waitForIdle()
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(shots, "%s-%02d-%s.png".format(side, ++n, name)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun exists(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(what: String, timeoutMs: Long = 90_000, cond: () -> Boolean) {
        try { compose.waitUntil(timeoutMs) { cond() } } catch (e: Throwable) {
            runCatching { shot("FAILED-$what") }
            val err = compose.onAllNodes(hasTestTag("error"), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            throw AssertionError("[$side] timed out waiting for: $what. Error on screen: ${err?.config}", e)
        }
    }

    private fun peerIs(state: String) = exists(hasTestTag("peer_status") and hasContentDescription(state))
    private fun idle() = !exists(hasTestTag("callStatus")) && !exists(hasTestTag("ended")) && !exists(hasTestTag("accept"))
    private fun connected() = exists(hasTestTag("callStatus") and hasText("Connected", substring = true))
    private fun ended(text: String) = exists(hasTestTag("ended") and hasText(text, substring = true))
    private fun click(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).performClick()

    private fun readyToCall() = waitFor("other phone available and no call on screen", 120_000) { idle() && peerIs("AVAILABLE") }

    @Test
    fun twoPhones() {
        val me = if (isA) "Asha" else "Bala"
        val other = if (isA) "Bala" else "Asha"

        // App opens straight onto the calling screen and connects by itself.
        waitFor("online", 60_000) { exists(hasText("You're online", substring = true)) || exists(hasTestTag("error")) }
        if (exists(hasTestTag("error"))) waitFor("online without an error", 1) { false }
        shot("opened")

        // Optional rename (also proves the name reaches the other phone).
        click("my_name")
        compose.onNodeWithTag("name_field").performTextClearance()
        compose.onNodeWithTag("name_field").performTextInput(me)
        click("name_save")

        // 1. Both sides see each other.
        waitFor("seeing $other available", 10 * 60_000L) { exists(hasTestTag("peer_name") and hasText(other)) && peerIs("AVAILABLE") }
        shot("sees-other-available")

        // Availability switch, with a handshake so neither side moves on too early.
        if (isA) {
            waitFor("B shows not taking calls") { peerIs("AWAY") }
            shot("sees-B-not-taking-calls")
            click("available") // tell B we saw it
            waitFor("B available again") { peerIs("AVAILABLE") }
            click("available")
        } else {
            click("available")
            shot("switched-off")
            waitFor("A acknowledges") { peerIs("AWAY") }
            click("available")
            // A may already be calling by the time we look (then it shows "In a call", not "Available").
            waitFor("A available again (or already calling)") { peerIs("AVAILABLE") || exists(hasTestTag("accept")) }
        }

        // 2. A calls B, B declines.
        if (isA) {
            readyToCall()
            click("call")
            waitFor("ringing screen") { exists(hasTestTag("callStatus")) }
            shot("calling-B")
            waitFor("B declined") { ended("declined") }
            shot("B-declined")
        } else {
            waitFor("incoming call from A", 120_000) { exists(hasTestTag("accept")) }
            shot("incoming-from-A")
            click("decline")
            waitFor("declined note") { ended("declined") }
        }

        // 3. B calls A, A answers, B hangs up.
        if (isA) {
            waitFor("incoming call from B", 120_000) { exists(hasTestTag("accept")) }
            shot("incoming-from-B")
            click("accept")
            waitFor("connected") { connected() }
            shot("connected-with-B")
            waitFor("B hung up", 120_000) { ended("hung up") }
            shot("B-hung-up")
        } else {
            readyToCall()
            click("call")
            waitFor("connected") { connected() }
            shot("connected-with-A")
            Thread.sleep(10_000)
            shot("connected-10s")
            click("hang_up")
            waitFor("call ended note") { ended("Call ended") }
        }

        // 4. A calls B, nobody answers.
        if (isA) {
            readyToCall()
            click("call")
            waitFor("no answer", 60_000) { ended("No answer") }
            shot("no-answer")
        } else {
            waitFor("incoming call from A", 120_000) { exists(hasTestTag("accept")) }
            waitFor("missed call", 60_000) { ended("Missed call") }
            shot("missed-call")
        }

        // 5. Both call at the same time. (If the other phone was quicker, its call is already ringing here.)
        waitFor("both ready again", 120_000) { (idle() && peerIs("AVAILABLE")) || exists(hasTestTag("accept")) }
        if (!exists(hasTestTag("accept"))) click("call")
        waitFor("connected or incoming", 60_000) { connected() || exists(hasTestTag("accept")) }
        if (exists(hasTestTag("accept"))) click("accept")
        waitFor("connected after calling together") { connected() }
        shot("both-called-connected")
        if (isA) {
            Thread.sleep(5_000)
            click("hang_up")
            waitFor("call ended note") { ended("Call ended") }
        } else {
            waitFor("A hung up", 120_000) { ended("hung up") }
        }
        waitFor("back on main screen", 20_000) { idle() }
        shot("done")
    }
}
