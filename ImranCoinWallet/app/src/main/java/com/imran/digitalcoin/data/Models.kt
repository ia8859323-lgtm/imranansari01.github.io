package com.imran.digitalcoin.data

enum class AppLanguage(val code: String, val badge: String) {
    HINDI("hi", "HI"),
    ENGLISH("en", "EN")
}

enum class TxType(val raw: String) {
    BUY("buy"),
    SELL("sell"),
    SENT("sent"),
    RECEIVED("received");

    companion object {
        fun fromRaw(raw: String?, isSent: Boolean): TxType {
            return when (raw?.lowercase()) {
                "buy" -> BUY
                "sell" -> SELL
                "sent" -> SENT
                "received" -> RECEIVED
                else -> if (isSent) SENT else RECEIVED
            }
        }
    }
}

enum class HistoryFilter {
    ALL, BUY, SELL, SENT, RECEIVED
}

enum class TimeRange(val label: String) {
    DAY("1D"), WEEK("1W"), MONTH("1M"), YEAR("1Y")
}

enum class DashboardTab {
    TRADE, TRANSFER, QR, ANALYTICS, HISTORY
}

enum class TradeRequestType(val raw: String) {
    BUY("buy"),
    SELL("sell");

    companion object {
        fun fromRaw(raw: String?): TradeRequestType {
            return if (raw?.lowercase() == "sell") SELL else BUY
        }
    }
}

enum class TradeRequestStatus(val raw: String) {
    PENDING("pending"),
    APPROVED("approved"),
    REJECTED("rejected");

    companion object {
        fun fromRaw(raw: String?): TradeRequestStatus {
            return when (raw?.lowercase()) {
                "approved" -> APPROVED
                "rejected" -> REJECTED
                else -> PENDING
            }
        }
    }
}

data class TradeRequest(
    val id: String = "",
    val referenceId: String = "",
    val userId: String = "",
    val userName: String = "",
    val userEmail: String = "",
    val type: TradeRequestType = TradeRequestType.BUY,
    val coins: Double = 0.0,
    val rateInr: Double = FormatUtils.DEFAULT_RATE_INR,
    val inrAmount: Double = 0.0,
    val utrNumber: String = "",
    val userUpiId: String = "",
    val merchantUpiId: String = PaymentConfig.MERCHANT_UPI_ID,
    val status: TradeRequestStatus = TradeRequestStatus.PENDING,
    val adminNote: String = "",
    val createdAt: Long = 0L,
    val processedAt: Long = 0L
)

data class UserProfile(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val mobile: String = "",
    val username: String = "",
    val balance: Double = 0.0,
    val isBlocked: Boolean = false,
    val createdAt: Long = 0L
)

data class WalletTransaction(
    val id: String = "",
    val referenceId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val receiverId: String = "",
    val receiverName: String = "",
    val amount: Double = 0.0,
    val rateInr: Double = 10.0,
    val inrAmount: Double = 0.0,
    val type: TxType = TxType.SENT,
    val note: String = "",
    val timestamp: Long = 0L
)

data class PricePoint(
    val label: String,
    val price: Double
)

data class WalletAnalytics(
    val totalBought: Double = 0.0,
    val totalSold: Double = 0.0,
    val totalSent: Double = 0.0,
    val totalReceived: Double = 0.0,
    val totalCount: Int = 0
) {
    val totalInflow: Double get() = totalBought + totalReceived
    val totalOutflow: Double get() = totalSold + totalSent
}
