package com.imran.digitalcoin.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.imran.digitalcoin.data.AppLanguage
import com.imran.digitalcoin.data.DashboardTab
import com.imran.digitalcoin.data.FormatUtils
import com.imran.digitalcoin.data.HistoryFilter
import com.imran.digitalcoin.data.PaymentConfig
import com.imran.digitalcoin.data.PreferencesManager
import com.imran.digitalcoin.data.TimeRange
import com.imran.digitalcoin.data.TradeRequest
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
    val isLoading: Boolean = false,
    val currentUser: UserProfile? = null,
    val isAdmin: Boolean = false,
    val rateInr: Double = FormatUtils.DEFAULT_RATE_INR,
    val transactions: List<WalletTransaction> = emptyList(),
    val myTradeRequests: List<TradeRequest> = emptyList(),
    val adminTradeRequests: List<TradeRequest> = emptyList(),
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
    val authNotice: String? = null,
    val qrSubTab: Int = 0
)

class WalletViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PreferencesManager(application)
    private val repo = WalletRepository()

    private val _state = MutableStateFlow(WalletUiState())
    val state: StateFlow<WalletUiState> = _state.asStateFlow()

    private var userStreamJob: Job? = null
    private var txStreamJob: Job? = null
    private var myReqStreamJob: Job? = null
    private var adminReqStreamJob: Job? = null
    private var lookupJob: Job? = null

    val strings: WalletStrings get() = stringsFor(_state.value.language)

    init {
        val lang = prefs.getLanguage()
        val pinEnabled = prefs.isPinEnabled()

        _state.update {
            it.copy(
                language = lang,
                isPinEnabled = pinEnabled
            )
        }

        val fbUid = repo.currentFirebaseUid()
        if (fbUid != null) {
            _state.update {
                it.copy(
                    isLoggedIn = true,
                    isPinLocked = pinEnabled
                )
            }
            attachFirebaseListeners(fbUid)
        }
    }

    fun toggleLanguage() {
        val next = if (_state.value.language == AppLanguage.HINDI) AppLanguage.ENGLISH else AppLanguage.HINDI
        prefs.setLanguage(next)
        _state.update { it.copy(language = next) }
    }

    fun clearMessage() {
        _state.update { it.copy(statusMessage = null, authError = null, authNotice = null, isError = false) }
    }

    fun sendPasswordReset(email: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null, authNotice = null) }
            val res = repo.sendPasswordResetEmail(email)
            res.onSuccess {
                val msg = if (_state.value.language == AppLanguage.HINDI) {
                    "पासवर्ड सेट/रीसेट लिंक आपके ईमेल ($email) पर भेज दिया गया है! अपना Gmail इनबॉक्स या Spam चेक करें।"
                } else {
                    "Password reset link sent to $email! Check your inbox or Spam folder."
                }
                _state.update { it.copy(isLoading = false, authNotice = msg) }
            }.onFailure { err ->
                val msg = formatFirebaseError(err.message)
                _state.update { it.copy(isLoading = false, authError = msg) }
            }
        }
    }

    fun showMessage(msg: String, isError: Boolean = false) {
        _state.update { it.copy(statusMessage = msg, isError = isError) }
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
                val admin = profile.email.equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true)
                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoggedIn = true,
                        isPinEnabled = prefs.isPinEnabled(),
                        isPinLocked = false,
                        currentUser = profile,
                        isAdmin = admin,
                        authError = null
                    )
                }
                attachFirebaseListeners(profile.uid, admin)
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
                val admin = profile.email.equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true)
                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoggedIn = true,
                        isPinLocked = false,
                        currentUser = profile,
                        isAdmin = admin,
                        authError = null
                    )
                }
                attachFirebaseListeners(profile.uid, admin)
            }.onFailure { err ->
                val msg = formatFirebaseError(err.message)
                _state.update { it.copy(isLoading = false, authError = msg) }
            }
        }
    }

    fun logout() {
        userStreamJob?.cancel()
        txStreamJob?.cancel()
        myReqStreamJob?.cancel()
        adminReqStreamJob?.cancel()
        repo.signOut()
        _state.update {
            WalletUiState(
                language = it.language,
                isPinEnabled = prefs.isPinEnabled()
            )
        }
    }

    private fun attachFirebaseListeners(uid: String, knownAdmin: Boolean? = null) {
        userStreamJob?.cancel()
        txStreamJob?.cancel()
        myReqStreamJob?.cancel()
        adminReqStreamJob?.cancel()

        if (knownAdmin == true) {
            attachAdminListener()
        }

        val reportDbError: (String) -> Unit = { err ->
            _state.update { it.copy(statusMessage = "Firebase: $err", isError = true) }
        }

        userStreamJob = viewModelScope.launch {
            repo.observeFirebaseUser(uid, onError = reportDbError).collect { profile ->
                if (profile != null) {
                    val admin = profile.email.equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true)
                    val wasAdmin = _state.value.isAdmin
                    _state.update { it.copy(currentUser = profile, isAdmin = admin) }
                    if (admin && !wasAdmin) {
                        attachAdminListener()
                    }
                }
            }
        }
        txStreamJob = viewModelScope.launch {
            repo.observeFirebaseTransactions(uid, onError = reportDbError).collect { list ->
                _state.update {
                    it.copy(
                        transactions = list,
                        analytics = FormatUtils.computeAnalytics(list)
                    )
                }
            }
        }
        myReqStreamJob = viewModelScope.launch {
            repo.observeUserTradeRequests(uid, onError = reportDbError).collect { requests ->
                _state.update { it.copy(myTradeRequests = requests) }
            }
        }
    }

    private fun attachAdminListener() {
        adminReqStreamJob?.cancel()
        adminReqStreamJob = viewModelScope.launch {
            repo.observeAllTradeRequests().collect { list ->
                _state.update { it.copy(adminTradeRequests = list) }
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

    fun submitBuyRequest(coins: Double, utrNumber: String, referenceId: String) {
        val user = _state.value.currentUser ?: return
        val rate = _state.value.rateInr
        if (coins <= 0.0) {
            _state.update { it.copy(statusMessage = strings.invalidAmount, isError = true) }
            return
        }
        if (!FormatUtils.isValidUtr(utrNumber)) {
            _state.update { it.copy(statusMessage = strings.invalidUtr, isError = true) }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val res = repo.submitBuyRequest(user, coins, rate, utrNumber, referenceId)
            res.onSuccess {
                _state.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = strings.buyRequestSubmitted,
                        isError = false
                    )
                }
            }.onFailure { err ->
                val msg = when {
                    err.message?.contains("INVALID_UTR") == true -> strings.invalidUtr
                    err.message?.contains("INVALID_AMOUNT") == true -> strings.invalidAmount
                    else -> err.message ?: "Request failed"
                }
                _state.update { it.copy(isLoading = false, statusMessage = msg, isError = true) }
            }
        }
    }

    fun submitSellRequest(coins: Double, userUpiId: String) {
        val user = _state.value.currentUser ?: return
        val rate = _state.value.rateInr
        if (coins <= 0.0) {
            _state.update { it.copy(statusMessage = strings.invalidAmount, isError = true) }
            return
        }
        if (coins > user.balance) {
            _state.update { it.copy(statusMessage = strings.insufficientBalance, isError = true) }
            return
        }
        if (!FormatUtils.isValidUpiId(userUpiId)) {
            _state.update { it.copy(statusMessage = strings.invalidUpiId, isError = true) }
            return
        }

        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val res = repo.submitSellRequest(user, coins, rate, userUpiId)
            res.onSuccess {
                _state.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = strings.sellRequestSubmitted,
                        isError = false
                    )
                }
            }.onFailure { err ->
                val msg = when {
                    err.message?.contains("INSUFFICIENT") == true -> strings.insufficientBalance
                    err.message?.contains("INVALID_UPI") == true -> strings.invalidUpiId
                    err.message?.contains("INVALID_AMOUNT") == true -> strings.invalidAmount
                    else -> err.message ?: "Request failed"
                }
                _state.update { it.copy(isLoading = false, statusMessage = msg, isError = true) }
            }
        }
    }

    fun approveRequest(request: TradeRequest) {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val res = repo.approveTradeRequest(request)
            res.onSuccess {
                _state.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = strings.requestApprovedMsg,
                        isError = false
                    )
                }
            }.onFailure { err ->
                val msg = when {
                    err.message?.contains("ALREADY_PROCESSED") == true -> strings.alreadyProcessedMsg
                    err.message?.contains("INSUFFICIENT") == true -> strings.insufficientBalance
                    else -> err.message ?: "Approval failed"
                }
                _state.update { it.copy(isLoading = false, statusMessage = msg, isError = true) }
            }
        }
    }

    fun rejectRequest(request: TradeRequest) {
        if (!_state.value.isAdmin) return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val res = repo.rejectTradeRequest(request)
            res.onSuccess {
                _state.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = strings.requestRejectedMsg,
                        isError = false
                    )
                }
            }.onFailure { err ->
                val msg = if (err.message?.contains("ALREADY_PROCESSED") == true) {
                    strings.alreadyProcessedMsg
                } else {
                    err.message ?: "Rejection failed"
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

    private fun formatFirebaseError(raw: String?): String {
        val m = raw.orEmpty()
        val isHi = _state.value.language == AppLanguage.HINDI
        return when {
            m.contains("CONFIGURATION_NOT_FOUND", true) ||
                m.contains("OPERATION_NOT_ALLOWED", true) ->
                strings.firebaseSetupHint
            m.contains("incorrect, malformed", true) ||
                m.contains("INVALID_LOGIN_CREDENTIALS", true) ||
                m.contains("INVALID_PASSWORD", true) ||
                m.contains("EMAIL_NOT_FOUND", true) ||
                m.contains("USER_NOT_FOUND", true) ->
                if (isHi) {
                    "ईमेल या पासवर्ड गलत है, या यह अकाउंट Email/Password से नहीं बना है। नीचे 'पासवर्ड भूल गए / नया सेट करें' दबाएँ या 'नया खाता' बनाएँ।"
                } else {
                    "Incorrect email or password, or account not linked with Email/Password. Tap 'Forgot / Set Password' or create a new account."
                }
            m.contains("EMAIL_ALREADY_IN_USE", true) ||
                m.contains("already in use", true) ->
                if (isHi) {
                    "यह ईमेल पहले से रजिस्टर्ड है! 'लॉगिन' टैब में जाकर लॉगिन करें या पासवर्ड रीसेट करें।"
                } else {
                    "This email is already registered! Switch to Sign In or reset your password."
                }
            m.contains("USER_DISABLED", true) ->
                if (isHi) "यह अकाउंट एडमिन द्वारा बंद (disabled) किया गया है।" else "This account has been disabled."
            m.contains("USER_BLOCKED", true) ->
                if (isHi) "आपका अकाउंट एडमिन द्वारा ब्लॉक किया गया है।" else "Your account has been blocked by Admin."
            m.contains("WEAK_PASSWORD", true) ->
                strings.passwordTooShort
            m.contains("INVALID_EMAIL", true) || m.contains("badly formatted", true) ->
                strings.invalidEmail
            m.contains("TOO_MANY_REQUESTS", true) ->
                if (isHi) "बहुत बार गलत प्रयास हुए। कृपया थोड़ी देर बाद कोशिश करें या पासवर्ड रीसेट करें।" else "Too many attempts. Try again later or reset password."
            m.contains("network", true) ->
                if (isHi) "इंटरनेट कनेक्शन चेक करें और दोबारा कोशिश करें।" else "Check your internet connection and try again."
            else -> m.ifBlank { if (isHi) "लॉगिन विफल हुआ।" else "Authentication failed" }
        }
    }
}
