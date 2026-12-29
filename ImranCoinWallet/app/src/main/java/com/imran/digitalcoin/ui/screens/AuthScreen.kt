package com.imran.digitalcoin.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.digitalcoin.BuildConfig
import com.imran.digitalcoin.data.AppLanguage
import com.imran.digitalcoin.data.FormatUtils
import com.imran.digitalcoin.ui.components.DarkInputField
import com.imran.digitalcoin.ui.components.GoldButton
import com.imran.digitalcoin.ui.components.LanguageTogglePill
import com.imran.digitalcoin.ui.components.StatusPill
import com.imran.digitalcoin.ui.components.WalletCard
import com.imran.digitalcoin.ui.i18n.WalletStrings
import com.imran.digitalcoin.ui.theme.Amber400
import com.imran.digitalcoin.ui.theme.Amber500
import com.imran.digitalcoin.ui.theme.Emerald400
import com.imran.digitalcoin.ui.theme.Emerald600
import com.imran.digitalcoin.ui.theme.Rose400
import com.imran.digitalcoin.ui.theme.Slate300
import com.imran.digitalcoin.ui.theme.Slate400
import com.imran.digitalcoin.ui.theme.Slate700
import com.imran.digitalcoin.ui.theme.Slate800
import com.imran.digitalcoin.ui.theme.Slate900
import com.imran.digitalcoin.ui.theme.Slate950

