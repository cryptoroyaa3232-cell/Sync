package com.example

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Installs Firebase App Check before app code starts using Firebase services.
 * Debug builds use the separately registered debug provider; release builds use Play Integrity.
 */
class SyncApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // Firebase can be absent in an isolated local unit-test environment.
        if (FirebaseApp.initializeApp(this) == null) return

        val providerFactory = if (BuildConfig.DEBUG) {
            DebugAppCheckProviderFactory.getInstance()
        } else {
            PlayIntegrityAppCheckProviderFactory.getInstance()
        }
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(providerFactory)
    }
}
