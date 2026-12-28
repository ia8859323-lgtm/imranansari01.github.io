package com.imran.digitalcoin.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.imran.digitalcoin.data.AppLanguage
import com.imran.digitalcoin.data.BackendMode
import com.imran.digitalcoin.data.DashboardTab
import com.imran.digitalcoin.data.FormatUtils
import com.imran.digitalcoin.data.HistoryFilter
import com.imran.digitalcoin.data.PreferencesManager
import com.imran.digitalcoin.data.TimeRange
import com.imran.digitalcoin.data.TxType
import com.imran.digitalcoin.data.UserProfile
import com.imran.digitalcoin.data.WalletAnalytics
import com.imran.digitalcoin.data.WalletRepository
import com.imran.digitalcoin.data.WalletTransaction
import com.imran.digitalcoin.ui.i18n.WalletStrings
import com.imran.digitalcoin.ui.i18n.stringsFor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RecipientLookupState {
    IDLE, SEARCHING, FOUND, NOT_FOUND, SELF
}

data class WalletUiState(
    val language: AppLanguage = AppLanguage.HINDI,
    val isLoggedIn: Boolean = false,
    val isPinEnabled: Boolean = false,
    val isPinLocked: Boolean = false,
    val backendMode: BackendMode = BackendMode.FIREBASE,
    val isLoading: Boolean = false,
    val currentUser: UserProfile? = null,
    val rateInr: Double = FormatUtils.DEFAULT_RATE_INR,
    val transactions: List<WalletTransaction> = emptyList(),
    val analytics: WalletAnalytics = WalletAnalytics(),
    val activeTab: DashboardTab = DashboardTab.TRADE,
    val selectedTimeRange: TimeRange = TimeRange.WEEK,
    val historyFilter: HistoryFilter = HistoryFilter.ALL,
    val historyQuery: String = "",
    val recipientInput: String = "",
    val recipientLookupState: RecipientLookupState = RecipientLookupState.IDLE,
    val resolvedRecipient: UserProfile? = null,
    val selectedReceipt: WalletTransaction? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val authError: String? = null,
    val qrSubTab: Int = 0 // 0 = Scan, 1 = My QR
)

class WalletViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PreferencesManager(application)
    private val repo = WalletRepository(prefs)

    private val _state = MutableStateFlow(WalletUiState())
    val state: StateFlow<WalletUiState> = _state.asStateFlow()

    private var userStreamJob: Job? = null
    private var txStreamJob: Job? = null
    private var lookupJob: Job? = null

    val strings: WalletStrings get() = stringsFor(_state.value.language)

    init {
        val lang = prefs.getLanguage()
        val pinEnabled = prefs.isPinEnabled()
        val mode = prefs.getBackendMode()

        _state.update {
            it.copy(
                language = lang,
                isPinEnabled = pinEnabled,
                backendMode = mode
            )
        }

        // Restore active session
        val fbUid = repo.currentFirebaseUid()
        if (mode == BackendMode.FIREBASE && fbUid != null) {
            _state.update {
                it.copy(
                    isLoggedIn = true,
                    isPinLocked = pinEnabled,
                    backendMode = BackendMode.FIREBASE
                )
            }
            attachFirebaseListeners(fbUid)
        } else if (mode == BackendMode.DEMO && prefs.isDemoLoggedIn()) {
            val demoUser = prefs.loadDemoUser()
            val demoTx = prefs.loadDemoTransactions()
            if (demoUser != null) {
                _state.update {
                    it.copy(
                        isLoggedIn = true,
                        isPinLocked = pinEnabled,
                        backendMode = BackendMode.DEMO,
                        currentUser = demoUser,
                        transactions = demoTx.sortedByDescending { tx -> tx.timestamp },
                        analytics = FormatUtils.computeAnalytics(demoTx)
                    )
                }
            }
        }
    }

    fun toggleLanguage() {
        val next = if (_state.value.language == AppLanguage.HINDI) AppLanguage.ENGLISH else AppLanguage.HINDI
        prefs.setLanguage(next)
        _state.update { it.copy(language = next) }
    }

    fun clearMessage() {
        _state.update { it.copy(statusMessage = null, authError = null, isError = false) }
    }

    fun unlockWithPin(pin: String): Boolean {
        return if (prefs.verifyPin(pin)) {
            _state.update { it.copy(isPinLocked = false) }
            true
        } else {
            false
        }
    }

    fun verifyPin(pin: String): Boolean = prefs.verifyPin(pin)

    fun setNewPin(pin: String) {
        prefs.setPin(pin)
        _state.update {
            it.copy(
                isPinEnabled = true,
                statusMessage = strings.pinEnabledToast,
                isError = false
            )
        }
    }

    fun disablePin() {
        prefs.clearPin()
        _state.update {
            it.copy(
                isPinEnabled = false,
                isPinLocked = false,
                statusMessage = strings.pinDisabledToast,
                isError = false
            )
        }
    }

    fun registerFirebase(
        name: String,
        email: String,
        mobile: String,
        username: String,
        password: String,
        optionalPin: String
    ) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null) }
            val result = repo.registerWithFirebase(name, email, mobile, username, password)
            result.onSuccess { profile ->
                if (FormatUtils.isValidPin(optionalPin)) {
                    prefs.setPin(optionalPin)
                }
                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoggedIn = true,
                        isPinEnabled = prefs.isPinEnabled(),
                        isPinLocked = false,
                        backendMode = BackendMode.FIREBASE,
                        currentUser = profile,
                        authError = null
                    )
                }
                attachFirebaseListeners(profile.uid)
            }.onFailure { err ->
                val msg = formatFirebaseError(err.message)
                _state.update { it.copy(isLoading = false, authError = msg) }
            }
        }
    }

    fun signInFirebase(email: String, password: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null) }
            val result = repo.signInWithFirebase(email, password)
            result.onSuccess { profile ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoggedIn = true,
                        isPinLocked = false,
                        backendMode = BackendMode.FIREBASE,
                        currentUser = profile,
                        authError = null
                    )
                }
                attachFirebaseListeners(profile.uid)
            }.onFailure { err ->
                val msg = formatFirebaseError(err.message)
                _state.update { it.copy(isLoading = false, authError = msg) }
            }
        }
    }

    fun enterDemoMode(
        name: String = "Imran Ansari",
        email: String = "imran@digicoin.app",
        mobile: String = "9876543210",
        username: String = "imran@digicoin",
        optionalPin: String = ""
    ) {
        if (FormatUtils.isValidPin(optionalPin)) {
            prefs.setPin(optionalPin)
        }
        val (user, txList) = repo.startDemoSession(name, email, mobile, username)
        val sorted = txList.sortedByDescending { it.timestamp }
        _state.update {
            it.copy(
                isLoggedIn = true,
                isPinEnabled = prefs.isPinEnabled(),
                isPinLocked = false,
                backendMode = BackendMode.DEMO,
                currentUser = user,
                transactions = sorted,
                analytics = FormatUtils.computeAnalytics(sorted),
                authError = null
            )
        }
    }

    fun logout() {
        userStreamJob?.cancel()
        txStreamJob?.cancel()
        repo.signOut()
        _state.update {
            WalletUiState(
                language = it.language,
                isPinEnabled = prefs.isPinEnabled(),
                backendMode = BackendMode.FIREBASE
            )
        }
    }

    private fun attachFirebaseListeners(uid: String) {
        userStreamJob?.cancel()
        txStreamJob?.cancel()

        userStreamJob = viewModelScope.launch {
            repo.observeFirebaseUser(uid).collect { profile ->
                if (profile != null) {
                    _state.update { it.copy(currentUser = profile) }
                }
            }
        }
        txStreamJob = viewModelScope.launch {
            repo.observeFirebaseTransactions(uid).collect { list ->
                _state.update {
                    it.copy(
                        transactions = list,
                        analytics = FormatUtils.computeAnalytics(list)
                    )
                }
            }
        }
    }

    fun selectTab(tab: DashboardTab) {
        _state.update { it.copy(activeTab = tab) }
    }

    fun selectQrSubTab(index: Int) {
        _state.update { it.copy(qrSubTab = index) }
    }

    fun openMyQr() {
        _state.update { it.copy(activeTab = DashboardTab.QR, qrSubTab = 1) }
    }

    fun selectTimeRange(range: TimeRange) {
        _state.update { it.copy(selectedTimeRange = range) }
    }

    fun updateHistoryFilter(filter: HistoryFilter) {
        _state.update { it.copy(historyFilter = filter) }
    }

    fun updateHistoryQuery(query: String) {
        _state.update { it.copy(historyQuery = query) }
    }

    fun openReceipt(tx: WalletTransaction?) {
        _state.update { it.copy(selectedReceipt = tx) }
    }

    fun onQrScanned(rawContent: String) {
        val parsed = FormatUtils.parseQrRecipient(rawContent)
        updateRecipientInput(parsed)
        _state.update {
            it.copy(
                activeTab = DashboardTab.TRANSFER,
                statusMessage = strings.qrDecodedToast,
                isError = false
            )
        }
    }

    fun updateRecipientInput(value: String) {
        _state.update { it.copy(recipientInput = value) }
        lookupJob?.cancel()
        val trimmed = value.trim()
        if (trimmed.length < 4) {
            _state.update {
                it.copy(
                    recipientLookupState = RecipientLookupState.IDLE,
                    resolvedRecipient = null
                )
            }
            return
        }
        val me = _state.value.currentUser
        if (me != null && (trimmed == me.uid || trimmed == me.mobile || trimmed.equals(me.username, true))) {
            _state.update {
                it.copy(
                    recipientLookupState = RecipientLookupState.SELF,
                    resolvedRecipient = null
                )
            }
            return
        }

        lookupJob = viewModelScope.launch {
            _state.update { it.copy(recipientLookupState = RecipientLookupState.SEARCHING) }
            delay(300)
            if (_state.value.backendMode == BackendMode.DEMO) {
                val match = repo.demoContacts().firstOrNull { c ->
                    c.uid.equals(trimmed, true) ||
                        c.mobile == trimmed ||
                        c.username.equals(trimmed, true) ||
                        c.name.contains(trimmed, true)
                } ?: UserProfile(
                    uid = "demo_ext_${trimmed.take(8)}",
                    name = if (trimmed.contains("@")) trimmed.substringBefore("@").replaceFirstChar { it.uppercase() } else trimmed,
                    username = if (trimmed.contains("@")) trimmed else "$trimmed@digicoin",
                    mobile = if (trimmed.all { it.isDigit() }) trimmed else ""
                )
                _state.update {
                    it.copy(
                        recipientLookupState = RecipientLookupState.FOUND,
                        resolvedRecipient = match
                    )
                }
            } else {
                val found = repo.findFirebaseRecipient(trimmed)
                if (found != null) {
                    if (me != null && found.uid == me.uid) {
                        _state.update {
                            it.copy(
                                recipientLookupState = RecipientLookupState.SELF,
                                resolvedRecipient = null
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                recipientLookupState = RecipientLookupState.FOUND,
                                resolvedRecipient = found
                            )
                        }
                    }
                } else {
                    _state.update {
                        it.copy(
                            recipientLookupState = RecipientLookupState.NOT_FOUND,
                            resolvedRecipient = null
                        )
                    }
                }
            }
        }
    }

    fun executeTrade(isBuy: Boolean, coins: Double) {
        val user = _state.value.currentUser ?: return
        val rate = _state.value.rateInr
        if (coins <= 0.0) {
            _state.update { it.copy(statusMessage = strings.invalidAmount, isError = true) }
            return
        }
        if (!isBuy && coins > user.balance) {
            _state.update { it.copy(statusMessage = strings.insufficientBalance, isError = true) }
            return
        }

        if (_state.value.backendMode == BackendMode.DEMO) {
            val newBal = if (isBuy) user.balance + coins else user.balance - coins
            val updatedUser = user.copy(balance = newBal)
            val tx = WalletTransaction(
                id = "tx_${System.currentTimeMillis()}",
                referenceId = FormatUtils.generateReferenceId(),
                senderId = if (isBuy) "SYSTEM_MARKET" else user.uid,
                senderName = if (isBuy) "Digital Coin Market" else user.name,
                receiverId = if (isBuy) user.uid else "SYSTEM_MARKET",
                receiverName = if (isBuy) user.name else "Digital Coin Market",
                amount = coins,
                rateInr = rate,
                inrAmount = coins * rate,
                type = if (isBuy) TxType.BUY else TxType.SELL,
                note = if (isBuy) "Simulated Buy Trade" else "Simulated Sell Trade",
                timestamp = System.currentTimeMillis()
            )
            val updatedTx = listOf(tx) + _state.value.transactions
            prefs.saveDemoUser(updatedUser)
            prefs.saveDemoTransactions(updatedTx)
            _state.update {
                it.copy(
                    currentUser = updatedUser,
                    transactions = updatedTx,
                    analytics = FormatUtils.computeAnalytics(updatedTx),
                    selectedReceipt = tx,
                    statusMessage = if (isBuy) strings.buySuccess else strings.sellSuccess,
                    isError = false
                )
            }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val res = repo.executeFirebaseTrade(user, isBuy, coins, rate)
            res.onSuccess { tx ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        selectedReceipt = tx,
                        statusMessage = if (isBuy) strings.buySuccess else strings.sellSuccess,
                        isError = false
                    )
                }
            }.onFailure { err ->
                val msg = if (err.message?.contains("INSUFFICIENT") == true) {
                    strings.insufficientBalance
                } else {
                    err.message ?: "Trade failed"
                }
                _state.update { it.copy(isLoading = false, statusMessage = msg, isError = true) }
            }
        }
    }

    fun executeTransfer(coins: Double, note: String) {
        val sender = _state.value.currentUser ?: return
        val recipient = _state.value.resolvedRecipient
        val rate = _state.value.rateInr

        if (coins <= 0.0) {
            _state.update { it.copy(statusMessage = strings.invalidAmount, isError = true) }
            return
        }
        if (coins > sender.balance) {
            _state.update { it.copy(statusMessage = strings.insufficientBalance, isError = true) }
            return
        }
        if (recipient == null) {
            _state.update { it.copy(statusMessage = strings.recipientNotFound, isError = true) }
            return
        }
        if (recipient.uid == sender.uid) {
            _state.update { it.copy(statusMessage = strings.cannotSendSelf, isError = true) }
            return
        }

        if (_state.value.backendMode == BackendMode.DEMO) {
            val updatedUser = sender.copy(balance = sender.balance - coins)
            val tx = WalletTransaction(
                id = "tx_${System.currentTimeMillis()}",
                referenceId = FormatUtils.generateReferenceId(),
                senderId = sender.uid,
                senderName = sender.name,
                receiverId = recipient.uid,
                receiverName = recipient.name,
                amount = coins,
                rateInr = rate,
                inrAmount = coins * rate,
                type = TxType.SENT,
                note = note.trim(),
                timestamp = System.currentTimeMillis()
            )
            val updatedTx = listOf(tx) + _state.value.transactions
            prefs.saveDemoUser(updatedUser)
            prefs.saveDemoTransactions(updatedTx)
            _state.update {
                it.copy(
                    currentUser = updatedUser,
                    transactions = updatedTx,
                    analytics = FormatUtils.computeAnalytics(updatedTx),
                    recipientInput = "",
                    recipientLookupState = RecipientLookupState.IDLE,
                    resolvedRecipient = null,
                    selectedReceipt = tx,
                    statusMessage = strings.transferSuccess,
                    isError = false
                )
            }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val res = repo.executeFirebaseTransfer(sender, recipient, coins, rate, note)
            res.onSuccess { tx ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        recipientInput = "",
                        recipientLookupState = RecipientLookupState.IDLE,
                        resolvedRecipient = null,
                        selectedReceipt = tx,
                        statusMessage = strings.transferSuccess,
                        isError = false
                    )
                }
            }.onFailure { err ->
                val msg = when {
                    err.message?.contains("INSUFFICIENT") == true -> strings.insufficientBalance
                    err.message?.contains("SELF_TRANSFER") == true -> strings.cannotSendSelf
                    else -> err.message ?: "Transfer failed"
                }
                _state.update { it.copy(isLoading = false, statusMessage = msg, isError = true) }
            }
        }
    }

    fun demoContacts(): List<UserProfile> = repo.demoContacts()

    private fun formatFirebaseError(raw: String?): String {
        val m = raw.orEmpty()
        return when {
            m.contains("CONFIGURATION_NOT_FOUND", true) ||
                m.contains("OPERATION_NOT_ALLOWED", true) ->
                strings.firebaseSetupHint
            else -> m.ifBlank { "Authentication failed" }
        }
    }
}
