package com.imran.jarvis

import com.imran.jarvis.ai.GeminiBrainClient
import com.imran.jarvis.core.GeminiModel
import com.imran.jarvis.core.GlobalNavAction
import com.imran.jarvis.core.JarvisAction
import com.imran.jarvis.core.JarvisCommandRouter
import com.imran.jarvis.core.JarvisSafetyGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisCommandRouterTest {

    @Test
    fun parsesHindiAndEnglishCommands() {
        val torchOn = JarvisCommandRouter.parse("टॉर्च चालू करो")
        assertNotNull(torchOn)
        assertEquals(JarvisAction.SetTorch(true), torchOn!!.actions.first())

        val torchOff = JarvisCommandRouter.parse("torch band karo")
        assertEquals(JarvisAction.SetTorch(false), torchOff!!.actions.first())

        val openYt = JarvisCommandRouter.parse("YouTube खोलो")
        assertEquals(JarvisAction.OpenApp("YouTube"), openYt!!.actions.first())

        val openBgmi = JarvisCommandRouter.parse("open BGMI app")
        assertEquals(JarvisAction.OpenApp("BGMI"), openBgmi!!.actions.first())

        val volSet = JarvisCommandRouter.parse("volume 70%")
        assertEquals(JarvisAction.VolumeAdjust("set", 70), volSet!!.actions.first())

        val scroll = JarvisCommandRouter.parse("नीचे स्क्रॉल करो")
        assertEquals(JarvisAction.Scroll("down"), scroll!!.actions.first())

        val nextReel = JarvisCommandRouter.parse("next reel")
        assertEquals(JarvisAction.Scroll("down"), nextReel!!.actions.first())

        val shot = JarvisCommandRouter.parse("take screenshot")
        assertEquals(JarvisAction.GlobalNav(GlobalNavAction.SCREENSHOT), shot!!.actions.first())

        val alarm = JarvisCommandRouter.parse("सुबह 7:30 अलार्म लगाओ")
        assertEquals(JarvisAction.SetAlarm(7, 30), alarm!!.actions.first())

        val timer = JarvisCommandRouter.parse("set 5 minute timer")
        assertEquals(JarvisAction.SetTimer(300), timer!!.actions.first())

        val tap = JarvisCommandRouter.parse("tap Search")
        assertEquals(JarvisAction.TapText("Search"), tap!!.actions.first())

        val tapId = JarvisCommandRouter.parse("tap #12")
        assertEquals(JarvisAction.TapElement(12, "#12"), tapId!!.actions.first())
    }

    @Test
    fun parsesSocialVideoShortcutsAndDelegatesCompoundCommands() {
        assertEquals(JarvisAction.TapText("Like"), JarvisCommandRouter.parse("लाइक करो")!!.actions.first())
        assertEquals(JarvisAction.TapText("Subscribe"), JarvisCommandRouter.parse("subscribe")!!.actions.first())
        assertEquals(JarvisAction.TapText("Comment"), JarvisCommandRouter.parse("कमेंट खोलो")!!.actions.first())
        assertEquals(JarvisAction.TapText("Pause"), JarvisCommandRouter.parse("video roko")!!.actions.first())
        assertEquals(JarvisAction.PressEnter, JarvisCommandRouter.parse("press enter")!!.actions.first())

        // Compound human-like instructions MUST go to multi-step Gemini Helium agent
        assertNull(JarvisCommandRouter.parse("like this video and comment nice video"))
        assertNull(JarvisCommandRouter.parse("इस वीडियो को लाइक करो और अच्छा सा कमेंट लिखो"))
    }

    @Test
    fun blocksSensitiveBankingAndPasswordAutomationAndScreenshots() {
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.google.android.apps.nbu.paisa.user", false, "Pay").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.phonepe.app", false, "Send").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.imran.digitalcoin", false, "Send").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.android.chrome", true, "secret").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.example.app", false, "Enter UPI PIN").first)
        assertTrue(JarvisSafetyGuard.canAutomateNode("com.google.android.youtube", false, "Search").first)

        // Screenshot Vision strictly blocked on banking/UPI/wallet apps
        assertFalse(JarvisSafetyGuard.canCaptureScreenshot("com.phonepe.app"))
        assertFalse(JarvisSafetyGuard.canCaptureScreenshot("com.imran.digitalcoin"))
        assertTrue(JarvisSafetyGuard.canCaptureScreenshot("com.google.android.youtube"))

        // Public Post / Send confirmation detection
        assertTrue(JarvisSafetyGuard.isPublicPostOrSubmitLabel("Post comment"))
        assertTrue(JarvisSafetyGuard.isPublicPostOrSubmitLabel("Send"))
        assertFalse(JarvisSafetyGuard.isPublicPostOrSubmitLabel("Like"))
        assertFalse(JarvisSafetyGuard.isPublicPostOrSubmitLabel("Comments"))
    }

    @Test
    fun buildsAndExtractsLatestInteractionsApiPayload() {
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
                      "text": "{\"reply\":\"कमेंट पोस्ट करने से पहले पुष्टि करें।\",\"done\":false,\"needs_confirmation\":true,\"confirm_prompt\":\"क्या कमेंट पोस्ट करूँ?\",\"actions\":[{\"type\":\"tap_element\",\"id\":7,\"label\":\"Post comment\"}]}"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val extracted = GeminiBrainClient.extractInteractionsOutputText(sampleResp)
        assertNotNull(extracted)
        val parsed = GeminiBrainClient.parseBrainJson(extracted!!, GeminiModel.HELIUM.modelId)
        assertTrue(parsed.fromGemini)
        assertFalse(parsed.done)
        assertTrue(parsed.needsConfirmation)
        assertEquals("gemini-helium", parsed.modelUsed)
        assertEquals(JarvisAction.TapElement(7, "Post comment"), parsed.actions.first())
    }

    @Test
    fun parsesGeminiStructuredJsonActionsAndCoordinates() {
        val raw = """
            ```json
            {
              "reply": "YouTube खोल रहा हूँ और हार्ट आइकन दबा रहा हूँ।",
              "done": false,
              "actions": [
                {"type": "open_app", "value": "YouTube"},
                {"type": "tap_at", "x": 920, "y": 550, "normalized": true, "label": "Heart"},
                {"type": "press_enter"},
                {"type": "wait_ms", "ms": 800}
              ]
            }
            ```
        """.trimIndent()
        val res = GeminiBrainClient.parseBrainJson(raw)
        assertTrue(res.fromGemini)
        assertFalse(res.done)
        assertEquals(4, res.actions.size)
        assertEquals(JarvisAction.OpenApp("YouTube"), res.actions[0])
        assertEquals(JarvisAction.TapAt(920f, 550f, true, "Heart"), res.actions[1])
        assertEquals(JarvisAction.PressEnter, res.actions[2])
        assertEquals(JarvisAction.WaitMs(800L), res.actions[3])
    }
}
