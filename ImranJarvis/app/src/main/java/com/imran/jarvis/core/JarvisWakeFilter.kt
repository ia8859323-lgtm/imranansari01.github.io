package com.imran.jarvis.core

import java.util.Locale

/**
 * Pure Kotlin Wake-Word & Relevance Filter for continuous hands-free listening.
 * Prevents random room/TV chatter from triggering phone actions unless the user:
 * 1) Says "Jarvis" / "जार्विस" (Hindi/Hinglish/English STT variations), OR
 * 2) Says an urgent interrupt command ("stop"/"रुको") while an agent task is running, OR
 * 3) Speaks inside the 15-second natural conversation follow-up window after Jarvis replies.
 */
object JarvisWakeFilter {

    sealed interface Decision {
        data class Execute(val command: String, val triggeredByWakeWord: Boolean) : Decision
        data object WakeOnly : Decision
        data object Interrupt : Decision
        data object Ignore : Decision
    }

    private val WAKE_PREFIXES = listOf(
        "अरे जार्विस", "हे जार्विस", "ओके जार्विस", "हेलो जार्विस", "हाय जार्विस", "इमरान जार्विस",
        "अरे जार्बिस", "हे जार्बिस", "ओके जार्बिस",
        "hey jarvis", "ok jarvis", "okay jarvis", "hi jarvis", "hello jarvis", "imran jarvis",
        "are jarvis", "sun jarvis", "सुन जार्विस", "सुनो जार्विस", "ओ जार्विस", "o jarvis",
        "hey jarvish", "ok jarvish", "hey jarves", "jarvis", "jarvish", "jarves",
        "जार्विस", "जार्बिस", "जरविस", "जारविस", "ज़ार्विस"
    ).sortedByDescending { it.length }

    private val INTERRUPT_WORDS = setOf(
        "stop", "cancel", "halt", "abort", "pause task", "stop it", "stop now",
        "ruko", "ruk jao", "band karo", "bas karo", "chhodo", "rehne do",
        "रुको", "रुक जाओ", "रुक", "बंद करो", "कैंसल", "रद्द करो", "बस", "बस करो", "छोड़ो", "स्टॉप"
    )

    private val NOISE_WORDS = setOf(
        "hmm", "hm", "uh", "um", "ah", "oh", "haan", "ha", "ok", "okay", "yes", "no",
        "हम्म", "हां", "हाँ", "जी", "अच्छा", "ओके", "ठीक"
    )

    fun evaluate(
        rawTranscript: String,
        wakeWordRequired: Boolean,
        inFollowUpWindow: Boolean,
        isAgentRunning: Boolean
    ): Decision {
        val raw = rawTranscript.trim()
        if (raw.length < 2) return Decision.Ignore
        val low = raw.lowercase(Locale.US)
            .replace(Regex("[,।.!?]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        // 1. Check wake word anywhere at start (or embedded after 1 greeting word)
        for (wake in WAKE_PREFIXES) {
            val wLow = wake.lowercase(Locale.US)
            if (low == wLow) {
                return if (isAgentRunning) Decision.Interrupt else Decision.WakeOnly
            }
            if (low.startsWith("$wLow ")) {
                val remainder = raw.substringAfter(wake, "").trim()
                    .ifBlank { low.removePrefix(wLow).trim() }
                    .trimStart(',', '।', '.', ':', '-', ' ')
                if (remainder.isBlank()) {
                    return if (isAgentRunning) Decision.Interrupt else Decision.WakeOnly
                }
                if (isInterruptPhrase(remainder)) return Decision.Interrupt
                return Decision.Execute(remainder, triggeredByWakeWord = true)
            }
        }

        // Also match if user says "jarvis" / "जार्विस" inside a short phrase ("abhi jarvis scroll karo")
        val embeddedRegex = Regex("(?:^|\\s)(?:jarvis|jarvish|jarves|जार्विस|जार्बिस|ज़रविस|ज़ार्विस)(?:\\s|$)", RegexOption.IGNORE_CASE)
        val embeddedMatch = embeddedRegex.find(raw)
        if (embeddedMatch != null) {
            val after = raw.substring(embeddedMatch.range.last + 1).trim()
                .trimStart(',', '।', '.', ':', '-', ' ')
            val before = raw.substring(0, embeddedMatch.range.first).trim()
            val cleaned = when {
                after.isNotBlank() -> after
                before.isNotBlank() -> before
                else -> ""
            }
            if (cleaned.isBlank()) {
                return if (isAgentRunning) Decision.Interrupt else Decision.WakeOnly
            }
            if (isInterruptPhrase(cleaned)) return Decision.Interrupt
            return Decision.Execute(cleaned, triggeredByWakeWord = true)
        }

        // 2. Urgent mid-task voice interrupt (Skydive-style instant redirect/stop)
        if (isAgentRunning && isInterruptPhrase(low)) {
            return Decision.Interrupt
        }

        // 3. Reject tiny background noise / filler
        if (low in NOISE_WORDS || low.length < 3) {
            return Decision.Ignore
        }

        // 4. Inside active follow-up conversation window OR wake-word turned OFF
        if (inFollowUpWindow || !wakeWordRequired) {
            if (isInterruptPhrase(low)) return Decision.Interrupt
            return Decision.Execute(raw, triggeredByWakeWord = false)
        }

        return Decision.Ignore
    }

    fun isInterruptPhrase(text: String): Boolean {
        val clean = text.trim().lowercase(Locale.US)
            .replace(Regex("[,।.!?]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return clean in INTERRUPT_WORDS
    }
}
