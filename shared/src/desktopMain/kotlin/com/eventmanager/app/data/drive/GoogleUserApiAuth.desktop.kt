package com.eventmanager.app.data.drive

import com.eventmanager.app.data.remote.DesktopGoogleCredentialStore
import com.eventmanager.app.data.remote.DesktopLoopbackOAuthResult
import com.eventmanager.app.data.remote.DesktopOAuthLoopbackReceiver
import com.eventmanager.app.data.remote.InstitutionGoogleWebOAuth
import com.eventmanager.app.data.sync.AppLogger
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.platform.openExternalBrowser
import com.google.api.client.auth.oauth2.Credential
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport
import com.google.api.client.http.HttpRequestInitializer
import com.google.api.client.json.gson.GsonFactory
import com.google.api.client.util.store.FileDataStoreFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.StringReader
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "DriveUserApiAuth"

/**
 * The consent waiting on its browser answer, if any, for the whole app: a new consent ends it first, so only one
 * loopback receiver listens at a time.
 */
private val pendingReceiver = AtomicReference<DesktopOAuthLoopbackReceiver?>(null)

/** The key the Workspace account creation's own credential is stored under, apart from the sign-in one. */
private const val WORKSPACE_USER_ID = "workspace-directory"

/**
 * Reuses the credential the desktop Firebase sign-in already stored in
 * [DesktopGoogleCredentialStore], so an institution that enabled Drive import gets API access
 * from the normal login with no extra step. [requestDriveConsent] is the recovery path when the
 * login-time grant came back without the Drive scopes.
 *
 * With [workspace] the credential is the Workspace account creation's own: stored under its own key with its own
 * granted scopes and Google account, asked with the account chooser and without the scopes of the sign-in
 * credential, so its consent never replaces the account the Drive import and the Forms and Sheets use.
 */
