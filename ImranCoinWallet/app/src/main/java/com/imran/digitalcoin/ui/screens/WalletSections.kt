package com.imran.digitalcoin.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.imran.digitalcoin.data.FormatUtils
import com.imran.digitalcoin.data.HistoryFilter
import com.imran.digitalcoin.data.PaymentConfig
import com.imran.digitalcoin.data.QrUtils
import com.imran.digitalcoin.data.TimeRange
import com.imran.digitalcoin.data.TradeRequest
import com.imran.digitalcoin.data.TradeRequestStatus
import com.imran.digitalcoin.data.TradeRequestType
import com.imran.digitalcoin.data.TxType
import com.imran.digitalcoin.data.UserProfile
import com.imran.digitalcoin.data.WalletAnalytics
import com.imran.digitalcoin.data.WalletTransaction
import com.imran.digitalcoin.ui.RecipientLookupState
import com.imran.digitalcoin.ui.components.DarkInputField
import com.imran.digitalcoin.ui.components.GoldButton
import com.imran.digitalcoin.ui.components.QuickChip
import com.imran.digitalcoin.ui.components.WalletCard
import com.imran.digitalcoin.ui.i18n.WalletStrings
import com.imran.digitalcoin.ui.theme.Amber400
import com.imran.digitalcoin.ui.theme.Amber500
import com.imran.digitalcoin.ui.theme.Emerald400
import com.imran.digitalcoin.ui.theme.Emerald600
import com.imran.digitalcoin.ui.theme.Rose400
import com.imran.digitalcoin.ui.theme.Rose600
import com.imran.digitalcoin.ui.theme.Sky400
import com.imran.digitalcoin.ui.theme.Slate300
import com.imran.digitalcoin.ui.theme.Slate400
import com.imran.digitalcoin.ui.theme.Slate600
import com.imran.digitalcoin.ui.theme.Slate700
import com.imran.digitalcoin.ui.theme.Slate800
import com.imran.digitalcoin.ui.theme.Slate900
import com.imran.digitalcoin.ui.theme.Slate950
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

