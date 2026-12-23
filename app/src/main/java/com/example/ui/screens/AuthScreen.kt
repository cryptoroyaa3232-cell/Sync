package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.model.AppLanguage
import com.example.ui.components.FocusCard
import com.example.ui.components.FocusStatusBadge
import com.example.ui.components.FocusSurfaceBackground
import com.example.ui.theme.FocusRadius
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGlassTokens
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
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

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveWebClientId(context: Context): String =
    context.getString(R.string.default_web_client_id)

private var activeCredentialJob: Job? = null

internal fun classifyGoogleSignInError(
    rawMessage: String,
    isCancellation: Boolean,
    elapsedMs: Long,
    isFa: Boolean
): String {
    val msg = rawMessage.trim()
    return when {
        msg.contains("Error 403", ignoreCase = true) ||
            msg.contains("Json conversion failed", ignoreCase = true) ||
            msg.contains("<!DOCTYPE html", ignoreCase = true) -> {
            if (isFa) {
                "سرویس ورود گوگل پاسخ 403 (محدودیت شبکه/IP) برگرداند. لطفاً با اینترنت آزاد یا VPN معتبر دوباره تلاش کنید یا با حالت آفلاین ادامه دهید."
            } else {
                "Google Auth returned HTTP 403 (network/region restriction). Please try a clean network or VPN, or continue offline."
            }
        }
        msg.contains("28436") ||
            msg.contains("temporarily blocked", ignoreCase = true) ||
            msg.contains("caller has been blocked", ignoreCase = true) -> {
            if (isFa) {
                "گوگل پلی به‌دلیل تلاش‌های متوالی، ورود را موقتاً محدود کرده است (خطای 28436). لطفاً چند دقیقه صبر کنید و دوباره امتحان کنید."
            } else {
                "Google Play Services temporarily blocked sign-in after repeated prompts (28436). Please wait a few minutes and try again."
            }
        }
        msg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            msg.contains(": 10") ||
            msg.contains("28444") ||
            msg.contains("28433") ||
            msg.contains("mismatch", ignoreCase = true) -> {
            if (isFa) {
                "عدم تطابق امضای APK با فایربیس (SHA-1). اثرانگشت امضای این نسخه در پنل فایربیس ثبت نشده است؛ برای ورود با گوگل آن را ثبت کنید یا فعلاً آفلاین ادامه دهید."
            } else {
                "Google Sign-In signature mismatch (SHA-1 not registered for this APK signing key). Register this build's SHA-1 in Firebase or continue offline."
            }
        }
        msg.contains("no provider", ignoreCase = true) ||
            msg.contains("unsupported", ignoreCase = true) ||
            msg.contains("not available", ignoreCase = true) ||
            msg.contains("play services", ignoreCase = true) -> {
            if (isFa) {
                "سرویس‌های گوگل پلی روی این دستگاه در دسترس یا به‌روز نیستند. آن را به‌روزرسانی کنید یا از حالت آفلاین استفاده کنید."
            } else {
                "Google Play Services is unavailable or outdated on this device. Update it or continue offline."
            }
        }
        msg.contains("NETWORK_ERROR", ignoreCase = true) ||
            msg.contains("Unable to resolve host", ignoreCase = true) ||
            msg.contains("timeout", ignoreCase = true) -> {
            if (isFa) {
                "خطای شبکه هنگام اتصال به سرورهای گوگل. اینترنت یا DNS دستگاه را بررسی کنید."
            } else {
                "Network error while contacting Google servers. Check your internet connection or DNS."
            }
        }
        isCancellation && elapsedMs < 900L -> {
            if (isFa) {
                "پنجره انتخاب حساب گوگل توسط سیستم فوراً بسته شد. احتمالاً اثرانگشت امضای APK (SHA-1) در فایربیس ثبت نشده یا سرویس‌های گوگل پلی روی این گوشی محدود/قدیمی است."
            } else {
                "Google account picker was closed immediately by the system. This usually means the APK's SHA-1 isn't registered in Firebase or Google Play Services rejected the prompt."
            }
        }
        isCancellation -> {
            if (isFa) "ورود لغو شد. برای ادامه یک حساب انتخاب کنید." else "Sign-in cancelled. Choose an account to continue."
        }
        else -> msg.ifBlank { if (isFa) "ورود با گوگل ناموفق بود." else "Sign in failed." }
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit
) {
    if (FirebaseApp.getApps(context).isEmpty()) {
        onUnauthenticated()
        return
    }
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    if (activeCredentialJob?.isActive == true) {
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId.isBlank()) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    activeCredentialJob = scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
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

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    noCredentialsMessage: String,
    isFa: Boolean = true,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: (String?) -> Unit
) {
    val activity = context.findActivity() ?: run {
        onAuthError(if (isFa) "اجرای ورود با گوگل ممکن نیست." else "Unable to launch Google Sign-In without an Activity context")
        return
    }
    if (FirebaseApp.getApps(context).isEmpty()) {
        onAuthError(if (isFa) "تنظیمات فایربیس یافت نشد. فعلاً با حالت آفلاین ادامه دهید." else "Firebase is not configured (missing google-services.json). Continue offline.")
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId.isBlank()) {
        onAuthError(if (isFa) "شناسه ورود گوگل تنظیم نشده است." else "Google Sign-In is not configured: missing Web OAuth client ID.")
        return
    }

    // Cancel any overlapping auto-sign-in attempt so CredentialManager does not abort our manual click.
    val hadActiveRequest = activeCredentialJob?.isActive == true
    activeCredentialJob?.cancel()

    activeCredentialJob = scope.launch {
        if (hadActiveRequest) {
            delay(150L)
        }
        val primaryOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val primaryRequest = GetCredentialRequest.Builder()
            .addCredentialOption(primaryOption)
            .build()

        val attemptStart = System.currentTimeMillis()
        var lastError: Exception? = null
        var lastElapsed = 0L
        var lastWasCancel = false

        suspend fun finishWithCredential(cred: androidx.credentials.Credential): Boolean {
            return if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
                true
            } else {
                onAuthError(if (isFa) "نوع اعتبارنامه‌ی دریافتی نامعتبر است." else "Unexpected credential type")
                true
            }
        }

        val shouldFallback: Boolean = try {
            val cred = credentialManager.getCredential(activity, primaryRequest).credential
            finishWithCredential(cred)
            false
        } catch (e: GetCredentialCancellationException) {
            lastElapsed = System.currentTimeMillis() - attemptStart
            lastError = e
            lastWasCancel = true
            // Immediate cancellation before the account picker could be displayed -> retry once with GetGoogleIdOption
            lastElapsed < 1_200L
        } catch (e: NoCredentialException) {
            lastElapsed = System.currentTimeMillis() - attemptStart
            lastError = e
            true
        } catch (e: GetCredentialUnsupportedException) {
            lastElapsed = System.currentTimeMillis() - attemptStart
            lastError = e
            true
        } catch (e: GetCredentialProviderConfigurationException) {
            lastElapsed = System.currentTimeMillis() - attemptStart
            lastError = e
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Primary Google Sign-In failed", e)
            lastElapsed = System.currentTimeMillis() - attemptStart
            lastError = e
            false
        }

        if (shouldFallback) {
            val fallbackOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()
            val fallbackRequest = GetCredentialRequest.Builder()
                .addCredentialOption(fallbackOption)
                .build()
            val fallbackStart = System.currentTimeMillis()
            try {
                val cred = credentialManager.getCredential(activity, fallbackRequest).credential
                finishWithCredential(cred)
                return@launch
            } catch (e: NoCredentialException) {
                Log.w("Auth", "No Google credentials available in fallback: ${e.message}")
                onAuthError(noCredentialsMessage)
                return@launch
            } catch (e: GetCredentialCancellationException) {
                lastElapsed = System.currentTimeMillis() - fallbackStart
                lastError = e
                lastWasCancel = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Auth", "Fallback Google Sign-In failed", e)
                lastElapsed = System.currentTimeMillis() - fallbackStart
                lastError = e
                lastWasCancel = false
            }
        }

        val err = lastError
        if (err != null) {
            val raw = err.localizedMessage ?: err.message.orEmpty()
            Log.w("Auth", "Google Sign-In did not complete (cancel=$lastWasCancel, elapsed=${lastElapsed}ms): $raw")
            val classified = classifyGoogleSignInError(raw, isCancellation = lastWasCancel, elapsedMs = lastElapsed, isFa = isFa)
            if (lastWasCancel && lastElapsed >= 900L && raw.isBlank()) {
                onAuthCancelled(classified)
            } else if (lastWasCancel) {
                onAuthCancelled(classified)
            } else {
                onAuthError(classified)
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
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun AuthScreen(
    onToggleLanguage: (AppLanguage) -> Unit,
    onAuthSuccess: () -> Unit,
    onContinueOffline: () -> Unit = {}
) {
    val tokens = LocalGlassTokens.current
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current
    val isFa = lang == AppLanguage.FA
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    // Auto sign-in runs once at app startup in MainActivity to avoid colliding with manual taps.

    val glowColor = tokens.ambientPrimary

    FocusSurfaceBackground(
        modifier = Modifier.drawBehind {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor, Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.22f),
                    radius = size.minDimension * 0.65f
                ),
                center = Offset(size.width * 0.5f, size.height * 0.22f),
                radius = size.minDimension * 0.65f
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FocusStatusBadge(
                    text = if (isFa) "English" else "فارسی",
                    color = tokens.primary,
                    icon = Icons.Rounded.Language,
                    onClick = {
                        onToggleLanguage(if (isFa) AppLanguage.EN else AppLanguage.FA)
                    },
                    modifier = Modifier.testTag("auth_language_toggle")
                )
            }

            Column(
                modifier = Modifier.widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                com.example.ui.components.SyncBrandMark(
                    size = 76.dp,
                    contentDescription = strings.appName
                )

                Text(
                    text = strings.appName,
                    style = MaterialTheme.typography.displaySmall,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.tagline,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.primary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = strings.authSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center
                )

                // Compact highlight row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AuthHighlightChip(
                        icon = Icons.Rounded.Shield,
                        label = if (isFa) "مسدودسازی فوری" else "Instant Block",
                        modifier = Modifier.weight(1f)
                    )
                    AuthHighlightChip(
                        icon = Icons.Rounded.Devices,
                        label = if (isFa) "چنددستگاهی" else "Multi-Device",
                        modifier = Modifier.weight(1f)
                    )
                    AuthHighlightChip(
                        icon = Icons.Rounded.Sync,
                        label = if (isFa) "حالت آفلاین" else "Offline Ready",
                        modifier = Modifier.weight(1f)
                    )
                }

                FocusCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = FocusRadius.hero,
                    contentPadding = 22.dp
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Button(
                            onClick = {
                                errorText = null
                                isLoading = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    noCredentialsMessage = if (isFa) {
                                        "هیچ حساب گوگلی روی این دستگاه یافت نشد یا امضای برنامه ثبت نشده است. لطفاً یک حساب گوگل در تنظیمات دستگاه اضافه کنید یا با حالت آفلاین ادامه دهید."
                                    } else {
                                        "No Google account is available on this device, or the app signing key isn't registered yet. Add a Google account in device Settings or continue offline."
                                    },
                                    isFa = isFa,
                                    onAuthSuccess = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isLoading = false
                                        errorText = msg
                                    },
                                    onAuthCancelled = { detail ->
                                        isLoading = false
                                        errorText = detail ?: strings.authCancelled
                                    }
                                )
                            },
                            enabled = !isLoading,
                            shape = RoundedCornerShape(FocusRadius.pill),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = tokens.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("login_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text(
                                    strings.signInWithGoogle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onContinueOffline,
                            enabled = !isLoading,
                            shape = RoundedCornerShape(FocusRadius.pill),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("continue_offline_button")
                        ) {
                            Text(
                                text = strings.continueOffline,
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary
                            )
                        }

                        Text(
                            text = strings.offlineLocalHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        if (!errorText.isNullOrBlank()) {
                            Text(
                                text = errorText!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.danger,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = tokens.textSecondary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(14.dp)
                    )
                    Text(
                        text = strings.privacyPromise,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AuthHighlightChip(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(FocusRadius.lg))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tokens.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textPrimary,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}
