package com.example.supabase

import android.util.Log
import com.example.data.local.BackendConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val TAG = "SupabaseClientManager"

sealed interface SupabaseSessionState {
    data object Unconfigured : SupabaseSessionState
    data object Initializing : SupabaseSessionState
    data object Unauthenticated : SupabaseSessionState
    data class Authenticated(
        val userId: String,
        val email: String?,
        val isAnonymous: Boolean
    ) : SupabaseSessionState
}

sealed interface GuestSignInOutcome {
    data class SupabaseAnonymous(val userId: String) : GuestSignInOutcome
    data class LocalOfflineFallback(val reason: String) : GuestSignInOutcome
}

sealed interface EmailSignUpOutcome {
    data object SignedIn : EmailSignUpOutcome
    data class ConfirmationRequired(val email: String) : EmailSignUpOutcome
}

/**
 * Manages the dynamic lifecycle of the Supabase Kotlin SDK client (`Auth` + `Postgrest`).
 * Safely handles blank/unconfigured credentials without crashing and rebuilds cleanly
 * whenever the user updates Supabase URL / Anon Key in Profile Settings.
 */
class SupabaseClientManager {

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var activeUrl: String = ""
    private var activeKey: String = ""
    private var clientInstance: SupabaseClient? = null
    private var sessionObserverJob: Job? = null

    private val _sessionState = MutableStateFlow<SupabaseSessionState>(SupabaseSessionState.Unconfigured)
    val sessionState: StateFlow<SupabaseSessionState> = _sessionState.asStateFlow()

    val currentClient: SupabaseClient?
        get() = clientInstance

    val isConfigured: Boolean
        get() = clientInstance != null