class DesktopGoogleUserApiAuth(
    private val platformContext: PlatformContext,
    private val workspace: Boolean = false,
) : GoogleUserApiAuth {
    private val settings by lazy { SettingsManager(platformContext) }
    private val tokenDir = DesktopGoogleCredentialStore.tokenDir(platformContext)
    private val userId = if (workspace) WORKSPACE_USER_ID else DesktopGoogleCredentialStore.USER_ID

    override val isSupported: Boolean = true

    override fun grantedScopes(): Set<String> =
        if (workspace) settings.getWorkspaceGoogleScopes() else settings.getDriveImportGrantedScopes()

    override fun accountEmail(): String? =
        if (workspace) settings.getWorkspaceGoogleAccount().takeIf { it.isNotBlank() } else null

    override fun requestInitializer(): HttpRequestInitializer? = loadCredential()

    /** Only the Workspace credential: the sign-in one, used by the Drive import and the Forms and Sheets, stays. */
    override fun forget() {
        if (!workspace) return
        forgetStoredCredential(tokenDir, userId)
        runCatching { settings.setWorkspaceGoogleScopes(emptySet()) }
        runCatching { settings.setWorkspaceGoogleAccount("") }
    }

    private fun buildFlow(scopes: List<String>): GoogleAuthorizationCodeFlow? {
        val clientId = settings.getFirebaseWebClientId().trim()
        val clientSecret = settings.getFirebaseWebClientSecret().trim()
        if (clientId.isBlank() || clientSecret.isBlank()) return null
        val secrets = GoogleClientSecrets.load(
            GsonFactory.getDefaultInstance(),
            StringReader(clientSecretsJson(clientId, clientSecret)),
        )
        return GoogleAuthorizationCodeFlow.Builder(
            GoogleNetHttpTransport.newTrustedTransport(),
            GsonFactory.getDefaultInstance(),
            secrets,
            scopes,
        )
            .setDataStoreFactory(FileDataStoreFactory(tokenDir))
            .setAccessType("offline")
            .build()
    }

    private fun loadCredential(): Credential? = runCatching {
        val flow = buildFlow(InstitutionGoogleWebOAuth.scopesFor(driveImport = true)) ?: return null
        val credential = flow.loadCredential(userId) ?: return null
        if (credential.refreshToken == null && credential.accessToken == null) return null
        // Refresh eagerly: a stale token would otherwise surface as a confusing 401 mid-import.
        val expiresIn = credential.expiresInSeconds
        if (expiresIn != null && expiresIn < 60 && credential.refreshToken != null) {
            runCatching { credential.refreshToken() }
                .onFailure { AppLogger.w(TAG, "Token refresh failed: ${it.message}") }
        }
        credential
    }.onFailure { AppLogger.w(TAG, "Could not load Google credential: ${it.message}") }.getOrNull()

    /**
     * The Drive import's consent: [requestScopes] for [InstitutionGoogleWebOAuth.DRIVE_IMPORT_SCOPES], plus the
     * Drive import error line shown in Settings.
     */
    override suspend fun requestDriveConsent(): DriveConsentResult {
        val (result, oauthError) = consent(InstitutionGoogleWebOAuth.DRIVE_IMPORT_SCOPES)
        when (result) {
            is DriveConsentResult.Granted -> {
                val missing = InstitutionGoogleWebOAuth.DRIVE_IMPORT_SCOPES.filterNot { it in result.scopes }
                settings.setDriveImportScopeError(
                    if (missing.isEmpty()) "" else "Scopes not granted: ${missing.joinToString(", ")}",
                )
            }
            else -> if (oauthError != null) settings.setDriveImportScopeError(oauthError)
        }
        return result
    }

    /**
     * Asks for the sign-in scopes plus [scopes] with `include_granted_scopes`, so every scope already granted
     * (Drive import included) stays on the new credential. Stores the granted set; never touches the Drive
     * import error line.
     */
    override suspend fun requestScopes(scopes: List<String>): DriveConsentResult = consent(scopes).first

    /** The consent flow; the second value is Google's OAuth error text when Google refused, for the Drive import line. */
    private suspend fun consent(extraScopes: List<String>): Pair<DriveConsentResult, String?> = withContext(Dispatchers.IO) {
        val scopes = (InstitutionGoogleWebOAuth.OAUTH_SCOPES + extraScopes).distinct()
        val flow = buildFlow(scopes) ?: return@withContext DriveConsentResult.Denied(
            "Institution Web client ID and secret are required before granting Google access.",
        ) to null
        val receiver = DesktopOAuthLoopbackReceiver()
        // A consent left open in the browser (closed tab, dialog cancelled) answers « cancelled » and stops listening.
        pendingReceiver.getAndSet(receiver)?.let { runCatching { it.cancel() } }
        val redirectUri = try {
            receiver.start()
        } catch (e: Exception) {
            return@withContext DriveConsentResult.Denied(
                e.message ?: "Could not start the local OAuth callback server.",
            ) to null
        }
        try {
            val authUrl = if (workspace) {
                // Its own credential: the admin picks the Google account knowingly, and only these scopes are held.
                flow.newAuthorizationUrl()
                    .setRedirectUri(redirectUri)
                    .set("prompt", "select_account consent")
                    .build()
            } else {
                flow.newAuthorizationUrl()
                    .setRedirectUri(redirectUri)
                    .set("prompt", "consent")
                    // Keep the identity scopes the Firebase session still depends on, and every scope granted before.
                    .set("include_granted_scopes", "true")
                    .build()
            }
            runCatching { openExternalBrowser(authUrl) }.getOrElse {
                return@withContext DriveConsentResult.Denied(
                    "Could not open the browser. Open this URL manually:\n$authUrl",
                ) to null
            }
            when (val loopback = receiver.awaitResult()) {
                is DesktopLoopbackOAuthResult.Success -> {
                    val tokenResponse = flow.newTokenRequest(loopback.code)
                        .setRedirectUri(redirectUri)
                        .execute()
                    flow.createAndStoreCredential(tokenResponse, userId)
                    if (workspace) {
                        // Google answers the grant of this credential; without an answer, what was asked.
                        val granted = InstitutionGoogleWebOAuth.parseGrantedScopes(tokenResponse.scope).ifEmpty { scopes.toSet() }
                        settings.setWorkspaceGoogleScopes(granted)
                        settings.setWorkspaceGoogleAccount(accountOf(tokenResponse).orEmpty())
                        return@withContext DriveConsentResult.Granted(granted) to null
                    }
                    // With include_granted_scopes Google answers the whole grant; without an answer, assume
                    // what was held before plus what was asked.
                    val granted = InstitutionGoogleWebOAuth.parseGrantedScopes(tokenResponse.scope)
                        .ifEmpty { grantedScopes() + scopes }
                    settings.setDriveImportGrantedScopes(granted)
                    DriveConsentResult.Granted(granted) to null
                }
                is DesktopLoopbackOAuthResult.OAuthError -> {
                    val detail = loopback.description?.takeIf { it.isNotBlank() } ?: loopback.error
                    DriveConsentResult.Denied(detail) to detail
                }
                DesktopLoopbackOAuthResult.TimedOut ->
                    DriveConsentResult.Denied("Authorization timed out. Try again.") to null
                DesktopLoopbackOAuthResult.Cancelled ->
                    DriveConsentResult.Denied("Authorization cancelled.") to null
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "Google consent failed: ${e::class.simpleName}")
            DriveConsentResult.Denied(e.message ?: "Google authorization failed") to null
        } finally {
            runCatching { receiver.stop() }
            pendingReceiver.compareAndSet(receiver, null)
        }
    }

    /** The account's e-mail from the answer's id token (asked with the "email" scope); null when absent. */
    private fun accountOf(response: com.google.api.client.auth.oauth2.TokenResponse): String? = runCatching {
        (response as? com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse)?.parseIdToken()?.payload?.email
    }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun clientSecretsJson(clientId: String, clientSecret: String): String {
        val uris = InstitutionGoogleWebOAuth.LOOPBACK_REDIRECT_URIS.joinToString(",") { jsonQuote(it) }
        return """{"web":{"client_id":${jsonQuote(clientId)},""" +
            """"client_secret":${jsonQuote(clientSecret)},"redirect_uris":[$uris]}}"""
    }

    private fun jsonQuote(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

/** Deletes the credential stored under [userId] in [tokenDir]; any other credential there stays. Never throws. */
internal fun forgetStoredCredential(tokenDir: java.io.File, userId: String) {
    runCatching {
        com.google.api.client.auth.oauth2.StoredCredential.getDefaultDataStore(FileDataStoreFactory(tokenDir)).delete(userId)
    }.onFailure { AppLogger.w(TAG, "Could not remove a Google credential: ${it::class.simpleName}") }
}

actual fun createGoogleUserApiAuth(platformContext: PlatformContext?): GoogleUserApiAuth {
    val ctx = platformContext ?: return UnsupportedGoogleUserApiAuth()
    return DesktopGoogleUserApiAuth(ctx)
}

actual fun createWorkspaceGoogleAuth(platformContext: PlatformContext?): GoogleUserApiAuth {
    val ctx = platformContext ?: return UnsupportedGoogleUserApiAuth()
    return DesktopGoogleUserApiAuth(ctx, workspace = true)
}