// ================== 1. TRADE SECTION (REAL UPI BUY / SELL) ==================
@Composable
fun TradeSection(
    balance: Double,
    rateInr: Double,
    isAdmin: Boolean,
    myRequests: List<TradeRequest>,
    adminRequests: List<TradeRequest>,
    strings: WalletStrings,
    onSubmitBuyRequest: (coins: Double, utrNumber: String, referenceId: String) -> Unit,
    onSubmitSellRequest: (coins: Double, userUpiId: String) -> Unit,
    onApproveRequest: (TradeRequest) -> Unit,
    onRejectRequest: (TradeRequest) -> Unit,
    onOpenTransfer: () -> Unit,
    onNotify: (message: String, isError: Boolean) -> Unit
) {
    val context = LocalContext.current
    var tradeTab by remember { mutableIntStateOf(0) } // 0 = Buy, 1 = Sell
    var amountText by remember { mutableStateOf("10") }
    var utrText by remember { mutableStateOf("") }
    var userUpiText by remember { mutableStateOf("") }
    var currentRefId by remember { mutableStateOf(FormatUtils.generateReferenceId()) }
    var confirmAction by remember { mutableStateOf<Pair<TradeRequest, Boolean>?>(null) } // request to isApprove

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val totalInr = parsedAmount * rateInr
    val upiUri = remember(totalInr, currentRefId) {
        FormatUtils.buildUpiPaymentUri(
            upiId = PaymentConfig.MERCHANT_UPI_ID,
            payeeName = PaymentConfig.MERCHANT_NAME,
            amountInr = totalInr,
            note = "ImranCoin $currentRefId",
            trRef = currentRefId
        )
    }
    val upiQrBitmap = remember(upiUri) {
        QrUtils.generateQrBitmap(upiUri, 420)
    }

    val upiLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val raw = result.data?.getStringExtra("response")
            ?: result.data?.getStringExtra("Status")
        val extracted = FormatUtils.extractUpiTxnRef(raw)
        if (!extracted.isNullOrBlank()) {
            utrText = extracted
        }
    }

    fun copyToClipboard(label: String, text: String, toast: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        WalletCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Storefront, contentDescription = null, tint = Amber400, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.tradeTitle, color = Amber400, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Buy vs Sell Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Slate900)
                    .border(1.dp, Slate700, RoundedCornerShape(12.dp))
                    .padding(4.dp)
            ) {
                listOf(strings.buyTab, strings.sellTab).forEachIndexed { idx, label ->
                    val active = tradeTab == idx
                    val activeColor = if (idx == 0) Emerald600 else Rose600
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) activeColor else Color.Transparent)
                            .clickable { tradeTab = idx }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.White else Slate400,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            DarkInputField(
                value = amountText,
                onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) amountText = it },
                label = strings.amountCoinsLabel,
                placeholder = "10",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("5", "10", "25", "50", "100").forEach { preset ->
                    QuickChip(
                        label = preset,
                        selected = amountText == preset,
                        onClick = { amountText = preset }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = Slate900,
                border = BorderStroke(1.dp, Slate700)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (tradeTab == 0) strings.totalCostLabel else strings.totalPayoutLabel,
                        color = Slate300,
                        fontSize = 13.sp
                    )
                    Text(
                        text = FormatUtils.formatInr(totalInr),
                        color = Amber400,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (tradeTab == 0) {
                // ===== BUY WITH UPI (ia8859323@okaxis) =====
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Slate900,
                    border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.45f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = Emerald400, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.upiPaymentTitle, color = Emerald400, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }

                        // Merchant UPI ID Row with Copy button
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Slate800,
                            border = BorderStroke(1.dp, Slate700)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(strings.merchantUpiLabel, color = Slate400, fontSize = 11.sp)
                                    Text(
                                        text = PaymentConfig.MERCHANT_UPI_ID,
                                        color = Amber400,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        copyToClipboard("UPI ID", PaymentConfig.MERCHANT_UPI_ID, strings.upiCopied)
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Amber400.copy(alpha = 0.6f))
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Amber400, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.copyUpiBtn, color = Amber400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (parsedAmount > 0.0) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White,
                                shadowElevation = 4.dp
                            ) {
                                Image(
                                    bitmap = upiQrBitmap.asImageBitmap(),
                                    contentDescription = "UPI Payment QR",
                                    modifier = Modifier
                                        .size(180.dp)
                                        .padding(10.dp)
                                )
                            }
                            Text(
                                text = strings.upiQrHint,
                                color = Slate400,
                                fontSize = 11.sp,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Ref: $currentRefId",
                                color = Slate300,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )

                            GoldButton(
                                text = strings.payWithUpiBtn,
                                icon = Icons.Rounded.OpenInNew,
                                containerColor = Amber500,
                                contentColor = Slate950,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))
                                    try {
                                        upiLauncher.launch(Intent.createChooser(intent, strings.payWithUpiBtn))
                                    } catch (_: ActivityNotFoundException) {
                                        onNotify(strings.noUpiAppFound, true)
                                    }
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                DarkInputField(
                    value = utrText,
                    onValueChange = { if (it.length <= 22) utrText = it.replace(" ", "") },
                    label = strings.utrLabel,
                    placeholder = strings.utrHint
                )

                Spacer(modifier = Modifier.height(12.dp))
                GoldButton(
                    text = strings.submitBuyRequestBtn,
                    containerColor = Emerald600,
                    contentColor = Color.White,
                    enabled = parsedAmount > 0.0,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (!FormatUtils.isValidUtr(utrText)) {
                            onNotify(strings.invalidUtr, true)
                        } else {
                            val submittedRef = currentRefId
                            val submittedUtr = utrText.trim()
                            utrText = ""
                            currentRefId = FormatUtils.generateReferenceId()
                            onSubmitBuyRequest(parsedAmount, submittedUtr, submittedRef)
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = strings.upiVerificationNote,
                    color = Slate400,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            } else {
                // ===== SELL / WITHDRAW TO USER UPI =====
                DarkInputField(
                    value = userUpiText,
                    onValueChange = { userUpiText = it.replace(" ", "") },
                    label = strings.userUpiLabel,
                    placeholder = strings.userUpiHint
                )

                Spacer(modifier = Modifier.height(12.dp))
                GoldButton(
                    text = strings.submitSellRequestBtn,
                    containerColor = Rose600,
                    contentColor = Color.White,
                    enabled = parsedAmount > 0.0 && parsedAmount <= balance,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (!FormatUtils.isValidUpiId(userUpiText)) {
                            onNotify(strings.invalidUpiId, true)
                        } else {
                            val upi = userUpiText.trim()
                            userUpiText = ""
                            onSubmitSellRequest(parsedAmount, upi)
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenTransfer() },
                    shape = RoundedCornerShape(10.dp),
                    color = Slate900,
                    border = BorderStroke(1.dp, Slate700)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, tint = Amber400, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.sellP2pTip, color = Slate300, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
            }
        }

        // ===== ADMIN APPROVAL PANEL (ONLY FOR ADMIN_EMAIL) =====
        if (isAdmin) {
            val pendingCount = adminRequests.count { it.status == TradeRequestStatus.PENDING }
            WalletCard(borderColor = Amber500.copy(alpha = 0.65f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = Amber400, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.adminPanelTitle, color = Amber400, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (pendingCount > 0) Amber500.copy(alpha = 0.2f) else Slate700
                    ) {
                        Text(
                            text = "${strings.adminPendingCount} $pendingCount",
                            color = if (pendingCount > 0) Amber400 else Slate300,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                if (adminRequests.isEmpty()) {
                    Text(strings.noAdminRequests, color = Slate400, fontSize = 12.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        adminRequests.take(15).forEach { req ->
                            AdminRequestRow(
                                request = req,
                                strings = strings,
                                onCopy = { value -> copyToClipboard("Ref", value, strings.utrCopied) },
                                onApprove = { confirmAction = req to true },
                                onReject = { confirmAction = req to false }
                            )
                        }
                    }
                }
            }
        }

        // ===== USER'S OWN BUY / SELL REQUESTS =====
        if (myRequests.isNotEmpty()) {
            WalletCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = Sky400, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.myRequestsTitle, color = Sky400, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    myRequests.take(10).forEach { req ->
                        UserRequestRow(request = req, strings = strings)
                    }
                }
            }
        }
    }

    confirmAction?.let { (req, isApprove) ->
        val refDetail = if (req.type == TradeRequestType.BUY) "UTR: ${req.utrNumber}" else "UPI: ${req.userUpiId}"
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            containerColor = Slate800,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = if (isApprove) strings.confirmApproveTitle else strings.confirmRejectTitle,
                    color = if (isApprove) Emerald400 else Rose400,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${req.type.name} • ${req.userName}", color = Color.White, fontWeight = FontWeight.Bold)
                    Text(
                        "${FormatUtils.formatCoins(req.coins)} ${strings.coinsUnit} = ${FormatUtils.formatInr(req.inrAmount)}",
                        color = Amber400,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(refDetail, color = Slate300, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = {
                GoldButton(
                    text = if (isApprove) strings.approveBtn else strings.rejectBtn,
                    containerColor = if (isApprove) Emerald600 else Rose600,
                    contentColor = Color.White,
                    onClick = {
                        confirmAction = null
                        if (isApprove) onApproveRequest(req) else onRejectRequest(req)
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { confirmAction = null }) {
                    Text(strings.cancelBtn, color = Slate300)
                }
            }
        )
    }
}

@Composable
private fun UserRequestRow(request: TradeRequest, strings: WalletStrings) {
    val isBuy = request.type == TradeRequestType.BUY
    val (statusLabel, statusColor) = when (request.status) {
        TradeRequestStatus.PENDING -> strings.statusPending to Amber400
        TradeRequestStatus.APPROVED -> strings.statusApproved to Emerald400
        TradeRequestStatus.REJECTED -> strings.statusRejected to Rose400
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Slate900,
        border = BorderStroke(1.dp, Slate700)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${if (isBuy) strings.buyTab else strings.sellTab} • ${FormatUtils.formatCoins(request.coins)} ${strings.coinsUnit}",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isBuy) "UTR: ${request.utrNumber}" else "UPI: ${request.userUpiId}",
                    color = Slate400,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = FormatUtils.formatShortTime(request.createdAt),
                    color = Slate400,
                    fontSize = 10.sp
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(FormatUtils.formatInr(request.inrAmount), color = Amber400, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = statusLabel,
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminRequestRow(
    request: TradeRequest,
    strings: WalletStrings,
    onCopy: (String) -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val isBuy = request.type == TradeRequestType.BUY
    val isPending = request.status == TradeRequestStatus.PENDING
    val refValue = if (isBuy) request.utrNumber else request.userUpiId
    val (statusLabel, statusColor) = when (request.status) {
        TradeRequestStatus.PENDING -> strings.statusPending to Amber400
        TradeRequestStatus.APPROVED -> strings.statusApproved to Emerald400
        TradeRequestStatus.REJECTED -> strings.statusRejected to Rose400
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = Slate900,
        border = BorderStroke(1.dp, if (isPending) Amber500.copy(alpha = 0.5f) else Slate700)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${if (isBuy) "BUY" else "SELL"} • ${request.userName}",
                    color = if (isBuy) Emerald400 else Rose400,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(statusLabel, color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            if (request.userEmail.isNotBlank()) {
                Text(request.userEmail, color = Slate400, fontSize = 11.sp)
            }
            Text(
                text = "${FormatUtils.formatCoins(request.coins)} ${strings.coinsUnit} = ${FormatUtils.formatInr(request.inrAmount)}",
                color = Amber400,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isBuy) "UTR: $refValue" else "UPI: $refValue",
                    color = Slate300,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { onCopy(refValue) }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Amber400, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(strings.copyUtrBtn, color = Amber400, fontSize = 11.sp)
                }
            }
            if (isPending) {
                HorizontalDivider(color = Slate700)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoldButton(
                        text = strings.approveBtn,
                        icon = Icons.Rounded.CheckCircle,
                        containerColor = Emerald600,
                        contentColor = Color.White,
                        modifier = Modifier.weight(1f),
                        onClick = onApprove
                    )
                    GoldButton(
                        text = strings.rejectBtn,
                        icon = Icons.Rounded.Cancel,
                        containerColor = Rose600,
                        contentColor = Color.White,
                        modifier = Modifier.weight(1f),
                        onClick = onReject
                    )
                }
            }
        }
    }
}

// ================== 2. TRANSFER SECTION ==================
@Composable
fun TransferSection(
    balance: Double,
    rateInr: Double,
    recipientInput: String,
    lookupState: RecipientLookupState,
    resolvedRecipient: UserProfile?,
    lookupError: String? = null,
    strings: WalletStrings,
    onRecipientChange: (String) -> Unit,
    onOpenScanner: () -> Unit,
    onSendConfirmed: (coins: Double, note: String) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var showConfirm by remember { mutableStateOf(false) }

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val canProceed = parsedAmount > 0 && parsedAmount <= balance && lookupState == RecipientLookupState.FOUND

    WalletCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Send, contentDescription = null, tint = Amber400, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.transferTitle, color = Amber400, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(14.dp))

        DarkInputField(
            value = recipientInput,
            onValueChange = onRecipientChange,
            label = strings.recipientLabel,
            placeholder = strings.recipientHint,
            trailingContent = {
                IconButton(onClick = onOpenScanner) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan QR", tint = Amber400)
                }
            }
        )

        Spacer(modifier = Modifier.height(6.dp))
        when (lookupState) {
            RecipientLookupState.SEARCHING -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Amber400)
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.verifyingRecipient, color = Slate400, fontSize = 12.sp)
            }
            RecipientLookupState.FOUND -> {
                val handle = resolvedRecipient?.let {
                    it.username.ifBlank { it.mobile.ifBlank { "${it.uid.take(10)}…" } }
                }.orEmpty()
                Text(
                    text = if (handle.isNotBlank()) {
                        "${strings.recipientFound} ${resolvedRecipient?.name.orEmpty()} ($handle)"
                    } else {
                        "${strings.recipientFound} ${resolvedRecipient?.name.orEmpty()}"
                    },
                    color = Emerald400,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            RecipientLookupState.NOT_FOUND -> Text(strings.recipientNotFound, color = Rose400, fontSize = 12.sp)
            RecipientLookupState.MISMATCH -> Text(strings.recipientUidMismatch, color = Rose400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            RecipientLookupState.ERROR -> Text(
                text = lookupError?.takeIf { it.isNotBlank() } ?: strings.recipientLookupFailed,
                color = Rose400,
                fontSize = 12.sp
            )
            RecipientLookupState.WRONG_QR -> Text(
                text = lookupError?.takeIf { it.isNotBlank() } ?: strings.qrInvalidToast,
                color = Amber400,
                fontSize = 12.sp
            )
            RecipientLookupState.SELF -> Text(strings.cannotSendSelf, color = Rose400, fontSize = 12.sp)
            RecipientLookupState.IDLE -> {}
        }

        Spacer(modifier = Modifier.height(12.dp))
        DarkInputField(
            value = amountText,
            onValueChange = { if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) amountText = it },
            label = strings.amountCoinsLabel,
            placeholder = "0.00",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("5", "10", "25", "50").forEach { preset ->
                QuickChip(label = preset, selected = amountText == preset, onClick = { amountText = preset })
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        DarkInputField(
            value = noteText,
            onValueChange = { noteText = it },
            label = strings.noteLabel,
            placeholder = strings.noteHint
        )

        Spacer(modifier = Modifier.height(16.dp))
        GoldButton(
            text = strings.sendSecurelyBtn,
            icon = Icons.Rounded.Send,
            enabled = canProceed,
            modifier = Modifier.fillMaxWidth(),
            onClick = { showConfirm = true }
        )
    }

    if (showConfirm && resolvedRecipient != null) {
        val confirmHandle = resolvedRecipient.username.ifBlank {
            resolvedRecipient.mobile.ifBlank { "${resolvedRecipient.uid.take(12)}…" }
        }
        AlertDialog(
            onDismissRequest = { showConfirm = false },
            containerColor = Slate800,
            shape = RoundedCornerShape(20.dp),
            title = { Text(strings.confirmTransferTitle, color = Amber400, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "${strings.toLabel}: ${resolvedRecipient.name}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        confirmHandle,
                        color = Slate400,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        "${FormatUtils.formatCoins(parsedAmount)} ${strings.coinsUnit} (${FormatUtils.formatInr(parsedAmount * rateInr)})",
                        color = Amber400,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (noteText.isNotBlank()) {
                        Text("Note: $noteText", color = Slate300, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                GoldButton(
                    text = strings.confirmBtn,
                    onClick = {
                        val amt = parsedAmount
                        val note = noteText
                        showConfirm = false
                        amountText = ""
                        noteText = ""
                        onSendConfirmed(amt, note)
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showConfirm = false }) {
                    Text(strings.cancelBtn, color = Slate300)
                }
            }
        )
    }
}

// ================== 3. QR SCANNER + MY QR CODE ==================
@Composable
fun QrSection(
    user: UserProfile,
    subTab: Int,
    strings: WalletStrings,
    onSelectSubTab: (Int) -> Unit,
    onQrDecoded: (String) -> Unit
) {
    val context = LocalContext.current

    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val contents = result.contents
        if (!contents.isNullOrBlank()) {
            onQrDecoded(contents)
        }
    }

    fun launchScanner() {
        val options = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt(strings.qrScanDesc)
            setCameraId(0)
            setBeepEnabled(true)
            setOrientationLocked(true)
            setCaptureActivity(PortraitCaptureActivity::class.java)
        }
        scanLauncher.launch(options)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchScanner()
        } else {
            Toast.makeText(context, strings.cameraPermissionNeeded, Toast.LENGTH_LONG).show()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Segmented toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Slate800)
                .border(1.dp, Slate700, RoundedCornerShape(14.dp))
                .padding(5.dp)
        ) {
            listOf(strings.qrScanTab, strings.qrMyTab).forEachIndexed { idx, label ->
                val active = subTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) Amber500 else Color.Transparent)
                        .clickable { onSelectSubTab(idx) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Slate950 else Slate400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (subTab == 0) {
            WalletCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(136.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Slate900)
                            .border(2.dp, Amber500.copy(alpha = 0.5f), RoundedCornerShape(24.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = Amber400,
                            modifier = Modifier.size(68.dp)
                        )
                    }
                    Text(strings.qrScanTitle, color = Amber400, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(
                        strings.qrScanDesc,
                        color = Slate400,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    GoldButton(
                        text = strings.openCameraBtn,
                        icon = Icons.Rounded.CameraAlt,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) launchScanner() else permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    )
                }
            }
        } else {
            val qrReady = user.uid.isNotBlank()
            val qrBitmap = remember(user.uid, user.username, user.mobile, user.name) {
                if (qrReady) {
                    QrUtils.generateQrBitmap(FormatUtils.buildQrPayload(user), 540)
                } else {
                    null
                }
            }
            WalletCard(borderColor = Amber500.copy(alpha = 0.5f)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = Amber400, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.qrMyTitle, color = Amber400, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(strings.qrMyDesc, color = Slate400, fontSize = 12.sp, textAlign = TextAlign.Center)

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        shadowElevation = 6.dp
                    ) {
                        if (qrBitmap != null) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Wallet QR Code",
                                modifier = Modifier
                                    .size(220.dp)
                                    .padding(14.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(220.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = Amber500)
                            }
                        }
                    }

                    Text(user.name.ifBlank { "—" }, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(
                        user.username.ifBlank { user.mobile.ifBlank { if (qrReady) "${user.uid.take(12)}…" else "" } },
                        color = Amber400,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GoldButton(
                            text = strings.shareQrBtn,
                            icon = Icons.Rounded.Share,
                            enabled = qrReady,
                            modifier = Modifier.weight(1f),
                            onClick = { QrUtils.shareQrImage(context, user) }
                        )
                        OutlinedButton(
                            onClick = {
                                val saved = QrUtils.saveQrToGallery(context, user)
                                Toast.makeText(
                                    context,
                                    if (saved) strings.qrSaved else strings.qrSaveFailed,
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            enabled = qrReady,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Slate600),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = Amber400, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.saveQrBtn, color = Slate300, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    TextButton(
                        enabled = qrReady,
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Wallet UID", user.uid))
                            Toast.makeText(context, strings.uidCopied, Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Amber400, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${strings.copyUidBtn}: ${user.uid.take(14)}…", color = Amber400, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

// ================== 4. ANALYTICS & PRICE CHART ==================
@Composable
fun AnalyticsSection(
    analytics: WalletAnalytics,
    selectedRange: TimeRange,
    strings: WalletStrings,
    onSelectRange: (TimeRange) -> Unit
) {
    val points = remember(selectedRange) { FormatUtils.priceSeriesFor(selectedRange) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        WalletCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.TrendingUp, contentDescription = null, tint = Amber400, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.priceTrendTitle, color = Amber400, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeRange.entries.forEach { range ->
                    QuickChip(
                        label = range.label,
                        selected = selectedRange == range,
                        onClick = { onSelectRange(range) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            PriceChartView(points = points)
        }

        WalletCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.BarChart, contentDescription = null, tint = Amber400, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.portfolioSummaryTitle, color = Amber400, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricBox(strings.boughtLabel, "+${FormatUtils.formatCoins(analytics.totalBought)}", Emerald400, Modifier.weight(1f))
                MetricBox(strings.soldLabel, "-${FormatUtils.formatCoins(analytics.totalSold)}", Rose400, Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricBox(strings.receivedLabel, "+${FormatUtils.formatCoins(analytics.totalReceived)}", Sky400, Modifier.weight(1f))
                MetricBox(strings.sentLabel, "-${FormatUtils.formatCoins(analytics.totalSent)}", Amber400, Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(14.dp))
            val totalFlow = (analytics.totalInflow + analytics.totalOutflow).takeIf { it > 0 } ?: 1.0
            val inflowFrac = (analytics.totalInflow / totalFlow).toFloat().coerceIn(0.05f, 0.95f)
            Text(strings.inflowVsOutflow, color = Slate400, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Slate900)
            ) {
                Box(
                    modifier = Modifier
                        .weight(inflowFrac)
                        .height(12.dp)
                        .background(Emerald400)
                )
                Box(
                    modifier = Modifier
                        .weight(1f - inflowFrac)
                        .height(12.dp)
                        .background(Rose400)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("${strings.txCountLabel} ${analytics.totalCount}", color = Slate300, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text(
                    "In ${FormatUtils.formatCoins(analytics.totalInflow)} / Out ${FormatUtils.formatCoins(analytics.totalOutflow)}",
                    color = Slate400,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun MetricBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Slate900,
        border = BorderStroke(1.dp, Slate700)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, color = Slate400, fontSize = 11.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

// ================== 5. HISTORY SECTION ==================
@Composable
fun HistorySection(
    transactions: List<WalletTransaction>,
    filter: HistoryFilter,
    query: String,
    strings: WalletStrings,
    onFilterChange: (HistoryFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onTxClick: (WalletTransaction) -> Unit
) {
    val filtered = remember(transactions, filter, query) {
        FormatUtils.filterTransactions(transactions, filter, query)
    }

    WalletCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.History, contentDescription = null, tint = Amber400, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.historyTitle, color = Amber400, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(12.dp))

        DarkInputField(
            value = query,
            onValueChange = onQueryChange,
            label = "",
            placeholder = strings.searchHistoryHint,
            leadingContent = {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Slate400, modifier = Modifier.size(18.dp))
            }
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                HistoryFilter.ALL to strings.filterAll,
                HistoryFilter.BUY to strings.filterBuy,
                HistoryFilter.SELL to strings.filterSell,
                HistoryFilter.SENT to strings.filterSent,
                HistoryFilter.RECEIVED to strings.filterReceived
            ).forEach { (f, label) ->
                QuickChip(label = label, selected = filter == f, onClick = { onFilterChange(f) })
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        if (filtered.isEmpty()) {
            Text(
                text = strings.noTransactions,
                color = Slate400,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filtered.forEach { tx ->
                    TransactionRow(tx = tx, strings = strings, onClick = { onTxClick(tx) })
                }
            }
        }
    }
}

@Composable
private fun TransactionRow(
    tx: WalletTransaction,
    strings: WalletStrings,
    onClick: () -> Unit
) {
    val isInflow = tx.type == TxType.BUY || tx.type == TxType.RECEIVED
    val (title, accent) = when (tx.type) {
        TxType.BUY -> strings.filterBuy to Emerald400
        TxType.SELL -> strings.filterSell to Rose400
        TxType.SENT -> strings.filterSent to Amber400
        TxType.RECEIVED -> strings.filterReceived to Sky400
    }
    val party = if (isInflow) "${strings.fromLabel}: ${tx.senderName}" else "${strings.toLabel}: ${tx.receiverName}"
    val sign = if (isInflow) "+" else "-"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = Slate900,
        border = BorderStroke(1.dp, Slate700.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isInflow) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    if (tx.type == TxType.BUY || tx.type == TxType.RECEIVED) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
                    }
                }
                Text(party, color = Slate400, fontSize = 11.sp, maxLines = 1)
                Text(FormatUtils.formatShortTime(tx.timestamp), color = Slate400, fontSize = 10.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "$sign${FormatUtils.formatCoins(tx.amount)}",
                    color = accent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = FormatUtils.formatInr(tx.inrAmount),
                    color = Slate400,
                    fontSize = 11.sp
                )
            }
        }
    }
}
