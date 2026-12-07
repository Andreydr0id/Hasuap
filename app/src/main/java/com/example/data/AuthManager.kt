package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.core.LiveLogBuffer
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object AuthManager {

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    /**
     * Interactive Google Sign-In using GetSignInWithGoogleOption (strictly one option per request
     * for Android API 36 bottom sheet responsiveness).
     */
    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        missingConfigMessage: String,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit
    ) {
        val clientId = resolveWebClientId(context)
        if (clientId.isBlank()) {
            onAuthError(missingConfigMessage)
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            onAuthError("Activity context unavailable for Google Sign-In")
            return
        }
        val request = runCatching {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
        }.getOrElse { err ->
            onAuthError(err.localizedMessage ?: missingConfigMessage)
            return
        }

        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    LiveLogBuffer.i("Auth", "Interactive Google Sign-In succeeded")
                    onAuthSuccess()
                } else {
                    onAuthError("Unexpected credential type")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                LiveLogBuffer.w("Auth", "Google Sign-In cancelled by user or play services")
                onAuthCancelled()
            } catch (e: NoCredentialException) {
                Log.w("Auth", "No Google credentials found on device: ${e.message}", e)
                LiveLogBuffer.w("Auth", "No Google account available in Credential Manager")
                onAuthError(e.localizedMessage ?: "No Google account found on this device. Please add one in Android Settings.")
            } catch (t: Throwable) {
                Log.e("Auth", "Google Sign-In failed", t)
                LiveLogBuffer.e("Auth", "Google Sign-In error: ${t.localizedMessage}")
                onAuthError(t.localizedMessage ?: "Sign in failed")
            }
        }
    }

    /**
     * Sign-out executed inside NonCancellable so UI disposal does not interrupt cleanup.
     */
    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Throwable) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    runCatching { Firebase.auth.signOut() }
                    LiveLogBuffer.i("Auth", "User signed out")
                    onSignOutComplete()
                }
            }
        }
    }

    /**
     * Resolves the OAuth Web Client ID generated by the Google Services Gradle plugin without
     * hard-referencing R.string.default_web_client_id, allowing local-only / CI builds when
     * app/google-services.json is absent.
     */
    @Suppress("DiscouragedApi")
    private fun resolveWebClientId(context: Context): String = runCatching {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId != 0) context.getString(resId).trim() else ""
    }.getOrNull().orEmpty()
}
