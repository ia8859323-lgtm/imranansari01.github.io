package com.imran.jarvis.core

import java.util.Locale

/**
 * Natural-language offline command router supporting Hindi, Hinglish, and English voice/text commands.
 * Pure Kotlin (no Android deps) for reliable JVM unit testing.
 *
 * Compound multi-step commands return null so the multi-step Gemini Helium agent
 * handles them with live screen understanding and auto-verification.
 */
object JarvisCommandRouter {

    private val COMPOUND_MARKERS = listOf(
        " and ", " then ", " after that ", " aur ", " phir ", " uske baad ",
        " और ", " फिर ", " उसके बाद ", " लिखकर ", " करके "
    )

    fun isCompoundCommand(raw: String): Boolean {
        val low = " ${raw.trim().lowercase(Locale.US)} "
        return COMPOUND_MARKERS.any { low.contains(it) }
    }

    fun parse(rawInput: String): BrainResult? {
        val raw = rawInput.trim()
        if (raw.isEmpty()) return null
        val low = raw.lowercase(Locale.US)

        if (isCompoundCommand(raw)) {
            return null
        }

        // 1. Torch / Flashlight
        if (containsAny(low, "torch", "flashlight", "टॉर्च", "फ्लैश", "लाइट")) {
            val turnOff = containsAny(low, "off", "band", "बंद", "बन्द", "stop", "disable")
            val turnOn = containsAny(low, "on", "chalu", "चालू", "जला", "ऑन", "start", "enable", "open", "खोल")
            if (turnOff && !turnOn) {
                return BrainResult("टॉर्च बंद कर रहा हूँ।", listOf(JarvisAction.SetTorch(false)))
            }
            if (turnOn || !turnOff) {
                return BrainResult("टॉर्च चालू कर रहा हूँ।", listOf(JarvisAction.SetTorch(true)))
            }
        }

        // 2. Global Navigation & Screen Automation
        if (containsAny(low, "screenshot", "स्क्रीनशॉट", "स्क्रीन शॉट")) {
            return BrainResult("स्क्रीनशॉट ले रहा हूँ।", listOf(JarvisAction.GlobalNav(GlobalNavAction.SCREENSHOT)))
        }
        if (containsAny(low, "lock screen", "screen lock", "फोन लॉक", "फ़ोन लॉक", "स्क्रीन लॉक")) {
            return BrainResult("स्क्रीन लॉक कर रहा हूँ।", listOf(JarvisAction.GlobalNav(GlobalNavAction.LOCK_SCREEN)))
        }
        if (containsAny(low, "notification", "नोटिफिकेशन", "नोटिफ़िकेशन")) {
            return BrainResult("नोटिफिकेशन पैनल खोल रहा हूँ।", listOf(JarvisAction.GlobalNav(GlobalNavAction.NOTIFICATIONS)))
        }
        if (containsAny(low, "quick setting", "क्विक सेटिंग", "control center")) {
            return BrainResult("क्विक सेटिंग्स खोल रहा हूँ।", listOf(JarvisAction.GlobalNav(GlobalNavAction.QUICK_SETTINGS)))
        }
        if (containsAny(low, "recent app", "recents", "रीसेंट")) {
            return BrainResult("रीसेंट ऐप्स खोल रहा हूँ।", listOf(JarvisAction.GlobalNav(GlobalNavAction.RECENTS)))
        }
        if (containsAny(low, "go home", "home jao", "होम जाओ", "होम स्क्रीन") || low == "home") {
            return BrainResult("होम स्क्रीन पर जा रहा हूँ।", listOf(JarvisAction.GlobalNav(GlobalNavAction.HOME)))
        }
        if (containsAny(low, "go back", "back karo", "वापस जाओ", "पीछे जाओ") || low == "back") {
            return BrainResult("पीछे जा रहा हूँ।", listOf(JarvisAction.GlobalNav(GlobalNavAction.BACK)))
        }
        if (containsAny(low, "scroll down", "niche scroll", "नीचे स्क्रॉल", "नीचे जाओ", "next video", "next reel", "next short", "अगला वीडियो", "अगली रील", "swipe up")) {
            return BrainResult("नीचे स्क्रॉल कर रहा हूँ।", listOf(JarvisAction.Scroll("down")))
        }
        if (containsAny(low, "scroll up", "upar scroll", "ऊपर स्क्रॉल", "ऊपर जाओ", "previous video", "prev video", "पिछला वीडियो", "swipe down")) {
            return BrainResult("ऊपर स्क्रॉल कर रहा हूँ।", listOf(JarvisAction.Scroll("up")))
        }
        if (containsAny(low, "scroll right", "swipe left", "दाएँ स्क्रॉल", "बायें स्वाइप", "बाएँ स्वाइप")) {
            return BrainResult("दाएँ तरफ़ स्क्रॉल कर रहा हूँ।", listOf(JarvisAction.Scroll("right")))
        }
        if (containsAny(low, "scroll left", "swipe right", "बाएँ स्क्रॉल", "दायें स्वाइप", "दाएँ स्वाइप")) {
            return BrainResult("बाएँ तरफ़ स्क्रॉल कर रहा हूँ।", listOf(JarvisAction.Scroll("left")))
        }
        if (containsAny(low, "read screen", "screen padho", "स्क्रीन पढ़ो", "स्क्रीन पर क्या है", "what is on screen")) {
            return BrainResult("स्क्रीन पढ़ रहा हूँ।", listOf(JarvisAction.ReadScreen))
        }
        if (containsAny(low, "double tap", "डबल टैप", "double click")) {
            return BrainResult("स्क्रीन के बीच डबल टैप कर रहा हूँ।", listOf(JarvisAction.DoubleTapAt(500f, 500f, true, "Double Tap")))
        }

        // 2b. Fast Social / Video Offline Shortcuts (YouTube, Instagram Reels, Shorts)
        if (Regex("^(?:like|like karo|is video ko like karo|like this|like button|लाइक|लाइक करो|वीडियो लाइक करो|इस वीडियो को लाइक करो|पेज लाइक करो)$", RegexOption.IGNORE_CASE).matches(raw)) {
            return BrainResult("Like बटन दबा रहा हूँ।", listOf(JarvisAction.TapText("Like")))
        }
        if (Regex("^(?:dislike|dislike karo|डिसलाइक|डिसलाइक करो)$", RegexOption.IGNORE_CASE).matches(raw)) {
            return BrainResult("Dislike बटन दबा रहा हूँ।", listOf(JarvisAction.TapText("Dislike")))
        }
        if (Regex("^(?:subscribe|subscribe karo|सब्सक्राइब|सब्सक्राइब करो|चैनल सब्सक्राइब करो)$", RegexOption.IGNORE_CASE).matches(raw)) {
            return BrainResult("Subscribe बटन दबा रहा हूँ।", listOf(JarvisAction.TapText("Subscribe")))
        }
        if (Regex("^(?:comment|comments|comment kholo|open comments|कमेंट|कमेंट खोलो|कमेंट्स खोलो|कमेंट बॉक्स खोलो)$", RegexOption.IGNORE_CASE).matches(raw)) {
            return BrainResult("Comments खोल रहा हूँ।", listOf(JarvisAction.TapText("Comment")))
        }
        if (Regex("^(?:share|share karo|शेयर|शेयर करो)$", RegexOption.IGNORE_CASE).matches(raw)) {
            return BrainResult("Share बटन दबा रहा हूँ।", listOf(JarvisAction.TapText("Share")))
        }
        if (Regex("^(?:pause|pause video|video roko|पॉज|रोको|वीडियो रोको)$", RegexOption.IGNORE_CASE).matches(raw)) {
            return BrainResult("वीडियो पॉज़ कर रहा हूँ।", listOf(JarvisAction.TapText("Pause")))
        }
        if (Regex("^(?:resume|play video|वीडियो चलाओ|रिज्यूम)$", RegexOption.IGNORE_CASE).matches(raw)) {
            return BrainResult("वीडियो प्ले कर रहा हूँ।", listOf(JarvisAction.TapText("Play")))
        }
        if (Regex("^(?:press enter|enter|enter dabao|एंटर|एंटर दबाओ|submit search)$", RegexOption.IGNORE_CASE).matches(raw)) {
            return BrainResult("Enter दबा रहा हूँ।", listOf(JarvisAction.PressEnter))
        }

        // Tap element by numeric id: "tap #3" or "tap id 3"
        val tapIdMatch = Regex("^(?:tap|click|टैप)\\s+(?:#|id\\s*)(\\d+)$", RegexOption.IGNORE_CASE).find(raw)
        if (tapIdMatch != null) {
            val id = tapIdMatch.groupValues[1].toIntOrNull()
            if (id != null) {
                return BrainResult("एलिमेंट [$id] पर टैप कर रहा हूँ।", listOf(JarvisAction.TapElement(id, "#$id")))
            }
        }

        // Tap <text> / Click <text>
        val tapMatch = Regex("^(?:tap|click|press|दबाओ|क्लिक|टैप)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)
        if (tapMatch != null) {
            val target = tapMatch.groupValues[1].trim()
            if (target.isNotEmpty()) {
                return BrainResult("स्क्रीन पर '$target' दबा रहा हूँ।", listOf(JarvisAction.TapText(target)))
            }
        }

        // Type <text>
        val typeMatch = Regex("^(?:type|write|लिखो|टाइप करो|टाइप)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)
        if (typeMatch != null) {
            val txt = typeMatch.groupValues[1].trim()
            if (txt.isNotEmpty()) {
                return BrainResult("टाइप कर रहा हूँ: $txt", listOf(JarvisAction.TypeText(txt)))
            }
        }

        // 3. Volume Control
        if (containsAny(low, "volume", "वॉल्यूम", "आवाज़", "आवाज", "sound", "mute", "म्यूट")) {
            val pct = extractPercent(low)
            return when {
                containsAny(low, "mute", "silent", "म्यूट", "साइलेंट", "बंद") ->
                    BrainResult("वॉल्यूम म्यूट कर रहा हूँ।", listOf(JarvisAction.VolumeAdjust("mute", 0)))
                containsAny(low, "max", "full", "पूरा", "फुल") ->
                    BrainResult("वॉल्यूम फुल कर रहा हूँ।", listOf(JarvisAction.VolumeAdjust("max", 100)))
                pct != null ->
                    BrainResult("वॉल्यूम $pct% सेट कर रहा हूँ।", listOf(JarvisAction.VolumeAdjust("set", pct)))
                containsAny(low, "down", "low", "kam", "कम", "घटा", "धीरे") ->
                    BrainResult("वॉल्यूम कम कर रहा हूँ।", listOf(JarvisAction.VolumeAdjust("down")))
                else ->
                    BrainResult("वॉल्यूम बढ़ा रहा हूँ।", listOf(JarvisAction.VolumeAdjust("up")))
            }
        }

        // 4. Brightness Control
        if (containsAny(low, "brightness", "ब्राइटनेस", "चमक")) {
            val pct = extractPercent(low)
            return when {
                pct != null ->
                    BrainResult("ब्राइटनेस $pct% सेट कर रहा हूँ।", listOf(JarvisAction.BrightnessAdjust("set", pct)))
                containsAny(low, "down", "low", "kam", "कम", "घटा") ->
                    BrainResult("ब्राइटनेस कम कर रहा हूँ।", listOf(JarvisAction.BrightnessAdjust("down")))
                else ->
                    BrainResult("ब्राइटनेस बढ़ा रहा हूँ।", listOf(JarvisAction.BrightnessAdjust("up")))
            }
        }

        // 5. Device Status & Time/Date
        if (containsAny(low, "battery", "बैटरी", "temperature", "तापमान", "ram", "रैम", "device status", "फोन स्टेटस")) {
            return BrainResult("फ़ोन की लाइव जानकारी निकाल रहा हूँ।", listOf(JarvisAction.DeviceStatus))
        }
        if (containsAny(low, "what time", "time kya", "समय क्या", "कितने बजे", "आज की तारीख", "date today", "तारीख क्या")) {
            return BrainResult("समय और तारीख देख रहा हूँ।", listOf(JarvisAction.TimeAndDate))
        }

        // 6. Alarms & Timers
        if (containsAny(low, "alarm", "अलार्म")) {
            val time = parseAlarmTime(low)
            if (time != null) {
                val (h, m) = time
                val formatted = String.format(Locale.US, "%02d:%02d", h, m)
                return BrainResult("$formatted का अलार्म सेट कर रहा हूँ।", listOf(JarvisAction.SetAlarm(h, m)))
            }
        }
        if (containsAny(low, "timer", "टाइमर")) {
            val secs = parseTimerSeconds(low)
            if (secs != null && secs > 0) {
                val label = if (secs >= 60) "${secs / 60} मिनट" else "$secs सेकंड"
                return BrainResult("$label का टाइमर शुरू कर रहा हूँ।", listOf(JarvisAction.SetTimer(secs)))
            }
        }

        // 7. System Settings
        if (containsAny(low, "wifi", "wi-fi", "वाईफाई", "वाई-फाई")) {
            return BrainResult("Wi-Fi सेटिंग्स खोल रहा हूँ।", listOf(JarvisAction.OpenSetting(SettingTarget.WIFI)))
        }
        if (containsAny(low, "bluetooth", "ब्लूटूथ")) {
            return BrainResult("Bluetooth सेटिंग्स खोल रहा हूँ।", listOf(JarvisAction.OpenSetting(SettingTarget.BLUETOOTH)))
        }
        if (containsAny(low, "hotspot", "हॉटस्पॉट")) {
            return BrainResult("Hotspot सेटिंग्स खोल रहा हूँ।", listOf(JarvisAction.OpenSetting(SettingTarget.HOTSPOT)))
        }
        if (containsAny(low, "display setting", "refresh rate", "120hz", "डिस्प्ले सेटिंग")) {
            return BrainResult("डिस्प्ले सेटिंग्स खोल रहा हूँ।", listOf(JarvisAction.OpenSetting(SettingTarget.DISPLAY)))
        }
        if (containsAny(low, "accessibility", "एक्सेसिबिलिटी")) {
            return BrainResult("एक्सेसिबिलिटी सेटिंग्स खोल रहा हूँ।", listOf(JarvisAction.OpenSetting(SettingTarget.ACCESSIBILITY)))
        }

        // 8. Calls & Messaging Drafts
        val digits = Regex("(\\+?\\d[\\d\\s-]{7,14}\\d)").find(raw)?.groupValues?.get(1)
            ?.replace(Regex("[\\s-]"), "")
        if (digits != null && containsAny(low, "call", "कॉल", "फोन लगा", "फ़ोन लगा", "dial")) {
            return BrainResult("$digits पर डायलर खोल रहा हूँ।", listOf(JarvisAction.DialNumber(digits)))
        }
        if (digits != null && containsAny(low, "whatsapp", "व्हाट्सएप")) {
            val msg = raw.replace(digits, "").replace(Regex("(?i)(whatsapp|व्हाट्सएप|message|msg|मैसेज|भेजो|send|to|ko)"), "").trim()
            return BrainResult("WhatsApp ड्राफ़्ट खोल रहा हूँ।", listOf(JarvisAction.WhatsAppDraft(digits, msg)))
        }
        if (digits != null && containsAny(low, "sms", "text", "एसएमएस")) {
            val msg = raw.replace(digits, "").replace(Regex("(?i)(sms|text|message|एसएमएस|मैसेज|भेजो|send)"), "").trim()
            return BrainResult("SMS ड्राफ़्ट खोल रहा हूँ।", listOf(JarvisAction.SmsDraft(digits, msg)))
        }

        // 9. YouTube / Google Search
        val ytMatch = Regex("(?:youtube|यूट्यूब)\\s+(?:par|पर|on|pe)?\\s*(.+?)\\s*(?:search|play|chalao|सर्च|चलाओ|दिखाओ|खोजो)?$", RegexOption.IGNORE_CASE).find(raw)
        if (ytMatch != null && containsAny(low, "search", "play", "chalao", "सर्च", "चलाओ", "दिखाओ", "खोजो")) {
            val q = ytMatch.groupValues[1].trim()
            if (q.isNotBlank()) {
                return BrainResult("YouTube पर '$q' खोज रहा हूँ।", listOf(JarvisAction.YouTubeSearch(q)))
            }
        }
        val searchMatch = Regex("^(?:google|search|find|खोजो|सर्च करो|सर्च)\\s+(?:for|par|पर)?\\s*(.+)$", RegexOption.IGNORE_CASE).find(raw)
        if (searchMatch != null) {
            val q = searchMatch.groupValues[1].trim()
            if (q.isNotBlank()) {
                return BrainResult("Google पर '$q' खोज रहा हूँ।", listOf(JarvisAction.WebSearch(q)))
            }
        }

        // 10. Open App (Hindi + Hinglish + English)
        val openEn = Regex("^(?:open|launch|start|run)\\s+(.+)$", RegexOption.IGNORE_CASE).find(raw)
        if (openEn != null) {
            val app = cleanAppName(openEn.groupValues[1])
            if (app.isNotBlank()) return BrainResult("$app खोल रहा हूँ।", listOf(JarvisAction.OpenApp(app)))
        }
        val openHi = Regex("^(.+?)\\s+(?:kholo|khol do|open karo|chalu karo|खोलो|खोल दो|ओपन करो|चालू करो|चलाओ)$", RegexOption.IGNORE_CASE).find(raw)
        if (openHi != null) {
            val app = cleanAppName(openHi.groupValues[1])
            if (app.isNotBlank()) return BrainResult("$app खोल रहा हूँ।", listOf(JarvisAction.OpenApp(app)))
        }

        // Simple greetings (offline)
        if (containsAny(low, "hello jarvis", "hi jarvis", "hey jarvis", "नमस्ते", "हेलो", "कौन हो", "who are you")) {
            return BrainResult(
                "नमस्ते इमरान! मैं Imran Jarvis v3.0 हूँ — लाइव हैंड्स-फ्री सुनने, 120Hz पॉइंटर ऐरो, सुधारित स्क्रॉल/टैप और Gemini Helium विज़न के साथ तैयार!",
                emptyList()
            )
        }

        return null
    }

    private fun cleanAppName(raw: String): String {
        return raw.trim()
            .replace(Regex("(?i)\\b(app|the|ko|ऐप|को|please|जरा)\\b"), "")
            .trim()
    }

    private fun extractPercent(low: String): Int? {
        val m = Regex("(\\d{1,3})\\s*%?").find(low) ?: return null
        val n = m.groupValues[1].toIntOrNull() ?: return null
        return n.coerceIn(0, 100)
    }

    private fun parseAlarmTime(low: String): Pair<Int, Int>? {
        val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|बजे|सुबह|शाम|रात)?", RegexOption.IGNORE_CASE).find(low)
            ?: return null
        var h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val suffix = m.groupValues[3].lowercase(Locale.US)
        if ((suffix == "pm" || containsAny(low, "शाम", "रात", "evening", "night")) && h in 1..11) {
            h += 12
        } else if ((suffix == "am" || containsAny(low, "सुबह", "morning")) && h == 12) {
            h = 0
        }
        return if (h in 0..23 && min in 0..59) h to min else null
    }

    private fun parseTimerSeconds(low: String): Int? {
        val m = Regex("(\\d{1,4})\\s*(sec|second|seconds|सेकंड|min|minute|minutes|मिनट|hour|hr|घंटे|घंटा)?", RegexOption.IGNORE_CASE).find(low)
            ?: return null
        val value = m.groupValues[1].toIntOrNull() ?: return null
        val unit = m.groupValues[2].lowercase(Locale.US)
        return when {
            unit.startsWith("h") || unit.contains("घंट") -> value * 3600
            unit.startsWith("s") || unit.contains("सेक") -> value
            else -> value * 60
        }
    }

    private fun containsAny(text: String, vararg needles: String): Boolean {
        return needles.any { text.contains(it) }
    }
}
