package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "AppCheckInit"

sealed interface AppCheckStatus {
    data object Initializing : AppCheckStatus
    data class Ready(val provider: String, val expiresInSeconds: Long? = null) : AppCheckStatus
    data class Failed(val provider: String, val reason: String) : AppCheckStatus
}

private val _appCheckStatus = MutableStateFlow<AppCheckStatus>(AppCheckStatus.Initializing)
val appCheckStatus: StateFlow<AppCheckStatus> = _appCheckStatus.asStateFlow()

internal fun updateAppCheckStatus(status: AppCheckStatus) {
    _appCheckStatus.value = status
}

@Volatile
private var installedAppName: String? = null
@Volatile
private var installedProviderName: String? = null
@Volatile
private var installCallCount: Int = 0
private val installLock = Any()

internal fun currentInstalledProviderName(): String? = installedProviderName
internal fun currentInstallCallCount(): Int = installCallCount

/**
 * Returns a safe, non-sensitive fingerprint of a secret (e.g. "3f9a…c12d").
 * Never logs or exposes full debug tokens, JWTs, or API keys.
 */
internal fun maskSecretFingerprint(secret: String?): String {
    val s = secret?.trim().orEmpty()
    if (s.isEmpty()) return "<none>"
    if (s.length <= 8) return "****"
    return "${s.take(4)}…${s.takeLast(4)}"
}

/**
 * Redacts any accidental occurrence of a secret (e.g., debug token) inside log or error text.
 */
internal fun sanitizeSecretText(message: String?, secret: String?): String {
    val base = message?.trim().orEmpty()
    if (base.isEmpty()) return ""
    val trimmedSecret = secret?.trim().orEmpty()
    return if (trimmedSecret.isNotEmpty() && base.contains(trimmedSecret)) {
        base.replace(trimmedSecret, maskSecretFingerprint(trimmedSecret))
    } else {
        base
    }
}

/**
 * Safely checks whether FirebaseApp is initialized and attempts initialization if needed.
 * Always prefers the DEFAULT app instance so Firebase AI Logic and App Check share one app.
 */
