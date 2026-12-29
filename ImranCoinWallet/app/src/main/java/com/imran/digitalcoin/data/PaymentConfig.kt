package com.imran.digitalcoin.data

/**
 * Real-payment configuration for Imran Digital Coin Wallet.
 * Update ADMIN_EMAIL to the exact Firebase Auth email used by the wallet owner.
 */
object PaymentConfig {
    const val MERCHANT_UPI_ID = "ia8859323@okaxis"
    const val MERCHANT_NAME = "Imran Ansari"
    const val ADMIN_EMAIL = "ia8859323@gmail.com"
    const val INITIAL_SIGNUP_BALANCE = 0.0

    const val PROJECT_ID = "cardpay-50c00"
    const val FIREBASE_API_KEY = "AIzaSyBRxmhRbGjvdUY6pUe9L4bIrRwXL7230Hg"
    const val FIREBASE_APP_ID = "1:923476412963:web:19c6de7aa5666956227f96"
    const val DATABASE_URL = "https://cardpay-50c00-default-rtdb.firebaseio.com"
    const val STORAGE_BUCKET = "cardpay-50c00.firebasestorage.app"
    const val GCM_SENDER_ID = "923476412963"
    val HAS_ANDROID_APP_ID: Boolean get() = FIREBASE_APP_ID.contains(":android:")
}
