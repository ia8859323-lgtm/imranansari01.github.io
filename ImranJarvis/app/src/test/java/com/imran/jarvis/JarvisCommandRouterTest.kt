package com.imran.jarvis

import com.imran.jarvis.ai.GeminiBrainClient
import com.imran.jarvis.core.GlobalNavAction
import com.imran.jarvis.core.JarvisAction
import com.imran.jarvis.core.JarvisCommandRouter
import com.imran.jarvis.core.JarvisSafetyGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

        val shot = JarvisCommandRouter.parse("take screenshot")
        assertEquals(JarvisAction.GlobalNav(GlobalNavAction.SCREENSHOT), shot!!.actions.first())

        val alarm = JarvisCommandRouter.parse("सुबह 7:30 अलार्म लगाओ")
        assertEquals(JarvisAction.SetAlarm(7, 30), alarm!!.actions.first())

        val timer = JarvisCommandRouter.parse("set 5 minute timer")
        assertEquals(JarvisAction.SetTimer(300), timer!!.actions.first())

        val tap = JarvisCommandRouter.parse("tap Search")
        assertEquals(JarvisAction.TapText("Search"), tap!!.actions.first())
    }

    @Test
    fun blocksSensitiveBankingAndPasswordAutomation() {
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.google.android.apps.nbu.paisa.user", false, "Pay").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.phonepe.app", false, "Send").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.imran.digitalcoin", false, "Send").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.android.chrome", true, "secret").first)
        assertFalse(JarvisSafetyGuard.canAutomateNode("com.example.app", false, "Enter UPI PIN").first)
        assertTrue(JarvisSafetyGuard.canAutomateNode("com.google.android.youtube", false, "Search").first)
    }

    @Test
    fun parsesGeminiStructuredJsonActions() {
        val raw = """
            ```json
            {
              "reply": "YouTube खोल रहा हूँ और टॉर्च ऑन कर रहा हूँ।",
              "actions": [
                {"type": "open_app", "value": "YouTube"},
                {"type": "torch", "enabled": true},
                {"type": "scroll", "direction": "down"}
              ]
            }
            ```
        """.trimIndent()
        val res = GeminiBrainClient.parseBrainJson(raw)
        assertTrue(res.fromGemini)
        assertEquals(3, res.actions.size)
        assertEquals(JarvisAction.OpenApp("YouTube"), res.actions[0])
        assertEquals(JarvisAction.SetTorch(true), res.actions[1])
        assertEquals(JarvisAction.Scroll("down"), res.actions[2])
    }
}
