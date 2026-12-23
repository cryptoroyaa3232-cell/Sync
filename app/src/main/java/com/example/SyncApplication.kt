package com.example

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

/**
 * Installs an attestation provider before app features create Firebase clients.
 *
 * Release builds always use Play Integrity. Debug builds load the debug provider
 * reflectively from the debug-only dependency, so it is not packaged in release APKs.
 */
class SyncApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        val app = FirebaseApp.initializeApp(this) ?: return
        runCatching {
            val providerFactory = if (BuildConfig.DEBUG) {
                loadDebugProviderFactory()
            } else {
                PlayIntegrityAppCheckProviderFactory.getInstance()
            }
            FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(providerFactory)
        }.onFailure { error ->
            // App Check is an online protection layer; offline-first features remain usable.
            Log.e(TAG, "Firebase App Check provider initialization failed", error)
        }
    }

    private fun loadDebugProviderFactory(): AppCheckProviderFactory {
        val factoryClass = Class.forName(DEBUG_FACTORY_CLASS)
        val instance = factoryClass.getMethod("getInstance").invoke(null)
        return instance as? AppCheckProviderFactory
            ?: error("Firebase Debug App Check provider has an unexpected type")
    }

    private companion object {
        const val TAG = "SyncAppCheck"
        const val DEBUG_FACTORY_CLASS =
            "com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory"
    }
}
