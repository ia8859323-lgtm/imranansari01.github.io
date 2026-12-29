package com.imran.jarvis.core

/**
 * Strict security guardrails preventing automated tap/type/screenshot inside sensitive payment,
 * banking, or password screens, plus optional confirmation for public posts/sends/deletes.
 */
object JarvisSafetyGuard {

    val PROTECTED_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "in.org.npci.upiapp",                     // BHIM UPI
        "in.amazon.mShop.android.shopping",       // Amazon Pay
        "com.csam.icici.bank.imobile",            // ICICI iMobile
        "com.snapwork.hdfc",                      // HDFC
        "com.sbi.lotusintouch",                   // YONO SBI
        "com.axis.mobile",                        // Axis Mobile
        "com.imran.digitalcoin",                  // ImranCoinWallet
        "com.imran.digitalcoin.admin",            // ImranCoinAdmin
        "com.android.settings.password"           // Lock screen settings
    )

    private val PROTECTED_KEYWORDS = listOf(
        "upi pin", "enter pin", "bank password", "cvv", "otp", "card number",
        "netbanking", "pay now", "confirm payment", "transfer money"
    )

    private val PUBLIC_SUBMIT_KEYWORDS = listOf(
        "post comment", "submit", "publish", "delete", "remove permanently",
        "unsubscribe", "send message", "comment button", "send", "post",
        "पोस्ट", "भेजें", "डिलीट"
    )

    fun isProtectedPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val low = packageName.lowercase()
        return PROTECTED_PACKAGES.contains(low) ||
            low.contains(".bank") ||
            low.contains("upi") ||
            low.contains("authenticator") ||
            low.contains("keyguard")
    }

    fun isSensitiveTargetText(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val low = text.lowercase()
        return PROTECTED_KEYWORDS.any { low.contains(it) }
    }

    fun isPublicPostOrSubmitLabel(label: String?): Boolean {
        if (label.isNullOrBlank()) return false
        val low = label.trim().lowercase()
        if (low == "like" || low == "comment" || low == "comments" || low == "share") return false
        return PUBLIC_SUBMIT_KEYWORDS.any { kw ->
            low == kw || low.startsWith("$kw ") || low.endsWith(" $kw") || low.contains("post ") || low.contains("send ")
        }
    }

    fun canCaptureScreenshot(packageName: String?): Boolean {
        return !isProtectedPackage(packageName)
    }

    fun canAutomateNode(packageName: String?, isPasswordField: Boolean, targetText: String?): Pair<Boolean, String?> {
        if (isProtectedPackage(packageName)) {
            return false to "सुरक्षा लॉक: बैंकिंग / UPI / वॉलेट ऐप में ऑटो-क्लिक, टाइप या स्क्रीन-विज़न बंद है।"
        }
        if (isPasswordField) {
            return false to "सुरक्षा लॉक: पासवर्ड फ़ील्ड में ऑटो-टाइप की अनुमति नहीं है।"
        }
        if (isSensitiveTargetText(targetText)) {
            return false to "सुरक्षा लॉक: पेमेंट/PIN/OTP एक्शन खुद कन्फ़र्म करें।"
        }
        return true to null
    }
}