@Composable
fun AuthScreen(
    strings: WalletStrings,
    language: AppLanguage,
    isLoading: Boolean,
    authError: String?,
    authNotice: String?,
    lastEmail: String = "",
    onClearAuthMessages: () -> Unit = {},
    onToggleLanguage: () -> Unit,
    onRegisterFirebase: (name: String, email: String, mobile: String, username: String, password: String, pin: String) -> Unit,
    onSignInFirebase: (email: String, password: String) -> Unit,
    onResetPassword: (email: String) -> Unit
) {
    val isHi = language == AppLanguage.HINDI
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Sign In (default), 1 = New Account
    var regStep by remember { mutableIntStateOf(1) } // 1 = Mobile, 2 = Profile

    var mobile by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var signInEmail by remember { mutableStateOf(lastEmail) }
    var signInPassword by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    var showResetDialog by remember { mutableStateOf(false) }
    var resetEmailInput by remember { mutableStateOf("") }
    var resetDialogError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(lastEmail) {
        if (signInEmail.isBlank() && lastEmail.isNotBlank()) {
            signInEmail = lastEmail
        }
    }

    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate900)
            .verticalScroll(scroll)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top bar with version + Firebase Live badge + Language Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(label = "v${BuildConfig.VERSION_NAME} • cardpay-50c00", isLive = true)
            LanguageTogglePill(language = language, onClick = onToggleLanguage)
        }

        Spacer(modifier = Modifier.height(24.dp))

        WalletCard(borderColor = Slate700) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Amber500.copy(alpha = 0.12f))
                        .border(1.5.dp, Amber500.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MonetizationOn,
                        contentDescription = null,
                        tint = Amber400,
                        modifier = Modifier.size(40.dp)
                    )
                }

                Text(
                    text = strings.appTitle,
                    color = Amber400,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = strings.appSubtitle,
                    color = Slate400,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )

                // Sign In (default) vs New Account Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Slate900)
                        .border(1.dp, Slate700, RoundedCornerShape(12.dp))
                        .padding(4.dp)
                ) {
                    listOf(strings.tabSignIn, strings.tabNewAccount).forEachIndexed { idx, label ->
                        val active = modeTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) Amber500 else Color.Transparent)
                                .clickable {
                                    modeTab = idx
                                    localError = null
                                    onClearAuthMessages()
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Slate950 else Slate400,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                if (modeTab == 0) {
                    // Returning User Sign In (Default)
                    DarkInputField(
                        value = signInEmail,
                        onValueChange = { signInEmail = it.replace(" ", "") },
                        label = strings.emailLabel,
                        placeholder = "example@gmail.com",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    DarkInputField(
                        value = signInPassword,
                        onValueChange = { signInPassword = it },
                        label = strings.passwordLabel,
                        placeholder = strings.passwordHint,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingContent = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = null,
                                    tint = Slate400
                                )
                            }
                        }
                    )
                    Text(
                        text = if (isHi) {
                            "ध्यान दें: अपना Gmail पासवर्ड नहीं, Firebase का पासवर्ड डालें।"
                        } else {
                            "Note: Enter your Firebase password (not your Gmail password)."
                        },
                        color = Slate400,
                        fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    GoldButton(
                        text = if (isLoading) "..." else strings.signInBtn,
                        enabled = !isLoading,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val cleanEmail = FormatUtils.cleanEmail(signInEmail)
                            signInEmail = cleanEmail
                            when {
                                !FormatUtils.isValidEmail(cleanEmail) -> localError = strings.invalidEmail
                                signInPassword.length < 6 -> localError = strings.passwordTooShort
                                else -> {
                                    localError = null
                                    onSignInFirebase(cleanEmail, signInPassword)
                                }
                            }
                        }
                    )
                    TextButton(
                        enabled = !isLoading,
                        onClick = {
                            resetEmailInput = FormatUtils.cleanEmail(signInEmail)
                            resetDialogError = null
                            showResetDialog = true
                        }
                    ) {
                        Text(
                            text = if (isHi) {
                                "पासवर्ड भूल गए / नया पासवर्ड सेट करें?"
                            } else {
                                "Forgot Password / Set New Password?"
                            },
                            color = Amber400,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    if (regStep == 1) {
                        // Step 1: Mobile number
                        DarkInputField(
                            value = mobile,
                            onValueChange = { if (it.length <= 10 && it.all(Char::isDigit)) mobile = it },
                            label = strings.mobileLabel,
                            placeholder = "9876543210",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            leadingContent = {
                                Text(
                                    text = "+91",
                                    color = Slate400,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            }
                        )
                        GoldButton(
                            text = strings.continueBtn,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (FormatUtils.isValidMobile(mobile)) {
                                    localError = null
                                    if (username.isBlank()) username = "user${mobile.takeLast(4)}@digicoin"
                                    regStep = 2
                                } else {
                                    localError = strings.invalidMobile
                                }
                            }
                        )
                    } else {
                        // Step 2: Profile details + Password + Optional 4-digit PIN
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Slate900,
                            border = BorderStroke(1.dp, Slate700)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${strings.phonePrefixLabel} +91 $mobile",
                                    color = Amber400,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.clickable { regStep = 1 },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.ArrowBack,
                                        contentDescription = null,
                                        tint = Slate300,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.backBtn, color = Slate300, fontSize = 12.sp)
                                }
                            }
                        }

                        DarkInputField(
                            value = name,
                            onValueChange = { name = it },
                            label = strings.fullNameLabel,
                            placeholder = strings.fullNameHint
                        )
                        DarkInputField(
                            value = email,
                            onValueChange = { email = it.replace(" ", "") },
                            label = strings.emailLabel,
                            placeholder = "example@gmail.com",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                        )
                        DarkInputField(
                            value = username,
                            onValueChange = { username = it.replace(" ", "") },
                            label = strings.usernameLabel,
                            placeholder = strings.usernameHint
                        )
                        DarkInputField(
                            value = password,
                            onValueChange = { password = it },
                            label = strings.passwordLabel,
                            placeholder = strings.passwordHint,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingContent = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null,
                                        tint = Slate400
                                    )
                                }
                            }
                        )
                        DarkInputField(
                            value = pin,
                            onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pin = it },
                            label = strings.pinOptionalLabel,
                            placeholder = strings.pinHint,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = PasswordVisualTransformation()
                        )

                        GoldButton(
                            text = if (isLoading) "..." else strings.createAccountBtn,
                            enabled = !isLoading,
                            containerColor = Emerald600,
                            contentColor = Color.White,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val cleanEmail = FormatUtils.cleanEmail(email)
                                email = cleanEmail
                                when {
                                    name.isBlank() || cleanEmail.isBlank() || username.isBlank() ->
                                        localError = strings.fillAllFields
                                    !FormatUtils.isValidEmail(cleanEmail) ->
                                        localError = strings.invalidEmail
                                    password.length < 6 ->
                                        localError = strings.passwordTooShort
                                    pin.isNotEmpty() && !FormatUtils.isValidPin(pin) ->
                                        localError = strings.invalidPinFormat
                                    else -> {
                                        localError = null
                                        onRegisterFirebase(name, cleanEmail, mobile, username, password, pin)
                                    }
                                }
                            }
                        )
                    }
                }

                if (isLoading) {
                    CircularProgressIndicator(
                        color = Amber400,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp)
                    )
                }

                if (authNotice != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Emerald400.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = authNotice,
                            color = Emerald400,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                val shownError = localError ?: authError
                if (shownError != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Rose400.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Rose400.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = shownError,
                            color = Rose400,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = strings.firebaseNote,
                    color = Slate400,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = Slate800,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = if (isHi) "पासवर्ड रीसेट / नया सेट करें" else "Reset / Set Password",
                    color = Amber400,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isHi) {
                            "अपना रजिस्टर्ड ईमेल डालें। हम आपके ईमेल पर Firebase पासवर्ड सेट/रीसेट लिंक भेजेंगे (Gmail इनबॉक्स या Spam देखें)।"
                        } else {
                            "Enter your registered email to receive a Firebase password reset link (check Inbox or Spam)."
                        },
                        color = Slate300,
                        fontSize = 12.sp
                    )
                    DarkInputField(
                        value = resetEmailInput,
                        onValueChange = {
                            resetEmailInput = it.replace(" ", "")
                            resetDialogError = null
                        },
                        label = strings.emailLabel,
                        placeholder = "example@gmail.com",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    if (resetDialogError != null) {
                        Text(resetDialogError!!, color = Rose400, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                GoldButton(
                    text = if (isHi) "लिंक भेजें" else "Send Link",
                    onClick = {
                        val clean = FormatUtils.cleanEmail(resetEmailInput)
                        if (!FormatUtils.isValidEmail(clean)) {
                            resetDialogError = strings.invalidEmail
                        } else {
                            signInEmail = clean
                            showResetDialog = false
                            localError = null
                            onResetPassword(clean)
                        }
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(strings.cancelBtn, color = Slate300)
                }
            }
        )
    }
}
