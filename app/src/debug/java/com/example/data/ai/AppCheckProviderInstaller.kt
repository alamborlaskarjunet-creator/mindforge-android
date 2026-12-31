package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import java.util.UUID

/**
 * Debug-only Firebase App Check installer.
 * Lives exclusively in the debug source set so firebase-appcheck-debug and debug token
 * diagnostics are never compiled into release APKs.
 *
 * CRITICAL RACE FIX:
 * DebugAppCheckProvider reads SharedPreferences asynchronously on a background thread during
 * construction and generates a UUID with `.apply()` if empty. By generating and synchronously
 * committing the secret under `secretLock` BEFORE calling `installAppCheckProviderFactory(...)`,
 * DebugAppCheckProvider and the in-app Copy button are mathematically guaranteed to share the
 * exact same debug secret on every launch.
 */
internal object AppCheckProviderInstaller {
    private const val TAG = "AppCheckInit"
    private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
    private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
    private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

    private val secretLock = Any()

    fun install(app: FirebaseApp, appContext: Context, intent: Intent?): String {
        val intentToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()?.takeIf { it.isNotEmpty() }
        val activeSecret = ensurePersistedDebugSecret(
            appContext = appContext,
            app = app,
            overrideToken = intentToken,
        )
        Log.i(
            TAG,
            "Debug secret ready before provider install " +
                "(source=${if (intentToken != null) "intent" else "store"}, " +
                "fingerprint=${maskSecretFingerprint(activeSecret)}, " +
                "storeKeySuffix=${maskSecretFingerprint(app.persistenceKey)})."
        )

        val appCheck = FirebaseAppCheck.getInstance(app)
        appCheck.installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance()
        )
        appCheck.setTokenAutoRefreshEnabled(true)
        Log.i(
            TAG,
            "DebugAppCheckProviderFactory installed for project '${app.options.projectId}' " +
                "(app='${app.name}', appIdFp='${maskSecretFingerprint(app.options.applicationId)}', " +
                "package='${appContext.packageName}', autoRefresh=true)."
        )

        probeToken(app = app, appContext = appContext, forceRefresh = false)
        return "Debug"
    }

    fun probeToken(app: FirebaseApp, appContext: Context, forceRefresh: Boolean) {
        val rawSecret = synchronized(secretLock) {
            debugPrefs(appContext, app).getString(DEBUG_SECRET_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
        }
        val fingerprint = maskSecretFingerprint(rawSecret)
        val appCheck = FirebaseAppCheck.getInstance(app)
        appCheck.getAppCheckToken(forceRefresh)
            .addOnSuccessListener { token ->
                val remainingSec = ((token.expireTimeMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                Log.i(
                    TAG,
                    "App Check debug token acquired (project='${app.options.projectId}', " +
                        "appIdFp='${maskSecretFingerprint(app.options.applicationId)}', " +
                        "fingerprint=$fingerprint, forceRefresh=$forceRefresh, " +
                        "tokenLength=${token.token.length}, expiresIn=${remainingSec}s)."
                )
                updateAppCheckStatus(AppCheckStatus.Ready(provider = "Debug", expiresInSeconds = remainingSec))
            }
            .addOnFailureListener { error ->
                val sanitized = sanitizeSecretText(error.message, rawSecret)
                    .take(200)
                    .ifEmpty { error.javaClass.simpleName }
                Log.e(
                    TAG,
                    "App Check debug token exchange failed (project='${app.options.projectId}', " +
                        "appIdFp='${maskSecretFingerprint(app.options.applicationId)}', " +
                        "fingerprint=$fingerprint, forceRefresh=$forceRefresh, " +
                        "type=${error.javaClass.simpleName}): $sanitized. " +
                        "Confirm this install's debug token is registered in Firebase Console → App Check → Apps → " +
                        "Manage debug tokens (and check Replay Protection / RetryManager backoff)."
                )
                updateAppCheckStatus(
                    AppCheckStatus.Failed(
                        provider = "Debug",
                        reason = sanitized,
                    )
                )
            }
    }

    fun debugFingerprintOnly(context: Context): String? {
        val app = ensureFirebaseApp(context) ?: return null
        return synchronized(secretLock) {
            debugPrefs(context.applicationContext, app)
                .getString(DEBUG_SECRET_KEY, null)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let(::maskSecretFingerprint)
        }
    }

    fun currentDebugToken(context: Context): String? {
        val app = ensureFirebaseApp(context) ?: return null
        return ensurePersistedDebugSecret(
            appContext = context.applicationContext,
            app = app,
            overrideToken = null,
        )
    }

    private fun ensurePersistedDebugSecret(
        appContext: Context,
        app: FirebaseApp,
        overrideToken: String?,
    ): String = synchronized(secretLock) {
        val prefs = debugPrefs(appContext, app)
        if (!overrideToken.isNullOrEmpty()) {
            val committed = prefs.edit().putString(DEBUG_SECRET_KEY, overrideToken).commit()
            if (!committed) {
                Log.w(TAG, "SharedPreferences commit() returned false when saving launch debug secret.")
            }
            return overrideToken
        }

        val existing = prefs.getString(DEBUG_SECRET_KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
        if (existing != null) {
            return existing
        }

        val generated = UUID.randomUUID().toString()
        val committed = prefs.edit().putString(DEBUG_SECRET_KEY, generated).commit()
        if (!committed) {
            Log.w(TAG, "SharedPreferences commit() returned false when saving generated debug secret.")
        }
        Log.i(
            TAG,
            "Generated and committed new App Check debug secret for project '${app.options.projectId}' " +
                "(fingerprint=${maskSecretFingerprint(generated)})."
        )
        return generated
    }

    private fun debugPrefs(context: Context, app: FirebaseApp) =
        context.getSharedPreferences("$DEBUG_STORE_PREFIX${app.persistenceKey}", Context.MODE_PRIVATE)
}