fun ensureFirebaseApp(context: Context): FirebaseApp? {
    val appCtx = context.applicationContext
    val existing = FirebaseApp.getApps(appCtx)
    if (existing.isNotEmpty()) {
        val defaultApp = existing.firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
        if (defaultApp == null) {
            Log.w(
                TAG,
                "Default FirebaseApp '${FirebaseApp.DEFAULT_APP_NAME}' not found; using '${existing.first().name}'. " +
                    "Verify google-services.json initializes the default app.",
            )
        }
        return defaultApp ?: existing.first()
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

/**
 * Initializes the build-variant-specific Firebase App Check provider exactly once,
 * immediately after Firebase initialization and before any Firebase AI Logic call.
 *
 * - Debug builds: DebugAppCheckProviderFactory (src/debug)
 * - Release builds: PlayIntegrityAppCheckProviderFactory (src/release)
 *
 * Synchronously persists the debug secret under a lock BEFORE installing the debug provider
 * factory so DebugAppCheckProvider always reads the exact same committed secret.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    synchronized(installLock) {
        try {
            val appCtx = context.applicationContext
            val app = ensureFirebaseApp(appCtx)
            if (app == null) {
                val diag = firebaseConfigDiagnostic(appCtx) ?: "Default FirebaseApp is not initialized."
                Log.e(TAG, diag)
                updateAppCheckStatus(AppCheckStatus.Failed(provider = "None", reason = diag))
                return
            }

            if (installedAppName == app.name) {
                val hasIntentToken = !intent?.getStringExtra("FIREBASE_APPCHECK_DEBUG_TOKEN").isNullOrBlank()
                Log.d(
                    TAG,
                    "App Check already installed for app='${app.name}' (provider='$installedProviderName', " +
                        "installCount=$installCallCount, skippedDuplicate=true, hasIntentTokenExtra=$hasIntentToken).",
                )
                return
            }

            if (installedAppName != null && installedAppName != app.name) {
                Log.w(
                    TAG,
                    "App Check was previously installed on app='$installedAppName' and is now being installed on '${app.name}'. " +
                        "Ensure FirebaseApp and App Check share a single default instance.",
                )
            }

            Log.i(
                TAG,
                "Initializing App Check for package='${appCtx.packageName}', " +
                    "appName='${app.name}', projectId='${app.options.projectId}', " +
                    "appId='${maskSecretFingerprint(app.options.applicationId)}', " +
                    "persistenceKey='${maskSecretFingerprint(app.persistenceKey)}'.",
            )

            val providerName = AppCheckProviderInstaller.install(app, appCtx, intent)
            installedAppName = app.name
            installedProviderName = providerName
            installCallCount += 1
            Log.i(
                TAG,
                "App Check provider installation complete (provider='$providerName', appName='${app.name}', installCount=$installCallCount).",
            )
        } catch (e: Exception) {
            val reason = sanitizeSecretText(e.message, null).ifEmpty { e.javaClass.simpleName }
            Log.e(TAG, "Failed to initialize Firebase App Check (${e.javaClass.simpleName}): $reason", e)
            updateAppCheckStatus(
                AppCheckStatus.Failed(
                    provider = "Unknown",
                    reason = reason,
                )
            )
        }
    }
}

/**
 * Produces a secret-free diagnostic snapshot for logging App Check state during AI calls.
 * Never includes complete tokens, debug secrets, JWTs, or API keys.
 */
internal fun safeAppCheckDiagnostics(
    context: Context?,
    useLimitedUseTokens: Boolean? = null,
): String {
    val statusDesc = when (val st = _appCheckStatus.value) {
        AppCheckStatus.Initializing -> "Initializing"
        is AppCheckStatus.Ready -> "Ready(provider=${st.provider}, expiresIn=${st.expiresInSeconds ?: -1}s)"
        is AppCheckStatus.Failed -> "Failed(provider=${st.provider}, reason=${st.reason.take(160)})"
    }
    val app = context?.let(::ensureFirebaseApp)
    val pkg = context?.applicationContext?.packageName ?: "<no-context>"
    val appName = app?.name ?: "<none>"
    val projectId = app?.options?.projectId ?: "<none>"
    val appIdFp = maskSecretFingerprint(app?.options?.applicationId)
    val debugFp = context?.let(AppCheckProviderInstaller::debugFingerprintOnly)?.let { ", debugSecretFp=$it" }.orEmpty()
    val limitedUse = useLimitedUseTokens?.let { ", limitedUseTokens=$it" }.orEmpty()
    return "pkg=$pkg, appName=$appName, projectId=$projectId, appIdFp=$appIdFp, " +
        "installedProvider=${installedProviderName ?: "<none>"}, installCount=$installCallCount, " +
        "tokenStatus=$statusDesc$debugFp$limitedUse"
}

/**
 * Triggers a non-blocking App Check token acquisition/refresh probe (e.g. after registering
 * a debug token in Firebase Console without force-stopping the app).
 */
fun refreshAppCheckToken(context: Context, forceRefresh: Boolean = true) {
    val appCtx = context.applicationContext
    configureAppCheck(appCtx, null)
    val app = ensureFirebaseApp(appCtx) ?: return
    updateAppCheckStatus(AppCheckStatus.Initializing)
    AppCheckProviderInstaller.probeToken(app, appCtx, forceRefresh)
}

/**
 * Returns the active App Check debug secret in debug builds only (guaranteed to match the
 * secret read by DebugAppCheckProvider), or null in release builds. Never hardcoded.
 */
fun debugAppCheckToken(context: Context): String? = AppCheckProviderInstaller.currentDebugToken(context)

internal fun debugAppCheckFingerprint(context: Context): String? =
    AppCheckProviderInstaller.currentDebugToken(context)?.let(::maskSecretFingerprint)

internal fun resetAppCheckInstallStateForTest() {
    synchronized(installLock) {
        installedAppName = null
        installedProviderName = null
        installCallCount = 0
        _appCheckStatus.value = AppCheckStatus.Initializing
    }
}