    fun applyConfig(config: BackendConfig) {
        val url = config.effectiveSupabaseUrl
        val key = config.effectiveSupabaseAnonKey

        if (!config.isSupabaseConfigured) {
            if (clientInstance != null) {
                sessionObserverJob?.cancel()
                sessionObserverJob = null
                val old = clientInstance
                clientInstance = null
                activeUrl = ""
                activeKey = ""
                managerScope.launch { runCatching { old?.close() } }
            }
            _sessionState.value = SupabaseSessionState.Unconfigured
            return
        }

        if (url == activeUrl && key == activeKey && clientInstance != null) {
            return
        }

        sessionObserverJob?.cancel()
        val previous = clientInstance
        managerScope.launch { runCatching { previous?.close() } }

        try {
            val newClient = createSupabaseClient(
                supabaseUrl = url,
                supabaseKey = key
            ) {
                install(Auth)
                install(Postgrest)
            }
            clientInstance = newClient
            activeUrl = url
            activeKey = key
            _sessionState.value = SupabaseSessionState.Initializing

            sessionObserverJob = managerScope.launch {
                newClient.auth.sessionStatus.collectLatest { status ->
                    when (status) {
                        is SessionStatus.Initializing -> {
                            _sessionState.value = SupabaseSessionState.Initializing
                        }

                        is SessionStatus.Authenticated -> {
                            val user = status.session.user
                            val uid = user?.id.orEmpty()
                            if (uid.isNotBlank()) {
                                val email = user?.email?.takeIf { it.isNotBlank() }
                                val anonymous = email == null
                                _sessionState.value = SupabaseSessionState.Authenticated(
                                    userId = uid,
                                    email = email,
                                    isAnonymous = anonymous
                                )
                            } else {
                                _sessionState.value = SupabaseSessionState.Unauthenticated
                            }
                        }

                        is SessionStatus.NotAuthenticated -> {
                            _sessionState.value = SupabaseSessionState.Unauthenticated
                        }

                        is SessionStatus.RefreshFailure -> {
                            Log.w(TAG, "Supabase session refresh failure: ${status.cause}")
                            val cachedUser = newClient.auth.currentUserOrNull()
                            if (cachedUser != null && cachedUser.id.isNotBlank()) {
                                val email = cachedUser.email?.takeIf { it.isNotBlank() }
                                _sessionState.value = SupabaseSessionState.Authenticated(
                                    userId = cachedUser.id,
                                    email = email,
                                    isAnonymous = email == null
                                )
                            } else {
                                _sessionState.value = SupabaseSessionState.Unauthenticated
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Supabase client", e)
            clientInstance = null
            activeUrl = ""
            activeKey = ""
            _sessionState.value = SupabaseSessionState.Unconfigured
        }
    }

    /**
     * Attempts Supabase anonymous guest sign-in first; automatically falls back to local
     * offline guest mode if Supabase is not configured, unreachable, or anonymous sign-in
     * is disabled in the Supabase dashboard.
     */
    suspend fun signInAsGuest(): GuestSignInOutcome {
        val client = clientInstance
            ?: return GuestSignInOutcome.LocalOfflineFallback(
                "Entered local Guest Mode. Connect Supabase in Profile Settings anytime for cloud sync."
            )
        return try {
            client.auth.signInAnonymously()
            val uid = client.auth.currentUserOrNull()?.id.orEmpty()
            if (uid.isNotBlank()) {
                _sessionState.value = SupabaseSessionState.Authenticated(
                    userId = uid,
                    email = null,
                    isAnonymous = true
                )
                GuestSignInOutcome.SupabaseAnonymous(uid)
            } else {
                GuestSignInOutcome.LocalOfflineFallback(
                    "Started in local Guest Mode. You can link an email account anytime in Profile."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Supabase anonymous sign-in unavailable; falling back to local mode: ${e.message}")
            GuestSignInOutcome.LocalOfflineFallback(
                "Started in local Guest Mode (offline fallback). Configure Supabase Anonymous Auth or link an email in Profile."
            )
        }
    }

    suspend fun signInWithEmail(emailInput: String, passwordInput: String): Result<Unit> {
        val client = clientInstance
            ?: return Result.failure(
                IllegalStateException("Supabase is not configured yet. Add your Supabase URL & Anon Key in Profile Settings (or tap Skip / Guest).")
            )
        val cleanEmail = emailInput.trim()
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (passwordInput.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }
        return try {
            client.auth.signInWith(Email) {
                email = cleanEmail
                password = passwordInput
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Email sign-in failed", e)
            Result.failure(IllegalStateException(formatAuthError(e, "Sign-in failed. Check your email and password.")))
        }
    }

    suspend fun signUpWithEmail(emailInput: String, passwordInput: String): Result<EmailSignUpOutcome> {
        val client = clientInstance
            ?: return Result.failure(
                IllegalStateException("Supabase is not configured yet. Add your Supabase URL & Anon Key in Profile Settings (or tap Skip / Guest).")
            )
        val cleanEmail = emailInput.trim()
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (passwordInput.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }
        return try {
            client.auth.signUpWith(Email) {
                email = cleanEmail
                password = passwordInput
            }
            val signedIn = client.auth.currentSessionOrNull() != null
            if (signedIn) {
                Result.success(EmailSignUpOutcome.SignedIn)
            } else {
                Result.success(EmailSignUpOutcome.ConfirmationRequired(cleanEmail))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Email sign-up failed", e)
            Result.failure(IllegalStateException(formatAuthError(e, "Could not create account. Please try again.")))
        }
    }

    suspend fun sendPasswordReset(emailInput: String): Result<Unit> {
        val client = clientInstance
            ?: return Result.failure(
                IllegalStateException("Supabase is not configured yet. Add your Supabase URL & Anon Key in Profile Settings first.")
            )
        val cleanEmail = emailInput.trim()
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        return try {
            client.auth.resetPasswordForEmail(cleanEmail)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Password reset failed", e)
            Result.failure(IllegalStateException(formatAuthError(e, "Could not send password reset email.")))
        }
    }

    /**
     * Links an email + password onto the currently signed-in anonymous Supabase user
     * so all existing Postgres rows keep the same `user_id` across reinstalls.
     */
    suspend fun linkAnonymousAccountWithEmail(emailInput: String, passwordInput: String): Result<String> {
        val client = clientInstance
            ?: return Result.failure(
                IllegalStateException("Supabase is not configured. Save your Supabase URL & Anon Key below first.")
            )
        val cleanEmail = emailInput.trim()
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (passwordInput.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }
        return try {
            client.auth.updateUser {
                email = cleanEmail
                password = passwordInput
            }
            val uid = client.auth.currentUserOrNull()?.id.orEmpty()
            if (uid.isNotBlank()) {
                _sessionState.value = SupabaseSessionState.Authenticated(
                    userId = uid,
                    email = cleanEmail,
                    isAnonymous = false
                )
            }
            Result.success("Account linked to $cleanEmail! Check your inbox if email verification is enabled.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Account link failed", e)
            Result.failure(IllegalStateException(formatAuthError(e, "Could not link email to guest account.")))
        }
    }

    suspend fun signOut() {
        val client = clientInstance ?: return
        try {
            client.auth.signOut()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Supabase sign-out warning: ${e.message}")
        } finally {
            _sessionState.value = SupabaseSessionState.Unauthenticated
        }
    }

    private fun formatAuthError(e: Exception, fallback: String): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("Invalid login credentials", ignoreCase = true) ->
                "Incorrect email or password. Please try again."
            msg.contains("User already registered", ignoreCase = true) ->
                "An account with this email already exists. Try Sign In instead."
            msg.contains("Email not confirmed", ignoreCase = true) ->
                "Please verify your email address from the confirmation link sent to your inbox."
            msg.contains("Unable to resolve host", ignoreCase = true) ||
                msg.contains("ConnectException", ignoreCase = true) ->
                "Unable to reach Supabase. Check your internet connection and Supabase URL."
            msg.isNotBlank() -> msg.lineSequence().first().take(160)
            else -> fallback
        }
    }
}
