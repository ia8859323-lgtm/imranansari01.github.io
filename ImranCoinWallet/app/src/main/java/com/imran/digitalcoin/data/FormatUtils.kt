package com.imran.digitalcoin.data

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object FormatUtils {
    const val DEFAULT_RATE_INR = 10.0

    fun formatInr(amount: Double): String {
        val formatter = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        return "₹${formatter.format(amount)}"
    }

    fun formatCoins(amount: Double): String {
        return String.format(Locale.US, "%.2f", amount)
    }

    fun formatDateTime(timestampMs: Long): String {
        if (timestampMs <= 0L) return "—"
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale("en", "IN"))
        return sdf.format(Date(timestampMs))
    }

    fun formatShortTime(timestampMs: Long): String {
        if (timestampMs <= 0L) return "—"
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale("en", "IN"))
        return sdf.format(Date(timestampMs))
    }

    fun generateReferenceId(): String {
        val part = UUID.randomUUID().toString().replace("-", "").take(8).uppercase(Locale.US)
        return "DCW-$part"
    }

    fun computeAnalytics(transactions: List<WalletTransaction>): WalletAnalytics {
        var bought = 0.0
        var sold = 0.0
        var sent = 0.0
        var received = 0.0
        for (tx in transactions) {
            when (tx.type) {
                TxType.BUY -> bought += tx.amount
                TxType.SELL -> sold += tx.amount
                TxType.SENT -> sent += tx.amount
                TxType.RECEIVED -> received += tx.amount
            }
        }
        return WalletAnalytics(
            totalBought = bought,
            totalSold = sold,
            totalSent = sent,
            totalReceived = received,
            totalCount = transactions.size
        )
    }

    fun priceSeriesFor(range: TimeRange): List<PricePoint> {
        return when (range) {
            TimeRange.DAY -> listOf(
                PricePoint("00:00", 9.75),
                PricePoint("04:00", 9.82),
                PricePoint("08:00", 9.78),
                PricePoint("12:00", 9.91),
                PricePoint("16:00", 9.95),
                PricePoint("20:00", 10.04),
                PricePoint("Now", 10.00)
            )
            TimeRange.WEEK -> listOf(
                PricePoint("Mon", 9.45),
                PricePoint("Tue", 9.60),
                PricePoint("Wed", 9.52),
                PricePoint("Thu", 9.74),
                PricePoint("Fri", 9.88),
                PricePoint("Sat", 9.96),
                PricePoint("Sun", 10.00)
            )
            TimeRange.MONTH -> listOf(
                PricePoint("W1", 8.90),
                PricePoint("W2", 9.18),
                PricePoint("W3", 9.05),
                PricePoint("W4", 9.48),
                PricePoint("W5", 9.72),
                PricePoint("W6", 10.00)
            )
            TimeRange.YEAR -> listOf(
                PricePoint("Feb", 6.20),
                PricePoint("Apr", 6.85),
                PricePoint("Jun", 7.40),
                PricePoint("Aug", 8.30),
                PricePoint("Oct", 9.15),
                PricePoint("Dec", 10.00)
            )
        }
    }

    fun percentChange(points: List<PricePoint>): Double {
        if (points.size < 2 || points.first().price == 0.0) return 0.0
        val first = points.first().price
        val last = points.last().price
        return ((last - first) / first) * 100.0
    }

    fun filterTransactions(
        transactions: List<WalletTransaction>,
        filter: HistoryFilter,
        query: String
    ): List<WalletTransaction> {
        val q = query.trim().lowercase(Locale.US)
        return transactions.filter { tx ->
            val matchesFilter = when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.BUY -> tx.type == TxType.BUY
                HistoryFilter.SELL -> tx.type == TxType.SELL
                HistoryFilter.SENT -> tx.type == TxType.SENT
                HistoryFilter.RECEIVED -> tx.type == TxType.RECEIVED
            }
            val matchesQuery = q.isEmpty() ||
                tx.senderName.lowercase(Locale.US).contains(q) ||
                tx.receiverName.lowercase(Locale.US).contains(q) ||
                tx.senderId.lowercase(Locale.US).contains(q) ||
                tx.receiverId.lowercase(Locale.US).contains(q) ||
                tx.referenceId.lowercase(Locale.US).contains(q) ||
                tx.note.lowercase(Locale.US).contains(q)
            matchesFilter && matchesQuery
        }
    }

    fun normalizeMobile(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        // Reject strings with letters or unexpected symbols so arbitrary text isn't misread as a phone number
        if (!trimmed.matches(Regex("^[+()\\-\\s0-9]+$"))) return ""
        val digits = trimmed.filter { it.isDigit() }
        return when {
            digits.length == 10 -> digits
            digits.length == 11 && digits.startsWith("0") -> digits.substring(1)
            digits.length == 12 && digits.startsWith("91") -> digits.substring(2)
            else -> ""
        }
    }

    fun isValidMobile(mobile: String): Boolean {
        val normalized = normalizeMobile(mobile)
        return normalized.length == 10
    }

    fun isSafeRtdbKey(key: String): Boolean {
        if (key.isBlank() || key.length > 128) return false
        return key.none { it == '.' || it == '#' || it == '$' || it == '[' || it == ']' || it == '/' || it.isWhitespace() }
    }

    private fun safeUrlEncode(value: String): String {
        return java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }

    private fun safeUrlDecode(value: String): String {
        if (!value.contains('%')) return value
        return runCatching {
            // Preserve literal '+' from older unencoded payloads while decoding valid %XX UTF-8 escapes
            java.net.URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
        }.getOrElse { value }
    }

    fun cleanEmail(raw: String): String {
        return raw.trim().replace(Regex("\\s+"), "").lowercase(Locale.US)
    }

    fun isValidEmail(email: String): Boolean {
        val cleaned = cleanEmail(email)
        return cleaned.matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"))
    }

    fun isValidPin(pin: String): Boolean {
        return pin.length == 4 && pin.all { it.isDigit() }
    }

    fun isValidUpiId(upiId: String): Boolean {
        val trimmed = upiId.trim()
        return trimmed.matches(Regex("^[a-zA-Z0-9._-]{2,256}@[a-zA-Z]{2,64}$"))
    }

    fun isValidUtr(utr: String): Boolean {
        val trimmed = utr.trim()
        return trimmed.matches(Regex("^[A-Za-z0-9]{10,22}$"))
    }

    fun buildUpiPaymentUri(
        upiId: String,
        payeeName: String,
        amountInr: Double,
        note: String,
        trRef: String
    ): String {
        val pa = java.net.URLEncoder.encode(upiId.trim(), "UTF-8")
        val pn = java.net.URLEncoder.encode(payeeName.trim(), "UTF-8")
        val am = String.format(Locale.US, "%.2f", amountInr.coerceAtLeast(0.0))
        val tn = java.net.URLEncoder.encode(note.trim().take(50), "UTF-8")
        val tr = java.net.URLEncoder.encode(trRef.trim().take(35), "UTF-8")
        return "upi://pay?pa=$pa&pn=$pn&am=$am&cu=INR&tn=$tn&tr=$tr"
    }

    fun extractUpiTxnRef(response: String?): String? {
        if (response.isNullOrBlank()) return null
        val params = response.split("&").mapNotNull { entry ->
            val idx = entry.indexOf('=')
            if (idx > 0) entry.substring(0, idx).lowercase(Locale.US) to entry.substring(idx + 1).trim() else null
        }.toMap()
        val candidate = params["approvalrefno"]?.takeIf { it.isNotBlank() }
            ?: params["txnref"]?.takeIf { it.isNotBlank() }
            ?: params["txnid"]?.takeIf { it.isNotBlank() }
        return candidate?.takeIf { isValidUtr(it) }
    }

    fun sanitizeDirectoryKey(raw: String): String {
        return raw.trim()
            .lowercase(Locale.US)
            .replace(".", "_dot_")
            .replace("#", "_")
            .replace("$", "_")
            .replace("[", "_")
            .replace("]", "_")
            .replace("/", "_")
    }

    fun roundCoins(amount: Double): Double {
        return kotlin.math.round(amount * 100.0) / 100.0
    }

    fun buildQrPayload(profile: UserProfile): String {
        val uid = profile.uid.trim()
        val cleanMobile = normalizeMobile(profile.mobile).ifBlank { profile.mobile.trim() }
        val handle = profile.username.trim().lowercase(Locale.US)
            .ifBlank { cleanMobile.ifBlank { uid } }
        val name = profile.name.trim().take(60)
        return buildString {
            append("digicoin://pay?uid=")
            append(safeUrlEncode(uid))
            append("&username=")
            append(safeUrlEncode(handle))
            if (cleanMobile.isNotBlank()) {
                append("&mobile=")
                append(safeUrlEncode(cleanMobile))
            }
            if (name.isNotBlank()) {
                append("&name=")
                append(safeUrlEncode(name))
            }
        }
    }

    fun parseQrScan(raw: String): ParsedQrResult {
        val cleaned = raw
            .replace("\u200B", "")
            .replace("\uFEFF", "")
            .trim()
        if (cleaned.isEmpty()) return ParsedQrResult.WrongQrType(QrMismatchKind.INVALID)

        val lower = cleaned.lowercase(Locale.US)
        if (lower.startsWith("upi://")) {
            return ParsedQrResult.WrongQrType(QrMismatchKind.UPI_QR)
        }
        if (lower.startsWith("digicoin://")) {
            val queryPart = cleaned.substringAfter("?", "")
            if (queryPart.isBlank()) return ParsedQrResult.WrongQrType(QrMismatchKind.INVALID)
            val params = mutableMapOf<String, String>()
            for (entry in queryPart.split("&")) {
                val idx = entry.indexOf('=')
                if (idx > 0) {
                    val key = entry.substring(0, idx).trim().lowercase(Locale.US)
                    val value = safeUrlDecode(entry.substring(idx + 1).trim()).trim()
                    if (key.isNotEmpty() && value.isNotEmpty() && !value.equals("null", ignoreCase = true)) {
                        params[key] = value
                    }
                }
            }
            val uid = params["uid"].orEmpty().takeIf { isSafeRtdbKey(it) }.orEmpty()
            val username = params["username"].orEmpty().trim()
            val mobile = normalizeMobile(params["mobile"].orEmpty())
            val name = params["name"].orEmpty().trim()
            if (uid.isBlank() && username.isBlank() && mobile.isBlank()) {
                return ParsedQrResult.WrongQrType(QrMismatchKind.INVALID)
            }
            return ParsedQrResult.DigiCoin(
                uid = uid,
                username = username,
                mobile = mobile,
                name = name
            )
        }
        if (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("www.")) {
            return ParsedQrResult.WrongQrType(QrMismatchKind.WEB_URL)
        }
        if (cleaned.contains("://") ||
            lower.startsWith("wifi:") ||
            lower.startsWith("begin:vcard") ||
            lower.startsWith("mailto:") ||
            lower.startsWith("tel:") ||
            lower.startsWith("geo:")
        ) {
            return ParsedQrResult.WrongQrType(QrMismatchKind.INVALID)
        }

        val normalizedPhone = normalizeMobile(cleaned)
        if (normalizedPhone.isNotEmpty()) {
            return ParsedQrResult.Plain(normalizedPhone)
        }
        if (cleaned.length in 4..128 && cleaned.none { it.isWhitespace() }) {
            if (cleaned.contains("@")) {
                if (cleaned.matches(Regex("^[A-Za-z0-9._+-]+@[A-Za-z0-9.-]+$"))) {
                    return ParsedQrResult.Plain(cleaned)
                }
            } else if (cleaned.matches(Regex("^[A-Za-z0-9._-]+$"))) {
                return ParsedQrResult.Plain(cleaned)
            }
        }
        return ParsedQrResult.WrongQrType(QrMismatchKind.INVALID)
    }

    fun parseQrRecipient(raw: String): String {
        return when (val parsed = parseQrScan(raw)) {
            is ParsedQrResult.DigiCoin -> parsed.uid
                .ifBlank { parsed.username }
                .ifBlank { parsed.mobile }
            is ParsedQrResult.Plain -> parsed.query
            is ParsedQrResult.WrongQrType -> raw.trim()
        }
    }
}

enum class QrMismatchKind {
    UPI_QR, WEB_URL, INVALID
}

sealed class ParsedQrResult {
    data class DigiCoin(
        val uid: String = "",
        val username: String = "",
        val mobile: String = "",
        val name: String = ""
    ) : ParsedQrResult()

    data class Plain(val query: String) : ParsedQrResult()

    data class WrongQrType(val kind: QrMismatchKind) : ParsedQrResult()
}
