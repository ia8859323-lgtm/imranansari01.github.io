package com.imran.jarvis

import com.imran.jarvis.ai.GeminiBrainClient
import com.imran.jarvis.core.GeminiModel
import com.imran.jarvis.core.GlobalNavAction
import com.imran.jarvis.core.JarvisAction
import com.imran.jarvis.core.JarvisCommandRouter
import com.imran.jarvis.core.JarvisSafetyGuard
import com.imran.jarvis.core.JarvisWakeFilter
import com.imran.jarvis.core.ScreenNode
import com.imran.jarvis.core.ScreenSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisCommandRouterTest {

    @Test
    fun parsesHindiAndEnglishCommands() {
        assertEquals(JarvisAction.SetTorch(true), JarvisCommandRouter.parse("टॉर्च चालू करो")!!.actions.first())
        assertEquals(JarvisAction.SetTorch(false), JarvisCommandRouter.parse("torch band karo")!!.actions.first())
        assertEquals(JarvisAction.OpenApp("YouTube"), JarvisCommandRouter.parse("YouTube खोलो")!!.actions.first())
        assertEquals(JarvisAction.OpenApp("BGMI"), JarvisCommandRouter.parse("open BGMI app")!!.actions.first())
        assertEquals(JarvisAction.VolumeAdjust("set", 70), JarvisCommandRouter.parse("volume 70%")!!.actions.first())
        assertEquals(JarvisAction.Scroll("down"), JarvisCommandRouter.parse("नीचे स्क्रॉल करो")!!.actions.first())
        assertEquals(JarvisAction.Scroll("down"), JarvisCommandRouter.parse("next reel")!!.actions.first())
        assertEquals(JarvisAction.Scroll("up"), JarvisCommandRouter.parse("swipe down")!!.actions.first())
        assertEquals(JarvisAction.DoubleTapAt(500f, 500f, true, "Double Tap"), JarvisCommandRouter.parse("double tap")!!.actions.first())
        assertEquals(JarvisAction.GlobalNav(GlobalNavAction.SCREENSHOT), JarvisCommandRouter.parse("take screenshot")!!.actions.first())
        assertEquals(JarvisAction.SetAlarm(7, 30), JarvisCommandRouter.parse("सुबह 7:30 अलार्म लगाओ")!!.actions.first())
        assertEquals(JarvisAction.SetTimer(300), JarvisCommandRouter.parse("set 5 minute timer")!!.actions.first())
        assertEquals(JarvisAction.TapText("Search"), JarvisCommandRouter.parse("tap Search")!!.actions.first())
        assertEquals(JarvisAction.TapElement(12, "#12"), JarvisCommandRouter.parse("tap #12")!!.actions.first())
    }

    @Test
    fun parsesSocialVideoShortcutsAndDelegatesCompoundCommands() {
        assertEquals(JarvisAction.TapText("Like"), JarvisCommandRouter.parse("लाइक करो")!!.actions.first())
        assertEquals(JarvisAction.TapText("Subscribe"), JarvisCommandRouter.parse("subscribe")!!.actions.first())
        assertEquals(JarvisAction.TapText("Comment"), JarvisCommandRouter.parse("कमेंट खोलो")!!.actions.first())
        assertEquals(JarvisAction.TapText("Pause"), JarvisCommandRouter.parse("video roko")!!.actions.first())
        assertEquals(JarvisAction.PressEnter, JarvisCommandRouter.parse("press enter")!!.actions.first())

        assertNull(JarvisCommandRouter.parse("like this video and comment nice video"))
        assertNull(JarvisCommandRouter.parse("इस वीडियो को लाइक करो और अच्छा सा कमेंट लिखो"))
    }

    @Test
    fun filtersWakeWordNoiseFollowUpAndInterrupts() {
        // Ignores random room chatter when wake-word required and outside follow-up window
        assertEquals(
            JarvisWakeFilter.Decision.Ignore,
            JarvisWakeFilter.evaluate("आज मौसम अच्छा है", wakeWordRequired = true, inFollowUpWindow = false, isAgentRunning = false)
        )
        assertEquals(
            JarvisWakeFilter.Decision.Ignore,
            JarvisWakeFilter.evaluate("हम्म", wakeWordRequired = false, inFollowUpWindow = true, isAgentRunning = false)
        )

        // Executes stripped command on Hindi/English wake word
        val hiWake = JarvisWakeFilter.evaluate("हे जार्विस YouTube खोलो", true, false, false)
        assertEquals(JarvisWakeFilter.Decision.Execute("YouTube खोलो", true), hiWake)

        val enWake = JarvisWakeFilter.evaluate("Jarvis scroll down", true, false, false)
        assertEquals(JarvisWakeFilter.Decision.Execute("scroll down", true), enWake)

        // Wake word alone activates follow-up window
        assertEquals(
            JarvisWakeFilter.Decision.WakeOnly,
            JarvisWakeFilter.evaluate("जार्विस", true, false, false)
        )

        // Natural follow-up inside 15s conversation window works without repeating "Jarvis"
        assertEquals(
            JarvisWakeFilter.Decision.Execute("लाइक करो", false),
            JarvisWakeFilter.evaluate("लाइक करो", true, inFollowUpWindow = true, isAgentRunning = false)
        )

        // Instant mid-task interrupt
        assertEquals(
            JarvisWakeFilter.Decision.Interrupt,
            JarvisWakeFilter.evaluate("रुको", true, false, isAgentRunning = true)
        )
        assertEquals(
            JarvisWakeFilter.Decision.Interrupt,
            JarvisWakeFilter.evaluate("Jarvis stop", true, false, isAgentRunning = true)
        )
    }

    @Test
    fun blocksSensitiveBankingAndPasswordAutomationAndScreenshots() {
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.google.android.apps.nbu.paisa.user", false, "Pay").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.phonepe.app", false, "Send").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.imran.digitalcoin", false, "Send").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.android.chrome", true, "secret").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.example.app", false, "Enter UPI PIN").first)
        assertTrue(JarvisSafetyGuard.canAutomateNode("com.google.android.youtube", false, "Search").first)

        assertFalse(JarvisSafetyGuard.canCaptureScreenshot("com.phonepe.app"))
        assertFalse(JarvisSafetyGuard.canCaptureScreenshot("com.imran.digitalcoin"))
        assertTrue(JarvisSafetyGuard.canCaptureScreenshot("com.google.android.youtube"))

        assertTrue(JarvisSafetyGuard.isPublicPostOrSubmitLabel("Post comment"))
        assertTrue(JarvisSafetyGuard.isPublicPostOrSubmitLabel("Send"))
        assertFalse(JarvisSafetyGuard.isPublicPostOrSubmitLabel("Like"))
        assertFalse(JarvisSafetyGuard.isPublicPostOrSubmitLabel("Comments"))
    }

    @Test
    fun detectsScreenChangeViaSnapshotSignature() {
        val s1 = ScreenSnapshot(
            "com.google.android.youtube", 1440, 3216, false,
            listOf(ScreenNode(0, "Video A", "", "", "TextView", 500, 400, false, false, false))
        )
        val s2 = ScreenSnapshot(
            "com.google.android.youtube", 1440, 3216, false,
            listOf(ScreenNode(0, "Video B", "", "", "TextView", 500, 900, false, false, false))
        )
        assertNotEquals(s1.signature(), s2.signature())
    }

    @Test
    fun buildsAndExtractsLatestInteractionsApiPayloadAndPlan() {
        assertEquals("gemini-helium", GeminiModel.HELIUM.modelId)
        assertEquals(GeminiModel.HELIUM, GeminiModel.fromModelId("unknown-model"))
        assertEquals(GeminiModel.NEON, GeminiModel.fromModelId("gemini-4-neon"))

        val req = GeminiBrainClient.buildInteractionsRequestBody(
            model = GeminiModel.HELIUM,
            promptText = "Like this video",
            screenshotJpegBase64 = "ZmFrZQ=="
        )
        assertEquals("gemini-helium", req.getString("model"))
        assertFalse(req.getBoolean("store"))
        assertEquals(2, req.getJSONArray("input").length())
        assertEquals("image", req.getJSONArray("input").getJSONObject(0).getString("type"))
        assertEquals("application/json", req.getJSONObject("response_format").getString("mime_type"))

        val sampleResp = """
            {
              "id": "int_123",
              "status": "completed",
              "steps": [
                {"type": "thought", "signature": "sig"},
                {
                  "type": "model_output",
                  "content": [
                    {
                      "type": "text",
                      "text": "{\"plan\":\"Tap post after approval\",\"reply\":\"कमेंट पोस्ट करने से पहले पुष्टि करें।\",\"done\":false,\"needs_confirmation\":true,\"confirm_prompt\":\"क्या कमेंट पोस्ट करूँ?\",\"actions\":[{\"type\":\"tap_element\",\"id\":7,\"label\":\"Post comment\"}]}"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val extracted = GeminiBrainClient.extractInteractionsOutputText(sampleResp)
        assertNotNull(extracted)
        val parsed = GeminiBrainClient.parseBrainJson(extracted!!, GeminiModel.HELIUM.modelId)
        assertEquals("Tap post after approval", parsed.plan)
        assertTrue(parsed.fromGemini)
        assertFalse(parsed.done)
        assertTrue(parsed.needsConfirmation)
        assertEquals("gemini-helium", parsed.modelUsed)
        assertEquals(JarvisAction.TapElement(7, "Post comment"), parsed.actions.first())
    }

    @Test
    fun parsesAllGestureActionsAndHttpDiagnostics() {
        val raw = """
            ```json
            {
              "plan": "Like reel and open menu",
              "reply": "डबल-टैप और स्वाइप कर रहा हूँ।",
              "done": false,
              "actions": [
                {"type": "double_tap", "x": 500, "y": 500, "normalized": true, "label": "Heart"},
                {"type": "long_press", "x": 300, "y": 400, "ms": 750, "normalized": true, "label": "Menu"},
                {"type": "swipe", "x1": 500, "y1": 800, "x2": 500, "y2": 200, "normalized": true, "label": "Next"}
              ]
            }
            ```
        """.trimIndent()
        val res = GeminiBrainClient.parseBrainJson(raw)
        assertEquals(3, res.actions.size)
        assertEquals(JarvisAction.DoubleTapAt(500f, 500f, true, "Heart"), res.actions[0])
        assertEquals(JarvisAction.LongPressAt(300f, 400f, true, 750L, "Menu"), res.actions[1])
        assertEquals(JarvisAction.SwipeCoords(500f, 800f, 500f, 200f, true, "Next"), res.actions[2])

        assertTrue(GeminiBrainClient.formatHttpError(401, GeminiModel.HELIUM, "").contains("API Key"))
        assertTrue(GeminiBrainClient.formatHttpError(429, GeminiModel.HELIUM, "").contains("429"))
    }
}
