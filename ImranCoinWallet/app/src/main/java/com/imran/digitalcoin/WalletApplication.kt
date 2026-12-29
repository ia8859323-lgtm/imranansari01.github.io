package com.imran.digitalcoin

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.database.FirebaseDatabase
import com.imran.digitalcoin.data.PaymentConfig

class WalletApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        initFirebaseIfNeeded()
    }

    private fun initFirebaseIfNeeded() {
        if (FirebaseApp.getApps(this).isEmpty()) {
            val options = FirebaseOptions.Builder()
                .setApiKey(PaymentConfig.FIREBASE_API_KEY)
                .setApplicationId(PaymentConfig.FIREBASE_APP_ID)
                .setDatabaseUrl(PaymentConfig.DATABASE_URL)
                .setProjectId(PaymentConfig.PROJECT_ID)
                .setStorageBucket(PaymentConfig.STORAGE_BUCKET)
                .setGcmSenderId(PaymentConfig.GCM_SENDER_ID)
                .build()
            FirebaseApp.initializeApp(this, options)
        }
        try {
            FirebaseDatabase.getInstance().setPersistenceEnabled(true)
        } catch (_: Exception) {
            // Already enabled or initialized
        }
    }
}
