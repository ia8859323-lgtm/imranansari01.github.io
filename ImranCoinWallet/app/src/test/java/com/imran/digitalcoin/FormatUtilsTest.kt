package com.imran.digitalcoin

import com.imran.digitalcoin.data.FormatUtils
import com.imran.digitalcoin.data.HistoryFilter
import com.imran.digitalcoin.data.ParsedQrResult
import com.imran.digitalcoin.data.QrMismatchKind
import com.imran.digitalcoin.data.TimeRange
import com.imran.digitalcoin.data.TxType
import com.imran.digitalcoin.data.UserProfile
import com.imran.digitalcoin.data.WalletTransaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatUtilsTest {

    @Test
    fun validatesMobileEmailAndPin() {
        assertTrue(FormatUtils.isValidMobile("9876543210"))
        assertTrue(FormatUtils.isValidMobile("+91 98765 43210"))
        assertTrue(FormatUtils.isValidMobile("09876543210"))
        assertEquals("9876543210", FormatUtils.normalizeMobile("+91-98765 43210"))
        assertEquals("9876543210", FormatUtils.normalizeMobile("09876543210"))
        assertEquals("", FormatUtils.normalizeMobile("Order 9876543210"))
        assertFalse(FormatUtils.isValidMobile("98765"))
        assertFalse(FormatUtils.isValidMobile("98765abcde"))

        assertEquals("imran@digicoin.app", FormatUtils.cleanEmail("  Imran@DigiCoin.app  "))
        assertEquals("user@gmail.com", FormatUtils.cleanEmail("user @gmail.com "))
        assertTrue(FormatUtils.isValidEmail("imran@digicoin.app"))
        assertTrue(FormatUtils.isValidEmail("  Test.User+1@gmail.com "))
        assertFalse(FormatUtils.isValidEmail("notanemail"))
        assertFalse(FormatUtils.isValidEmail("bad@domain"))
        assertFalse(FormatUtils.isValidEmail("@gmail.com"))

        assertTrue(FormatUtils.isValidPin("1247"))
        assertFalse(FormatUtils.isValidPin("12"))
        assertFalse(FormatUtils.isValidPin("12a4"))

        assertTrue(FormatUtils.isSafeRtdbKey("vjDXTdBsCXYtimQgJ4bvN1zpvaC2"))
        assertFalse(FormatUtils.isSafeRtdbKey("bad.key"))
        assertFalse(FormatUtils.isSafeRtdbKey("bad/key"))
        assertFalse(FormatUtils.isSafeRtdbKey("bad key"))
    }

    @Test
    fun buildsAndParsesQrPayload() {
        val profile = UserProfile(
            uid = "vjDXTdBsCXYtimQgJ4bvN1zpvaC2",
            name = "इमरान अंसारी & Co",
            mobile = "+91 98765 43210",
            username = "Imran.Ansari@digicoin"
        )
        val qr = FormatUtils.buildQrPayload(profile)
        assertTrue(qr.startsWith("digicoin://pay?"))
        assertEquals("vjDXTdBsCXYtimQgJ4bvN1zpvaC2", FormatUtils.parseQrRecipient(qr))

        val parsed = FormatUtils.parseQrScan(qr) as ParsedQrResult.DigiCoin
        assertEquals("vjDXTdBsCXYtimQgJ4bvN1zpvaC2", parsed.uid)
        assertEquals("imran.ansari@digicoin", parsed.username)
        assertEquals("9876543210", parsed.mobile)
        assertEquals("इमरान अंसारी & Co", parsed.name)

        // Legacy unencoded QR from v2.1 app must parse all fields cleanly
        val legacy = "digicoin://pay?uid=vjDXTdBsCXYtimQgJ4bvN1zpvaC2&username=rahul@digicoin&mobile=9876543210&name=Rahul Kumar"
        val legacyParsed = FormatUtils.parseQrScan(legacy) as ParsedQrResult.DigiCoin
        assertEquals("vjDXTdBsCXYtimQgJ4bvN1zpvaC2", legacyParsed.uid)
        assertEquals("rahul@digicoin", legacyParsed.username)
        assertEquals("9876543210", legacyParsed.mobile)
        assertEquals("Rahul Kumar", legacyParsed.name)

        // Legacy unencoded '+' inside handle must not be turned into a space
        val plusLegacy = "digicoin://pay?uid=abcDEF123456&username=user+1@digicoin&mobile=9876543210"
        val plusParsed = FormatUtils.parseQrScan(plusLegacy) as ParsedQrResult.DigiCoin
        assertEquals("user+1@digicoin", plusParsed.username)

        // URL-encoded @ and spaces must decode cleanly
        val encoded = "digicoin://pay?uid=abcDEF123456&username=friend%40digicoin&name=Amit%20Kumar"
        val encParsed = FormatUtils.parseQrScan(encoded) as ParsedQrResult.DigiCoin
        assertEquals("friend@digicoin", encParsed.username)
        assertEquals("Amit Kumar", encParsed.name)

        // Plain UID preserves case, plain mobile normalizes, plain username passes
        assertEquals(ParsedQrResult.Plain("vjDXTdBsCXYtimQgJ4bvN1zpvaC2"), FormatUtils.parseQrScan("vjDXTdBsCXYtimQgJ4bvN1zpvaC2"))
        assertEquals(ParsedQrResult.Plain("9876543210"), FormatUtils.parseQrScan("+91 98765 43210"))
        assertEquals(ParsedQrResult.Plain("friend@digicoin"), FormatUtils.parseQrScan("friend@digicoin"))
        assertEquals("friend@digicoin", FormatUtils.parseQrRecipient("friend@digicoin"))

        // Wrong QR types must be rejected instead of dumped into recipient field
        assertEquals(
            ParsedQrResult.WrongQrType(QrMismatchKind.UPI_QR),
            FormatUtils.parseQrScan("upi://pay?pa=ia8859323@okaxis&pn=Imran&am=100.00&cu=INR")
        )
        assertEquals(
            ParsedQrResult.WrongQrType(QrMismatchKind.WEB_URL),
            FormatUtils.parseQrScan("https://example.com/pay?id=123")
        )
        assertEquals(
            ParsedQrResult.WrongQrType(QrMismatchKind.INVALID),
            FormatUtils.parseQrScan("WIFI:S:Home;T:WPA;P:12345678;;")
        )
        assertEquals(
            ParsedQrResult.WrongQrType(QrMismatchKind.INVALID),
            FormatUtils.parseQrScan("Imran Digital Coin Wallet\nName: Imran\nID: imran@digicoin")
        )
        assertEquals(
            ParsedQrResult.WrongQrType(QrMismatchKind.INVALID),
            FormatUtils.parseQrScan("digicoin://pay?uid=&username=&mobile=")
        )
        assertEquals(10.25, FormatUtils.roundCoins(10.254), 0.0001)
    }

    @Test
    fun computesAnalyticsAndFiltersTransactions() {
        val list = listOf(
            WalletTransaction(id = "1", referenceId = "DCW-AA1", senderName = "Market", receiverName = "Imran", amount = 100.0, type = TxType.BUY),
            WalletTransaction(id = "2", referenceId = "DCW-BB2", senderName = "Imran", receiverName = "Market", amount = 20.0, type = TxType.SELL),
            WalletTransaction(id = "3", referenceId = "DCW-CC3", senderName = "Imran", receiverName = "Rahul", amount = 15.0, type = TxType.SENT, note = "tea"),
            WalletTransaction(id = "4", referenceId = "DCW-DD4", senderName = "Aarav", receiverName = "Imran", amount = 30.0, type = TxType.RECEIVED)
        )
        val stats = FormatUtils.computeAnalytics(list)
        assertEquals(100.0, stats.totalBought, 0.001)
        assertEquals(20.0, stats.totalSold, 0.001)
        assertEquals(15.0, stats.totalSent, 0.001)
        assertEquals(30.0, stats.totalReceived, 0.001)
        assertEquals(130.0, stats.totalInflow, 0.001)
        assertEquals(35.0, stats.totalOutflow, 0.001)

        assertEquals(1, FormatUtils.filterTransactions(list, HistoryFilter.SENT, "").size)
        assertEquals(1, FormatUtils.filterTransactions(list, HistoryFilter.ALL, "tea").size)
        assertEquals(1, FormatUtils.filterTransactions(list, HistoryFilter.ALL, "dcw-dd4").size)
    }

    @Test
    fun generatesPriceSeriesAndChange() {
        val week = FormatUtils.priceSeriesFor(TimeRange.WEEK)
        assertTrue(week.size >= 5)
        assertTrue(FormatUtils.percentChange(week) > 0.0)
    }

    @Test
    fun validatesUpiIdUtrAndPaymentUri() {
        assertTrue(FormatUtils.isValidUpiId("ia8859323@okaxis"))
        assertTrue(FormatUtils.isValidUpiId("user.name-1@ybl"))
        assertFalse(FormatUtils.isValidUpiId("invalid-upi"))
        assertFalse(FormatUtils.isValidUpiId("name@"))

        assertTrue(FormatUtils.isValidUtr("432156789012"))
        assertTrue(FormatUtils.isValidUtr("DCW12345ABCD"))
        assertFalse(FormatUtils.isValidUtr("12345"))
        assertFalse(FormatUtils.isValidUtr("bad utr with space"))

        val uri = FormatUtils.buildUpiPaymentUri(
            upiId = "ia8859323@okaxis",
            payeeName = "Imran Ansari",
            amountInr = 250.0,
            note = "ImranCoin DCW-12345678",
            trRef = "DCW-12345678"
        )
        assertTrue(uri.startsWith("upi://pay?"))
        assertTrue(uri.contains("pa=ia8859323%40okaxis"))
        assertTrue(uri.contains("am=250.00"))
        assertTrue(uri.contains("cu=INR"))

        assertEquals(
            "432156789012",
            FormatUtils.extractUpiTxnRef("txnId=ABC1234567&Status=SUCCESS&ApprovalRefNo=432156789012")
        )
        assertEquals(null, FormatUtils.extractUpiTxnRef("Status=FAILURE&ApprovalRefNo=123"))
        assertEquals("imran_dot_1@digicoin", FormatUtils.sanitizeDirectoryKey("  Imran.1@digicoin "))
    }
}
