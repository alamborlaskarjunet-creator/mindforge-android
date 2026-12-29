package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/**
 * Safely checks whether FirebaseApp is initialized and attempts initialization if needed.
 * Returns null instead of throwing IllegalStateException if google-services config is missing.
 */
fun ensureFirebaseApp(context: Context): FirebaseApp? {
    val appCtx = context.applicationContext
    val existing = FirebaseApp.getApps(appCtx)
    if (existing.isNotEmpty()) {
        return existing.first()
    }
    return try {
        FirebaseApp.initializeApp(appCtx)
    } catch (e: Exception) {
        Log.e(TAG, "Unable to initialize FirebaseApp for package ${appCtx.packageName}.", e)
        null
    }
}

fun isFirebaseInitialized(context: Context): Boolean = ensureFirebaseApp(context) != null

/**
 * Returns a truthful diagnostic message if Firebase cannot initialize in this installed APK,
 * or null when FirebaseApp is initialized and ready.
 */
fun firebaseConfigDiagnostic(context: Context): String? {
    val appCtx = context.applicationContext
    if (ensureFirebaseApp(appCtx) != null) return null

    val pkg = appCtx.packageName
    val missingRes = listOf("google_app_id", "project_id", "google_api_key").filter { name ->
        val id = appCtx.resources.getIdentifier(name, "string", pkg)
        id == 0 || runCatching { appCtx.getString(id).isBlank() }.getOrDefault(true)
    }
    return if (missingRes.isNotEmpty()) {
        "Firebase config missing from this APK (${missingRes.joinToString(", ")}). " +
            "Package is $pkg — rebuild with app/google-services.json present (or set the GOOGLE_SERVICES_JSON CI secret)."
    } else {
        "Firebase failed to initialize for $pkg despite present resources. Check Logcat tag '$TAG' and restart."
    }
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. Guarantee FirebaseApp exists before touching App Check or persistenceKey.
        val app = ensureFirebaseApp(context)
        if (app == null) {
            Log.e(TAG, firebaseConfigDiagnostic(context) ?: "Default FirebaseApp is not initialized.")
            return
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = app.persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() avoids race conditions with DebugAppCheckProviderFactory.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed for project ${app.options.projectId}.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
