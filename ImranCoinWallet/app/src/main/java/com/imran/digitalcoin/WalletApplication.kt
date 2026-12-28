package com.imran.digitalcoin

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.database.FirebaseDatabase

class WalletApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        initFirebaseIfNeeded()
    }

    private fun initFirebaseIfNeeded() {
        if (FirebaseApp.getApps(this).isEmpty()) {
            val options = FirebaseOptions.Builder()
                .setApiKey("AIzaSyBRxmhRbGjvdUY6pUe9L4bIrRwXL7230Hg")
                .setApplicationId("1:923476412963:web:19c6de7aa5666956227f96")
                .setDatabaseUrl("https://cardpay-50c00-default-rtdb.firebaseio.com")
                .setProjectId("cardpay-50c00")
                .setStorageBucket("cardpay-50c00.firebasestorage.app")
                .setGcmSenderId("923476412963")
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
