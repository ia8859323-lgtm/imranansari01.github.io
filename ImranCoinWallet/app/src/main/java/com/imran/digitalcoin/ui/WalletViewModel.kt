package com.imran.digitalcoin.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.imran.digitalcoin.data.AppLanguage
import com.imran.digitalcoin.data.DashboardTab
import com.imran.digitalcoin.data.FormatUtils
import com.imran.digitalcoin.data.HistoryFilter
import com.imran.digitalcoin.data.ParsedQrResult
import com.imran.digitalcoin.data.PaymentConfig
import com.imran.digitalcoin.data.PreferencesManager
import com.imran.digitalcoin.data.QrMismatchKind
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
    IDLE, SEARCHING, FOUND, NOT_FOUND, SELF, MISMATCH, ERROR, WRONG_QR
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
    val recipientLookupError: String? = null,
    val selectedReceipt: WalletTransaction? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val authError: String? = null,
    val authNotice: String? = null,
    val dbWarning: String? = null,
    val lastEmail: String = "",
    val isRefreshingProfile: Boolean = false,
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
    private var hasReceivedUserSnapshot = false
    private var autoCreateAttemptedForUid: String? = null
    private var isAutoCreatingProfile = false
    private var lastSyncedDirectorySignature: String? = null

    val strings: WalletStrings get() = stringsFor(_state.value.language)

    init {
        val lang = prefs.getLanguage()
        val pinEnabled = prefs.isPinEnabled()
        val lastEmail = prefs.getLastEmail()

        _state.update {
            it.copy(
                language = lang,
                isPinEnabled = pinEnabled,
                lastEmail = lastEmail
            )
        }

        val fbUid = repo.currentFirebaseUid()
        if (fbUid != null) {
            val authEmail = repo.currentAuthEmail().orEmpty()
            val admin = authEmail.equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true)
            // Seed currentUser with actual Auth UID so UI never falls back to a hardcoded dummy user
            val initialProfile = UserProfile(
                uid = fbUid,
                email = FormatUtils.cleanEmail(authEmail)
            )
            _state.update {
                it.copy(
                    isLoggedIn = true,
                    isPinLocked = pinEnabled,
                    isAdmin = admin,
                    currentUser = initialProfile
                )
            }
            attachFirebaseListeners(fbUid, admin)
            verifyActiveAuthSession(fbUid)
        }
    }

    private fun verifyActiveAuthSession(uid: String) {
        viewModelScope.launch {
            val res = repo.reloadCurrentAuthUser()
            res.onSuccess { freshEmail ->
                if (freshEmail == null) {
                    // User was deleted or revoked in Firebase Console
                    logout()
                    val msg = if (_state.value.language == AppLanguage.HINDI) {
                        "आपका सेशन समाप्त हो गया है या अकाउंट हटाया गया है। कृपया फिर से लॉगिन करें।"
                    } else {
                        "Session expired or account removed. Please sign in again."
                    }
                    _state.update { it.copy(authError = msg) }
                } else {
                    prefs.setLastEmail(freshEmail)
                    _state.update { st ->
                        val admin = freshEmail.equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true)
                        val updatedUser = st.currentUser?.let { u ->
                            if (!u.email.equals(freshEmail, true)) u.copy(email = freshEmail) else u
                        }
                        st.copy(
                            lastEmail = freshEmail,
                            currentUser = updatedUser,
                            isAdmin = admin || st.isAdmin
                        )
                    }
                }
            }.onFailure { err ->
                val raw = err.message.orEmpty()
                if (raw.contains("USER_DISABLED", true) ||
                    raw.contains("USER_NOT_FOUND", true) ||
                    raw.contains("user-disabled", true) ||
                    raw.contains("no user record", true)
                ) {
                    logout()
                    _state.update { it.copy(authError = formatFirebaseError(raw)) }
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
        _state.update { it.copy(statusMessage = null, authError = null, authNotice = null, isError = false) }
    }

    fun clearAuthMessages() {
        _state.update { it.copy(authError = null, authNotice = null) }
    }

    fun sendPasswordReset(email: String) {
        val clean = FormatUtils.cleanEmail(email)
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, authError = null, authNotice = null) }
            val res = repo.sendPasswordResetEmail(clean)
            res.onSuccess {
                prefs.setLastEmail(clean)
                val msg = if (_state.value.language == AppLanguage.HINDI) {
                    "पासवर्ड सेट/रीसेट लिंक आपके ईमेल ($clean) पर भेज दिया गया है! Gmail इनबॉक्स या Spam फ़ोल्डर चेक करें।"
                } else {
                    "Password reset link sent to $clean! Check your inbox or Spam folder."
                }
                _state.update { it.copy(isLoading = false, authNotice = msg, lastEmail = clean) }
            }.onFailure { err ->
                val msg = formatFirebaseError(err.message)
                _state.update { it.copy(isLoading = false, authError = msg) }
            }
        }
    }

    fun sendPasswordResetForCurrentUser() {
        val email = repo.currentAuthEmail()?.takeIf { it.isNotBlank() }
            ?: _state.value.currentUser?.email.orEmpty()
        val clean = FormatUtils.cleanEmail(email)
        if (!FormatUtils.isValidEmail(clean)) {
            showMessage(strings.invalidEmail, isError = true)
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val res = repo.sendPasswordResetEmail(clean)
            res.onSuccess {
                val msg = if (_state.value.language == AppLanguage.HINDI) {
                    "पासवर्ड रीसेट लिंक ($clean) पर भेजा गया है! Gmail इनबॉक्स/Spam देखें।"
                } else {
                    "Password reset link sent to $clean!"
                }
                _state.update { it.copy(isLoading = false, statusMessage = msg, isError = false) }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        statusMessage = formatFirebaseError(err.message),
                        isError = true
                    )
                }
            }
        }
    }

    fun refreshProfile() {
        val uid = repo.currentFirebaseUid() ?: return
        viewModelScope.launch {
            _state.update { it.copy(isRefreshingProfile = true) }
            val res = repo.refreshUserProfile(uid)
            res.onSuccess { refreshed ->
                val admin = refreshed.email.equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true)
                prefs.setLastEmail(refreshed.email)
                _state.update {
                    it.copy(
                        isRefreshingProfile = false,
                        currentUser = refreshed,
                        isAdmin = admin,
                        lastEmail = refreshed.email,
                        dbWarning = null,
                        statusMessage = if (it.language == AppLanguage.HINDI) {
                            "✓ प्रोफ़ाइल और बैलेंस लाइव सिंक हो गए!"
                        } else {
                            "✓ Profile & balance synced!"
                        },
                        isError = false
                    )
                }
            }.onFailure { err ->
                val raw = err.message.orEmpty()
                if (raw.contains("USER_DISABLED", true) || raw.contains("no user record", true)) {
                    logout()
                    _state.update { it.copy(authError = formatFirebaseError(raw)) }
                } else {
                    _state.update {
                        it.copy(
                            isRefreshingProfile = false,
                            dbWarning = formatFirebaseError(raw),
                            statusMessage = formatFirebaseError(raw),
                            isError = true
                        )
                    }
                }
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
            _state.update { it.copy(isLoading = true, authError = null, authNotice = null) }
            val result = repo.registerWithFirebase(name, email, mobile, username, password)
            result.onSuccess { (profile, warning) ->
                if (FormatUtils.isValidPin(optionalPin)) {
                    prefs.setPin(optionalPin)
                }
                prefs.setLastEmail(profile.email)
                hasReceivedUserSnapshot = false
                autoCreateAttemptedForUid = null
                val admin = profile.email.equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true)
                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoggedIn = true,
                        isPinEnabled = prefs.isPinEnabled(),
                        isPinLocked = false,
                        currentUser = profile,
                        isAdmin = admin,
                        lastEmail = profile.email,
                        dbWarning = warning?.let { w -> formatFirebaseError(w) },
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
            _state.update { it.copy(isLoading = true, authError = null, authNotice = null) }
            val result = repo.signInWithFirebase(email, password)
            result.onSuccess { (profile, warning) ->
                prefs.setLastEmail(profile.email)
                hasReceivedUserSnapshot = false
                autoCreateAttemptedForUid = null
                val admin = profile.email.equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true) ||
                    repo.currentAuthEmail().equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true)
                _state.update {
                    it.copy(
                        isLoading = false,
                        isLoggedIn = true,
                        isPinLocked = false,
                        currentUser = profile,
                        isAdmin = admin,
                        lastEmail = profile.email,
                        dbWarning = warning?.let { w -> formatFirebaseError(w) },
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
        lookupJob?.cancel()
        hasReceivedUserSnapshot = false
        autoCreateAttemptedForUid = null
        isAutoCreatingProfile = false
        lastSyncedDirectorySignature = null
        repo.signOut()
        val keepEmail = prefs.getLastEmail()
        _state.update {
            WalletUiState(
                language = it.language,
                isPinEnabled = prefs.isPinEnabled(),
                lastEmail = keepEmail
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
            val friendly = formatFirebaseError(err)
            _state.update { it.copy(dbWarning = friendly) }
        }

        userStreamJob = viewModelScope.launch {
            repo.observeFirebaseUser(uid, onError = reportDbError).collect { profile ->
                if (profile != null) {
                    autoCreateAttemptedForUid = null
                    val prev = _state.value.currentUser
                    val admin = profile.email.equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true) ||
                        repo.currentAuthEmail().equals(PaymentConfig.ADMIN_EMAIL, ignoreCase = true)
                    val wasAdmin = _state.value.isAdmin
                    val changedByAdmin = hasReceivedUserSnapshot && prev != null && (
                        prev.name != profile.name ||
                            prev.mobile != profile.mobile ||
                            prev.username != profile.username ||
                            prev.email != profile.email ||
                            prev.isBlocked != profile.isBlocked ||
                            kotlin.math.abs(prev.balance - profile.balance) > 0.0001
                        )
                    hasReceivedUserSnapshot = true
                    val dirSig = "${profile.uid}|${profile.name.trim()}|${profile.username.trim().lowercase()}|${FormatUtils.normalizeMobile(profile.mobile)}"
                    if (dirSig != lastSyncedDirectorySignature) {
                        lastSyncedDirectorySignature = dirSig
                        viewModelScope.launch {
                            repo.syncDirectoryEntry(profile)
                        }
                    }
                    val updateToast = if (changedByAdmin) {
                        if (_state.value.language == AppLanguage.HINDI) {
                            "🔄 खाता विवरण/बैलेंस अपडेट हो गया!"
                        } else {
                            "🔄 Account details/balance updated!"
                        }
                    } else {
                        null
                    }
                    _state.update {
                        it.copy(
                            currentUser = profile,
                            isAdmin = admin,
                            dbWarning = null,
                            statusMessage = updateToast ?: it.statusMessage,
                            isError = if (updateToast != null) false else it.isError
                        )
                    }
                    if (admin && !wasAdmin) {
                        attachAdminListener()
                    }
                } else if (!isAutoCreatingProfile && autoCreateAttemptedForUid != uid) {
                    // /users/{uid} node is missing (e.g., deleted in Firebase Console or signup write failed) -> auto-recreate it
                    isAutoCreatingProfile = true
                    autoCreateAttemptedForUid = uid
                    val res = repo.ensureUserProfileInRtdb(uid, _state.value.currentUser)
                    res.onSuccess { created ->
                        _state.update {
                            it.copy(
                                currentUser = created,
                                dbWarning = null,
                                statusMessage = if (it.language == AppLanguage.HINDI) {
                                    "✓ आपका खाता Firebase और Admin पैनल में सिंक हो गया!"
                                } else {
                                    "✓ Account synced to Firebase & Admin panel!"
                                },
                                isError = false
                            )
                        }
                    }.onFailure { err ->
                        _state.update { it.copy(dbWarning = formatFirebaseError(err.message)) }
                    }
                    isAutoCreatingProfile = false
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

    private fun isSelfUser(me: UserProfile?, uid: String, username: String, mobile: String): Boolean {
        if (me == null) return false
        val normMyMobile = FormatUtils.normalizeMobile(me.mobile)
        val normOtherMobile = FormatUtils.normalizeMobile(mobile)
        return (uid.isNotBlank() && uid == me.uid) ||
            (normMyMobile.isNotEmpty() && normOtherMobile.isNotEmpty() && normOtherMobile == normMyMobile) ||
            (username.isNotBlank() && me.username.isNotBlank() && username.equals(me.username, ignoreCase = true))
    }

    private fun applyLookupOutcome(outcome: WalletRepository.RecipientLookupOutcome, displayHint: String = "") {
        val me = _state.value.currentUser
        when (outcome) {
            is WalletRepository.RecipientLookupOutcome.Found -> {
                val found = outcome.profile
                if (me != null && found.uid == me.uid) {
                    _state.update {
                        it.copy(
                            recipientLookupState = RecipientLookupState.SELF,
                            resolvedRecipient = null,
                            recipientLookupError = null
                        )
                    }
                } else {
                    val betterLabel = found.username.ifBlank { displayHint.ifBlank { found.uid } }
                    _state.update { st ->
                        st.copy(
                            recipientInput = if (st.recipientInput.isBlank()) betterLabel else st.recipientInput,
                            recipientLookupState = RecipientLookupState.FOUND,
                            resolvedRecipient = found,
                            recipientLookupError = null
                        )
                    }
                }
            }
            WalletRepository.RecipientLookupOutcome.NotFound -> {
                _state.update {
                    it.copy(
                        recipientLookupState = RecipientLookupState.NOT_FOUND,
                        resolvedRecipient = null,
                        recipientLookupError = null
                    )
                }
            }
            is WalletRepository.RecipientLookupOutcome.UidMismatch -> {
                _state.update {
                    it.copy(
                        recipientLookupState = RecipientLookupState.MISMATCH,
                        resolvedRecipient = null,
                        recipientLookupError = strings.recipientUidMismatch
                    )
                }
            }
            is WalletRepository.RecipientLookupOutcome.LookupError -> {
                val msg = if (outcome.message.contains("permission denied", ignoreCase = true)) {
                    formatFirebaseError(outcome.message)
                } else {
                    strings.recipientLookupFailed
                }
                _state.update {
                    it.copy(
                        recipientLookupState = RecipientLookupState.ERROR,
                        resolvedRecipient = null,
                        recipientLookupError = msg
                    )
                }
            }
        }
    }

    fun onQrScanned(rawContent: String) {
        when (val parsed = FormatUtils.parseQrScan(rawContent)) {
            is ParsedQrResult.WrongQrType -> {
                val msg = if (parsed.kind == QrMismatchKind.UPI_QR) {
                    strings.qrUpiWrongType
                } else {
                    strings.qrInvalidToast
                }
                _state.update {
                    it.copy(
                        statusMessage = msg,
                        isError = true
                    )
                }
            }
            is ParsedQrResult.Plain -> {
                _state.update {
                    it.copy(
                        activeTab = DashboardTab.TRANSFER,
                        statusMessage = strings.qrDecodedToast,
                        isError = false
                    )
                }
                updateRecipientInput(parsed.query)
            }
            is ParsedQrResult.DigiCoin -> {
                startQrLookup(parsed, showToast = true)
            }
        }
    }

    private fun startQrLookup(qr: ParsedQrResult.DigiCoin, showToast: Boolean) {
        lookupJob?.cancel()
        val displayValue = qr.username
            .ifBlank { qr.mobile }
            .ifBlank { qr.uid }
        val me = _state.value.currentUser

        if (isSelfUser(me, qr.uid, qr.username, qr.mobile)) {
            _state.update {
                it.copy(
                    activeTab = DashboardTab.TRANSFER,
                    recipientInput = displayValue,
                    recipientLookupState = RecipientLookupState.SELF,
                    resolvedRecipient = null,
                    recipientLookupError = null,
                    statusMessage = strings.cannotSendSelf,
                    isError = true
                )
            }
            return
        }

        _state.update {
            it.copy(
                activeTab = DashboardTab.TRANSFER,
                recipientInput = displayValue,
                recipientLookupState = RecipientLookupState.SEARCHING,
                resolvedRecipient = null,
                recipientLookupError = null,
                statusMessage = if (showToast) strings.qrDecodedToast else it.statusMessage,
                isError = if (showToast) false else it.isError
            )
        }
        lookupJob = viewModelScope.launch {
            val outcome = repo.findFirebaseRecipientByQr(qr)
            applyLookupOutcome(outcome, displayHint = displayValue)
        }
    }

    fun updateRecipientInput(value: String) {
        lookupJob?.cancel()
        val trimmed = value.trim()

        // If user pastes a DigiCoin or UPI QR URI directly into the input box, parse it properly
        if (trimmed.startsWith("digicoin://", ignoreCase = true)) {
            when (val parsed = FormatUtils.parseQrScan(trimmed)) {
                is ParsedQrResult.DigiCoin -> {
                    startQrLookup(parsed, showToast = false)
                    return
                }
                else -> {
                    _state.update {
                        it.copy(
                            recipientInput = value,
                            recipientLookupState = RecipientLookupState.WRONG_QR,
                            resolvedRecipient = null,
                            recipientLookupError = strings.qrInvalidToast
                        )
                    }
                    return
                }
            }
        }
        if (trimmed.startsWith("upi://", ignoreCase = true)) {
            _state.update {
                it.copy(
                    recipientInput = value,
                    recipientLookupState = RecipientLookupState.WRONG_QR,
                    resolvedRecipient = null,
                    recipientLookupError = strings.qrUpiWrongType
                )
            }
            return
        }

        // Always clear any previously resolved user immediately so stale data can never linger
        _state.update {
            it.copy(
                recipientInput = value,
                resolvedRecipient = null,
                recipientLookupError = null
            )
        }
        if (trimmed.length < 4) {
            _state.update { it.copy(recipientLookupState = RecipientLookupState.IDLE) }
            return
        }
        val me = _state.value.currentUser
        if (isSelfUser(me, trimmed, trimmed, trimmed)) {
            _state.update { it.copy(recipientLookupState = RecipientLookupState.SELF) }
            return
        }

        lookupJob = viewModelScope.launch {
            _state.update { it.copy(recipientLookupState = RecipientLookupState.SEARCHING) }
            delay(300)
            val outcome = repo.findFirebaseRecipientDetailed(trimmed)
            applyLookupOutcome(outcome, displayHint = trimmed)
        }
    }

    fun submitBuyRequest(coins: Double, utrNumber: String, referenceId: String) {
        val user = _state.value.currentUser ?: return
        val rate = _state.value.rateInr
        if (user.isBlocked) {
            _state.update { it.copy(statusMessage = formatFirebaseError("USER_BLOCKED"), isError = true) }
            return
        }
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
                    err.message?.contains("USER_BLOCKED") == true -> formatFirebaseError("USER_BLOCKED")
                    err.message?.contains("INVALID_UTR") == true -> strings.invalidUtr
                    err.message?.contains("INVALID_AMOUNT") == true -> strings.invalidAmount
                    else -> formatFirebaseError(err.message)
                }
                _state.update { it.copy(isLoading = false, statusMessage = msg, isError = true) }
            }
        }
    }

    fun submitSellRequest(coins: Double, userUpiId: String) {
        val user = _state.value.currentUser ?: return
        val rate = _state.value.rateInr
        if (user.isBlocked) {
            _state.update { it.copy(statusMessage = formatFirebaseError("USER_BLOCKED"), isError = true) }
            return
        }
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
                    err.message?.contains("USER_BLOCKED") == true -> formatFirebaseError("USER_BLOCKED")
                    err.message?.contains("INSUFFICIENT") == true -> strings.insufficientBalance
                    err.message?.contains("INVALID_UPI") == true -> strings.invalidUpiId
                    err.message?.contains("INVALID_AMOUNT") == true -> strings.invalidAmount
                    else -> formatFirebaseError(err.message)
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
                    else -> formatFirebaseError(err.message)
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
                    formatFirebaseError(err.message)
                }
                _state.update { it.copy(isLoading = false, statusMessage = msg, isError = true) }
            }
        }
    }

    fun executeTransfer(coins: Double, note: String) {
        val sender = _state.value.currentUser ?: return
        val recipient = _state.value.resolvedRecipient
        val rate = _state.value.rateInr

        if (sender.isBlocked) {
            _state.update { it.copy(statusMessage = formatFirebaseError("USER_BLOCKED"), isError = true) }
            return
        }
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
                        recipientLookupError = null,
                        selectedReceipt = tx,
                        statusMessage = strings.transferSuccess,
                        isError = false
                    )
                }
            }.onFailure { err ->
                val msg = when {
                    err.message?.contains("USER_BLOCKED") == true -> formatFirebaseError("USER_BLOCKED")
                    err.message?.contains("INSUFFICIENT") == true -> strings.insufficientBalance
                    err.message?.contains("SELF_TRANSFER") == true -> strings.cannotSendSelf
                    err.message?.contains("INVALID_AMOUNT") == true -> strings.invalidAmount
                    err.message?.contains("INVALID_RECIPIENT") == true -> strings.recipientNotFound
                    else -> formatFirebaseError(err.message)
                }
                _state.update { it.copy(isLoading = false, statusMessage = msg, isError = true) }
            }
        }
    }

    private fun formatFirebaseError(raw: String?): String {
        val m = raw.orEmpty()
        val isHi = _state.value.language == AppLanguage.HINDI
        return when {
            m.contains("INVALID_APP_ID", true) ->
                if (isHi) {
                    "Firebase App ID कॉन्फ़िगरेशन एरर (INVALID_APP_ID)। कृपया नया v2.0 ऐप इस्तेमाल करें।"
                } else {
                    "Firebase App ID configuration error (INVALID_APP_ID). Please use v2.0 app."
                }
            m.contains("CONFIGURATION_NOT_FOUND", true) ||
                m.contains("OPERATION_NOT_ALLOWED", true) ->
                strings.firebaseSetupHint
            m.contains("permission denied", true) ->
                if (isHi) {
                    "Firebase Database रूल एरर (Permission Denied)। Firebase Console → Realtime Database → Rules में लेटेस्ट database.rules.json पब्लिश करें।"
                } else {
                    "Firebase Database Permission Denied. Publish the latest database.rules.json in Firebase Console."
                }
            m.contains("incorrect, malformed", true) ||
                m.contains("INVALID_LOGIN_CREDENTIALS", true) ||
                m.contains("INVALID_PASSWORD", true) ||
                m.contains("EMAIL_NOT_FOUND", true) ||
                m.contains("USER_NOT_FOUND", true) ||
                m.contains("no user record", true) ->
                if (isHi) {
                    "ईमेल या पासवर्ड गलत है! Gmail पासवर्ड नहीं, अपना Firebase पासवर्ड डालें। पासवर्ड भूल गए हों तो नीचे 'पासवर्ड भूल गए / नया सेट करें' दबाएँ।"
                } else {
                    "Incorrect email or password! Use your Firebase password (not Gmail password), or tap 'Forgot / Set Password'."
                }
            m.contains("EMAIL_ALREADY_IN_USE", true) ||
                m.contains("already in use", true) ->
                if (isHi) {
                    "यह ईमेल पहले से रजिस्टर्ड है! 'लॉगिन' टैब में जाकर लॉगिन करें या पासवर्ड रीसेट करें।"
                } else {
                    "This email is already registered! Switch to Sign In or reset your password."
                }
            m.contains("USER_DISABLED", true) || m.contains("user-disabled", true) ->
                if (isHi) "यह अकाउंट एडमिन द्वारा बंद (disabled) किया गया है।" else "This account has been disabled."
            m.contains("USER_BLOCKED", true) ->
                if (isHi) "आपका अकाउंट एडमिन द्वारा ब्लॉक किया गया है। Buy/Sell/Transfer बंद है।" else "Your account has been blocked by Admin. Buy/Sell/Transfer is disabled."
            m.contains("WEAK_PASSWORD", true) ->
                strings.passwordTooShort
            m.contains("INVALID_EMAIL", true) || m.contains("badly formatted", true) ->
                strings.invalidEmail
            m.contains("TOO_MANY_REQUESTS", true) ->
                if (isHi) "बहुत बार गलत प्रयास हुए। कृपया थोड़ी देर बाद कोशिश करें या पासवर्ड रीसेट करें।" else "Too many attempts. Try again later or reset password."
            m.contains("network", true) ->
                if (isHi) "इंटरनेट कनेक्शन चेक करें और दोबारा कोशिश करें।" else "Check your internet connection and try again."
            else -> m.ifBlank { if (isHi) "अनुरोध विफल हुआ।" else "Request failed" }
        }
    }
}
