package com.example.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val AUTH_TAG = "Auth"
private const val AUTO_SIGN_IN_TIMEOUT_MS = 2500L
private const val FIREBASE_EXCHANGE_TIMEOUT_MS = 15_000L
private const val INTERRUPT_RETRY_DELAY_MS = 350L

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Non-blocking startup session check:
 * 1. If Firebase already has a signed-in user, enters immediately (0ms).
 * 2. Otherwise tries silent One-Tap with a strict 2.5s timeout so emulators or
 *    stalled Play Services IPC calls NEVER freeze the login screen.
 * Returns the background [Job] so tapping the interactive Google Sign-In button
 * can cancel it before launching [GetSignInWithGoogleOption].
 */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
): Job? {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return null
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return null
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return null
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    return scope.launch {
        try {
            val response = withTimeoutOrNull(AUTO_SIGN_IN_TIMEOUT_MS) {
                credentialManager.getCredential(activity, request)
            }
            val credential = response?.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authResult = withTimeoutOrNull(FIREBASE_EXCHANGE_TIMEOUT_MS) {
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(idToken, null)
                    ).await()
                }
                if (authResult != null) {
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

/**
 * Interactive Google Sign-In using strictly one credential option per request
 * ([GetSignInWithGoogleOption]) with recursive Activity unwrapping, single auto-retry
 * on transient Play Services interrupts, bounded Firebase token exchange, and clear
 * error recovery messages.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an active window. Please reopen Clavio.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val response = try {
                credentialManager.getCredential(activity, request)
            } catch (interrupted: GetCredentialInterruptedException) {
                Log.w(AUTH_TAG, "Google Sign-In interrupted on first attempt; retrying once", interrupted)
                delay(INTERRUPT_RETRY_DELAY_MS)
                credentialManager.getCredential(activity, request)
            }
            val credential = response.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                val authResult = withTimeoutOrNull(FIREBASE_EXCHANGE_TIMEOUT_MS) {
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(idToken, null)
                    ).await()
                }
                if (authResult != null) {
                    onAuthSuccess()
                } else {
                    onAuthError("Sign-in timed out while connecting to Firebase. Check your internet connection and tap Continue with Google.")
                }
            } else {
                onAuthError("Unexpected credential type received. Please try again.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No Google credentials available: ${e.message}", e)
            onAuthError("No Google account found on this device. Add a Google account in Android Settings and tap Continue with Google.")
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e(AUTH_TAG, "Credential provider configuration error", e)
            onAuthError("Google Play Services Sign-In is unavailable on this device. Please update Google Play Services and retry.")
        } catch (e: GetCredentialInterruptedException) {
            Log.w(AUTH_TAG, "Google Sign-In interrupted after retry", e)
            onAuthError("Sign-in was interrupted by Google Play Services. Tap Continue with Google to try again.")
        } catch (e: GoogleIdTokenParsingException) {
            Log.e(AUTH_TAG, "Failed to parse Google ID token", e)
            onAuthError("Could not read your Google Sign-In token. Tap Reset Sign-In State and try again.")
        } catch (e: FirebaseNetworkException) {
            Log.w(AUTH_TAG, "Network error during Firebase sign-in", e)
            onAuthError("No internet connection. Connect to Wi-Fi or mobile data and tap Continue with Google.")
        } catch (e: FirebaseAuthException) {
            Log.e(AUTH_TAG, "Firebase Auth rejected credential: ${e.errorCode}", e)
            onAuthError("Could not complete Google Sign-In (${e.errorCode}). Tap Reset Sign-In State and try again.")
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Google Sign-In failed. Tap Reset Sign-In State and try again.")
        }
    }
}

/**
 * Clears cached Credential Manager state if Google Play Services holds a stale token.
 */
fun resetCredentialState(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onDone: () -> Unit
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                onDone()
            }
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
