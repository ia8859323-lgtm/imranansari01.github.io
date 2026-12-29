package com.imran.digitalcoin.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.digitalcoin.BuildConfig
import com.imran.digitalcoin.data.AppLanguage
import com.imran.digitalcoin.data.FormatUtils
import com.imran.digitalcoin.data.QrUtils
import com.imran.digitalcoin.data.TxType
import com.imran.digitalcoin.data.UserProfile
import com.imran.digitalcoin.data.WalletTransaction
import com.imran.digitalcoin.ui.components.GoldButton
import com.imran.digitalcoin.ui.components.StatusPill
import com.imran.digitalcoin.ui.i18n.WalletStrings
import com.imran.digitalcoin.ui.theme.Amber400
import com.imran.digitalcoin.ui.theme.Emerald400
import com.imran.digitalcoin.ui.theme.Rose400
import com.imran.digitalcoin.ui.theme.Slate300
import com.imran.digitalcoin.ui.theme.Slate400
import com.imran.digitalcoin.ui.theme.Slate600
import com.imran.digitalcoin.ui.theme.Slate700
import com.imran.digitalcoin.ui.theme.Slate800
import com.imran.digitalcoin.ui.theme.Slate900

@Composable
fun ReceiptDialog(
    tx: WalletTransaction,
    strings: WalletStrings,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val (label, accent) = when (tx.type) {
        TxType.BUY -> strings.filterBuy to Emerald400
        TxType.SELL -> strings.filterSell to Rose400
        TxType.SENT -> strings.filterSent to Amber400
        TxType.RECEIVED -> strings.filterReceived to Emerald400
    }
    val sign = if (tx.type == TxType.BUY || tx.type == TxType.RECEIVED) "+" else "-"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Slate800,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Emerald400.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = Emerald400,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = strings.receiptTitle,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$sign${FormatUtils.formatCoins(tx.amount)} ${strings.coinsUnit}",
                    color = accent,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "$label • ${strings.statusSuccess}",
                    color = Slate400,
                    fontSize = 12.sp
                )
            }
        },
        text = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Slate900,
                border = BorderStroke(1.dp, Slate700)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReceiptRow(strings.refIdLabel, tx.referenceId.ifBlank { tx.id.take(10) }, mono = true)
                    ReceiptRow(strings.dateTimeLabel, FormatUtils.formatDateTime(tx.timestamp))
                    HorizontalDivider(color = Slate700)
                    ReceiptRow(strings.fromLabel, tx.senderName)
                    ReceiptRow(strings.toLabel, tx.receiverName)
                    HorizontalDivider(color = Slate700)
                    ReceiptRow(strings.ratePerCoinLabel, FormatUtils.formatInr(tx.rateInr))
                    ReceiptRow(strings.inrValueLabel, FormatUtils.formatInr(tx.inrAmount), highlight = true)
                    if (tx.note.isNotBlank()) {
                        ReceiptRow("Note", tx.note)
                    }
                }
            }
        },
        confirmButton = {
            GoldButton(
                text = strings.shareReceiptBtn,
                icon = Icons.Rounded.Share,
                onClick = { QrUtils.shareReceiptText(context, tx, strings) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.closeBtn, color = Slate300)
            }
        }
    )
}

@Composable
private fun ReceiptRow(label: String, value: String, mono: Boolean = false, highlight: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Slate400, fontSize = 12.sp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            color = if (highlight) Amber400 else Color.White,
            fontSize = 12.sp,
            fontWeight = if (highlight || mono) FontWeight.Bold else FontWeight.Medium,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
        )
    }
}

@Composable
fun SettingsDialog(
    user: UserProfile,
    isAdmin: Boolean,
    isPinEnabled: Boolean,
    isRefreshing: Boolean = false,
    strings: WalletStrings,
    onRefreshProfile: () -> Unit = {},
    onSendPasswordReset: () -> Unit = {},
    onSetupOrChangePin: () -> Unit,
    onDisablePin: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isHi = strings.lang == AppLanguage.HINDI

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Slate800,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.settingsTitle,
                    color = Amber400,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(
                    label = if (isAdmin) strings.adminBadge else "v${BuildConfig.VERSION_NAME}",
                    isLive = !user.isBlocked
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Profile Section
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Slate900,
                    border = BorderStroke(1.dp, if (user.isBlocked) Rose400.copy(alpha = 0.55f) else Slate700)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.profileSection, color = Amber400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (user.isBlocked) {
                                    if (isHi) "ब्लॉक (Blocked)" else "Blocked"
                                } else {
                                    if (isHi) "सक्रिय (Active)" else "Active"
                                },
                                color = if (user.isBlocked) Rose400 else Emerald400,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(user.name.ifBlank { "Wallet User" }, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        if (user.username.isNotBlank()) Text(user.username, color = Slate300, fontSize = 12.sp)
                        if (user.email.isNotBlank()) Text(user.email, color = Slate400, fontSize = 12.sp)
                        if (user.mobile.isNotBlank()) Text("+91 ${user.mobile}", color = Slate400, fontSize = 12.sp)
                        Text(
                            text = "${if (isHi) "लाइव बैलेंस:" else "Live Balance:"} ${FormatUtils.formatCoins(user.balance)} COINS",
                            color = Emerald400,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "UID: ${user.uid.take(18)}${if (user.uid.length > 18) "…" else ""}",
                                color = Slate400,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("UID", user.uid))
                                    Toast.makeText(context, strings.uidCopied, Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Amber400, modifier = Modifier.size(16.dp))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onRefreshProfile,
                                enabled = !isRefreshing,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.55f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Emerald400, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isRefreshing) "..." else if (isHi) "सिंक करें" else "Sync",
                                    color = Emerald400,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = onSendPasswordReset,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Amber400.copy(alpha = 0.55f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.VpnKey, contentDescription = null, tint = Amber400, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isHi) "पासवर्ड रीसेट" else "Reset Pass",
                                    color = Amber400,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Security PIN Section
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Slate900,
                    border = BorderStroke(1.dp, Slate700)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = Amber400, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(strings.pinLockLabel, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (isPinEnabled) strings.pinLockActive else strings.pinLockOff,
                                    color = if (isPinEnabled) Emerald400 else Slate400,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoldButton(
                                text = if (isPinEnabled) strings.changePinBtn else strings.enablePinBtn,
                                onClick = onSetupOrChangePin,
                                modifier = Modifier.weight(1f)
                            )
                            if (isPinEnabled) {
                                OutlinedButton(
                                    onClick = onDisablePin,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Rose400.copy(alpha = 0.6f)),
                                    modifier = Modifier.height(50.dp)
                                ) {
                                    Text(strings.disablePinBtn, color = Rose400, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "${strings.firebaseProjectLabel} cardpay-50c00 • v${BuildConfig.VERSION_NAME}",
                    color = Slate400,
                    fontSize = 11.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.closeBtn, color = Amber400, fontWeight = FontWeight.Bold)
            }
        }
    )
}
