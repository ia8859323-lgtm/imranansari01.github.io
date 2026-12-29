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

    fun isValidMobile(mobile: String): Boolean {
        return mobile.length == 10 && mobile.all { it.isDigit() }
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

    fun buildQrPayload(profile: UserProfile): String {
        val handle = profile.username.ifBlank { profile.mobile.ifBlank { profile.uid } }
        return "digicoin://pay?uid=${profile.uid}&username=$handle&mobile=${profile.mobile}&name=${profile.name}"
    }

    fun parseQrRecipient(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("digicoin://", ignoreCase = true)) {
            val queryPart = trimmed.substringAfter("?", "")
            val params = queryPart.split("&").mapNotNull { entry ->
                val idx = entry.indexOf('=')
                if (idx > 0) entry.substring(0, idx).lowercase(Locale.US) to entry.substring(idx + 1) else null
            }.toMap()
            return params["uid"]?.takeIf { it.isNotBlank() }
                ?: params["username"]?.takeIf { it.isNotBlank() }
                ?: params["mobile"]?.takeIf { it.isNotBlank() }
                ?: trimmed
        }
        return trimmed
    }
}
