package com.imran.digitalcoin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import android.graphics.Color
import com.imran.digitalcoin.ui.WalletViewModel
import com.imran.digitalcoin.ui.screens.AuthScreen
import com.imran.digitalcoin.ui.screens.DashboardScreen
import com.imran.digitalcoin.ui.screens.PinLockScreen
import com.imran.digitalcoin.ui.theme.ImranCoinWalletTheme
import com.imran.digitalcoin.ui.theme.Slate900

private sealed interface PinOverlayMode {
    data object None : PinOverlayMode
    data object SetupFirst : PinOverlayMode
    data class SetupConfirm(val firstPin: String) : PinOverlayMode
    data class AuthorizeTx(val action: () -> Unit) : PinOverlayMode
}

class MainActivity : ComponentActivity() {

    private val viewModel: WalletViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#0F172A")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#0F172A"))
        )
        super.onCreate(savedInstanceState)

        setContent {
            ImranCoinWalletTheme {
                val state by viewModel.state.collectAsState()
                val strings = viewModel.strings
                var pinOverlay by remember { mutableStateOf<PinOverlayMode>(PinOverlayMode.None) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Slate900)
                        .safeDrawingPadding()
                ) {
                    when {
                        !state.isLoggedIn -> {
                            AuthScreen(
                                strings = strings,
                                language = state.language,
                                isLoading = state.isLoading,
                                authError = state.authError,
                                authNotice = state.authNotice,
                                lastEmail = state.lastEmail,
                                onClearAuthMessages = { viewModel.clearAuthMessages() },
                                onToggleLanguage = { viewModel.toggleLanguage() },
                                onRegisterFirebase = { name, email, mobile, username, pass, pin ->
                                    viewModel.registerFirebase(name, email, mobile, username, pass, pin)
                                },
                                onSignInFirebase = { email, pass ->
                                    viewModel.signInFirebase(email, pass)
                                },
                                onResetPassword = { email ->
                                    viewModel.sendPasswordReset(email)
                                }
                            )
                        }

                        state.isPinLocked -> {
                            PinLockScreen(
                                title = strings.pinLockTitle,
                                subtitle = strings.pinEnterSubtitle,
                                errorMessage = strings.pinWrongError,
                                onPinEntered = { pin -> viewModel.unlockWithPin(pin) },
                                cancelText = strings.logoutBtn,
                                onCancel = { viewModel.logout() }
                            )
                        }

                        pinOverlay is PinOverlayMode.SetupFirst -> {
                            PinLockScreen(
                                title = strings.pinSetTitle,
                                subtitle = strings.pinSetSubtitle,
                                onPinEntered = { firstPin ->
                                    pinOverlay = PinOverlayMode.SetupConfirm(firstPin)
                                    true
                                },
                                cancelText = strings.cancelBtn,
                                onCancel = { pinOverlay = PinOverlayMode.None }
                            )
                        }

                        pinOverlay is PinOverlayMode.SetupConfirm -> {
                            val expected = (pinOverlay as PinOverlayMode.SetupConfirm).firstPin
                            PinLockScreen(
                                title = strings.pinConfirmTitle,
                                subtitle = strings.pinConfirmSubtitle,
                                errorMessage = strings.pinMismatchError,
                                onPinEntered = { confirmPin ->
                                    if (confirmPin == expected) {
                                        viewModel.setNewPin(confirmPin)
                                        pinOverlay = PinOverlayMode.None
                                        true
                                    } else {
                                        false
                                    }
                                },
                                cancelText = strings.cancelBtn,
                                onCancel = { pinOverlay = PinOverlayMode.None }
                            )
                        }

                        pinOverlay is PinOverlayMode.AuthorizeTx -> {
                            val pending = (pinOverlay as PinOverlayMode.AuthorizeTx).action
                            PinLockScreen(
                                title = strings.pinLockTitle,
                                subtitle = strings.pinPromptForTx,
                                errorMessage = strings.pinWrongError,
                                onPinEntered = { pin ->
                                    if (viewModel.verifyPin(pin)) {
                                        pinOverlay = PinOverlayMode.None
                                        pending()
                                        true
                                    } else {
                                        false
                                    }
                                },
                                cancelText = strings.cancelBtn,
                                onCancel = { pinOverlay = PinOverlayMode.None }
                            )
                        }

                        else -> {
                            DashboardScreen(
                                state = state,
                                viewModel = viewModel,
                                onRequestPinSetup = { pinOverlay = PinOverlayMode.SetupFirst },
                                onAuthorizeWithPin = { action ->
                                    pinOverlay = PinOverlayMode.AuthorizeTx(action)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
