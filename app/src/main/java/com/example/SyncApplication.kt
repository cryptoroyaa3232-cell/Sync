package com.example

import android.app.Application
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck

/**
 * Initializes Firebase App Check before app code starts using Firebase services.
 * Variant-specific provider installation lives in src/debug and src/release.
 */
class SyncApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.initializeApp(this) == null) return
        AppCheckProviderInstaller.install(FirebaseAppCheck.getInstance())
    }
}
