package com.imran.digitalcoin.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.digitalcoin.data.DashboardTab
import com.imran.digitalcoin.data.FormatUtils
import com.imran.digitalcoin.data.UserProfile
import com.imran.digitalcoin.ui.WalletUiState
import com.imran.digitalcoin.ui.WalletViewModel
import com.imran.digitalcoin.ui.components.InitialAvatar
import com.imran.digitalcoin.ui.components.LanguageTogglePill
import com.imran.digitalcoin.ui.components.StatusPill
import com.imran.digitalcoin.ui.theme.Amber400
import com.imran.digitalcoin.ui.theme.Amber500
import com.imran.digitalcoin.ui.theme.Emerald400
import com.imran.digitalcoin.ui.theme.Rose400
import com.imran.digitalcoin.ui.theme.Slate300
import com.imran.digitalcoin.ui.theme.Slate400
import com.imran.digitalcoin.ui.theme.Slate700
import com.imran.digitalcoin.ui.theme.Slate800
import com.imran.digitalcoin.ui.theme.Slate900
import com.imran.digitalcoin.ui.theme.Slate950

@Composable
fun DashboardScreen(
    state: WalletUiState,
    viewModel: WalletViewModel,
    onRequestPinSetup: () -> Unit,
    onAuthorizeWithPin: (action: () -> Unit) -> Unit
) {
    val strings = viewModel.strings
    val user = state.currentUser ?: UserProfile(uid = "", name = "", username = "", balance = 0.0)
    val snackbarHostState = remember { SnackbarHostState() }
    var showSettings by remember { mutableStateOf(false) }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        containerColor = Slate900,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = if (state.isError) Rose400 else Emerald400,
                    contentColor = Slate950,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        topBar = {
            Surface(color = Slate800, shadowElevation = 4.dp) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showSettings = true },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InitialAvatar(name = user.name, sizeDp = 40)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = user.name.ifBlank { "Wallet User" },
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    StatusPill(
                                        label = if (state.isAdmin) strings.adminBadge else strings.liveBadge,
                                        isLive = true
                                    )
                                }
                                Text(
                                    text = user.username.ifBlank { user.email },
                                    color = Amber400,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        LanguageTogglePill(language = state.language, onClick = { viewModel.toggleLanguage() })
                        IconButton(
                            onClick = { viewModel.refreshProfile() },
                            enabled = !state.isRefreshingProfile,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Sync Profile",
                                tint = if (state.isRefreshingProfile) Slate400 else Emerald400,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(onClick = { showSettings = true }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Security, contentDescription = "Security", tint = if (state.isPinEnabled) Emerald400 else Slate400, modifier = Modifier.size(19.dp))
                        }
                        IconButton(onClick = { viewModel.logout() }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Logout, contentDescription = strings.logoutBtn, tint = Rose400, modifier = Modifier.size(19.dp))
                        }
                    }
                    if (state.isLoading || state.isRefreshingProfile) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = Amber400,
                            trackColor = Slate700
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(Slate700)
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = Slate800,
                tonalElevation = 8.dp
            ) {
                val items = listOf(
                    Triple(DashboardTab.TRADE, strings.navTrade, Icons.Rounded.Storefront),
                    Triple(DashboardTab.TRANSFER, strings.navTransfer, Icons.Rounded.Send),
                    Triple(DashboardTab.QR, strings.navQr, Icons.Rounded.QrCode2),
                    Triple(DashboardTab.ANALYTICS, strings.navCharts, Icons.Rounded.BarChart),
                    Triple(DashboardTab.HISTORY, strings.navHistory, Icons.Rounded.History)
                )
                items.forEach { (tab, label, icon) ->
                    NavigationBarItem(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp)) },
                        label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Slate950,
                            selectedTextColor = Amber400,
                            indicatorColor = Amber500,
                            unselectedIconColor = Slate400,
                            unselectedTextColor = Slate400
                        )
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (user.isBlocked) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Rose400.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Rose400.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = if (state.language == com.imran.digitalcoin.data.AppLanguage.HINDI) {
                            "⚠ आपका खाता एडमिन द्वारा ब्लॉक किया गया है। Buy/Sell/Transfer बंद है।"
                        } else {
                            "⚠ Your account has been blocked by Admin. Buy/Sell/Transfer is disabled."
                        },
                        color = Rose400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            state.dbWarning?.let { warn ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = Amber500.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Amber500.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "⚠ $warn",
                        color = Amber400,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Hero Wallet Balance Card (inspired directly by reference HTML)
            BalanceHeroCard(
                balance = user.balance,
                rateInr = state.rateInr,
                strings = strings,
                onBuySellClick = { viewModel.selectTab(DashboardTab.TRADE) },
                onSendClick = { viewModel.selectTab(DashboardTab.TRANSFER) },
                onMyQrClick = { viewModel.openMyQr() }
            )

            AnimatedContent(
                targetState = state.activeTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "dashboard_tab"
            ) { tab ->
                when (tab) {
                    DashboardTab.TRADE -> TradeSection(
                        balance = user.balance,
                        rateInr = state.rateInr,
                        isAdmin = state.isAdmin,
                        myRequests = state.myTradeRequests,
                        adminRequests = state.adminTradeRequests,
                        strings = strings,
                        onSubmitBuyRequest = { coins, utr, refId ->
                            viewModel.submitBuyRequest(coins, utr, refId)
                        },
                        onSubmitSellRequest = { coins, userUpiId ->
                            if (state.isPinEnabled) {
                                onAuthorizeWithPin { viewModel.submitSellRequest(coins, userUpiId) }
                            } else {
                                viewModel.submitSellRequest(coins, userUpiId)
                            }
                        },
                        onApproveRequest = { req -> viewModel.approveRequest(req) },
                        onRejectRequest = { req -> viewModel.rejectRequest(req) },
                        onOpenTransfer = { viewModel.selectTab(DashboardTab.TRANSFER) },
                        onNotify = { msg, isErr -> viewModel.showMessage(msg, isErr) }
                    )
                    DashboardTab.TRANSFER -> TransferSection(
                        balance = user.balance,
                        rateInr = state.rateInr,
                        recipientInput = state.recipientInput,
                        lookupState = state.recipientLookupState,
                        resolvedRecipient = state.resolvedRecipient,
                        lookupError = state.recipientLookupError,
                        strings = strings,
                        onRecipientChange = { viewModel.updateRecipientInput(it) },
                        onOpenScanner = {
                            viewModel.selectQrSubTab(0)
                            viewModel.selectTab(DashboardTab.QR)
                        },
                        onSendConfirmed = { coins, note ->
                            if (state.isPinEnabled) {
                                onAuthorizeWithPin { viewModel.executeTransfer(coins, note) }
                            } else {
                                viewModel.executeTransfer(coins, note)
                            }
                        }
                    )
                    DashboardTab.QR -> QrSection(
                        user = user,
                        subTab = state.qrSubTab,
                        strings = strings,
                        onSelectSubTab = { viewModel.selectQrSubTab(it) },
                        onQrDecoded = { raw -> viewModel.onQrScanned(raw) }
                    )
                    DashboardTab.ANALYTICS -> AnalyticsSection(
                        analytics = state.analytics,
                        selectedRange = state.selectedTimeRange,
                        strings = strings,
                        onSelectRange = { viewModel.selectTimeRange(it) }
                    )
                    DashboardTab.HISTORY -> HistorySection(
                        transactions = state.transactions,
                        filter = state.historyFilter,
                        query = state.historyQuery,
                        strings = strings,
                        onFilterChange = { viewModel.updateHistoryFilter(it) },
                        onQueryChange = { viewModel.updateHistoryQuery(it) },
                        onTxClick = { tx -> viewModel.openReceipt(tx) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    state.selectedReceipt?.let { tx ->
        ReceiptDialog(
            tx = tx,
            strings = strings,
            onDismiss = { viewModel.openReceipt(null) }
        )
    }

    if (showSettings) {
        SettingsDialog(
            user = user,
            isAdmin = state.isAdmin,
            isPinEnabled = state.isPinEnabled,
            isRefreshing = state.isRefreshingProfile,
            strings = strings,
            onRefreshProfile = { viewModel.refreshProfile() },
            onSendPasswordReset = { viewModel.sendPasswordResetForCurrentUser() },
            onSetupOrChangePin = {
                showSettings = false
                onRequestPinSetup()
            },
            onDisablePin = {
                showSettings = false
                onAuthorizeWithPin { viewModel.disablePin() }
            },
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun BalanceHeroCard(
    balance: Double,
    rateInr: Double,
    strings: com.imran.digitalcoin.ui.i18n.WalletStrings,
    onBuySellClick: () -> Unit,
    onSendClick: () -> Unit,
    onMyQrClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1E293B), Color(0xFF172133), Color(0xFF0F172A))
                )
            )
            .border(1.dp, Amber500.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
            .padding(20.dp)
    ) {
        // Subtle wallet watermark icon matching reference HTML
        Icon(
            imageVector = Icons.Rounded.AccountBalanceWallet,
            contentDescription = null,
            tint = Slate700.copy(alpha = 0.28f),
            modifier = Modifier
                .size(110.dp)
                .align(Alignment.BottomEnd)
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            Text(strings.totalBalanceLabel, color = Slate400, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = FormatUtils.formatCoins(balance),
                    color = Amber400,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.coinsUnit,
                    color = Slate300,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${strings.rateLabel} ${FormatUtils.formatInr(rateInr)} | ${strings.totalValueLabel} ${FormatUtils.formatInr(balance * rateInr)}",
                    color = Slate300,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Emerald400.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text("+2.6%", color = Emerald400, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroActionButton(
                    text = strings.actionBuySell,
                    icon = Icons.Rounded.ShoppingCart,
                    primary = true,
                    onClick = onBuySellClick,
                    modifier = Modifier.weight(1.2f)
                )
                HeroActionButton(
                    text = strings.actionSend,
                    icon = Icons.Rounded.Send,
                    primary = false,
                    onClick = onSendClick,
                    modifier = Modifier.weight(1f)
                )
                HeroActionButton(
                    text = strings.actionMyQr,
                    icon = Icons.Rounded.QrCode2,
                    primary = false,
                    onClick = onMyQrClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroActionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (primary) Amber500 else Slate700.copy(alpha = 0.85f),
        border = if (primary) null else BorderStroke(1.dp, Slate400.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (primary) Slate950 else Color.White,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = text,
                color = if (primary) Slate950 else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
