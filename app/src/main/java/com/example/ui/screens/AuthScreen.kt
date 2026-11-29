package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.UserProfileRepository
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val AUTH_TAG = "Auth"

enum class SignUpTab {
    GMAIL,
    MOBILE
}

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val profileRepository = remember(context) { UserProfileRepository(context.applicationContext) }

    var selectedTab by rememberSaveable { mutableStateOf(SignUpTab.GMAIL) }
    var isCheckingAutoSignIn by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var infoMessage by rememberSaveable { mutableStateOf<String?>(null) }

    var fullName by rememberSaveable { mutableStateOf("") }
    var phoneNumberInput by rememberSaveable { mutableStateOf("+251") }
    var otpCodeInput by rememberSaveable { mutableStateOf("") }
    var verificationId by rememberSaveable { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            profileRepository = profileRepository,
            scope = scope,
            onAuthSuccess = {
                isCheckingAutoSignIn = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                isCheckingAutoSignIn = false
            }
        )
    }

    val overlayColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_app_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            overlayColor.copy(alpha = 0.72f),
                            overlayColor.copy(alpha = 0.62f),
                            overlayColor.copy(alpha = 0.88f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier.size(72.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = stringResource(R.string.app_name),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(16.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "ሰላም ድምፅ • Selam Voice",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "መጀመሪያ በGmail ወይም በስልክ ቁጥር ይመዝገቡ\nFirst sign up with Gmail or Mobile Number",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = selectedTab == SignUpTab.GMAIL,
                            onClick = {
                                selectedTab = SignUpTab.GMAIL
                                errorMessage = null
                                infoMessage = null
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Email,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text("Gmail (Google)") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("auth_tab_gmail")
                        )
                        FilterChip(
                            selected = selectedTab == SignUpTab.MOBILE,
                            onClick = {
                                selectedTab = SignUpTab.MOBILE
                                errorMessage = null
                                infoMessage = null
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.PhoneAndroid,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text("Mobile Number") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("auth_tab_mobile")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (isCheckingAutoSignIn) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Checking existing account...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (selectedTab == SignUpTab.GMAIL) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "በGmail መለያ ይግቡ ወይም ይመዝገቡ",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "One tap connects your Gmail account safely and syncs your Selam Voice profile.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    errorMessage = null
                                    infoMessage = null
                                    isLoading = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        profileRepository = profileRepository,
                                        scope = scope,
                                        onAuthSuccess = {
                                            isLoading = false
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        onAuthCancelled = {
                                            isLoading = false
                                        }
                                    )
                                },
                                enabled = !isLoading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("gmail_sign_in_button")
                            ) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountCircle,
                                        contentDescription = stringResource(R.string.cd_sign_in_gmail)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Continue with Gmail • በGmail ይግቡ",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "በስልክ ቁጥር ይመዝገቡ • Mobile Number OTP",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text("ስም / Full Name (Optional)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("phone_signup_name_input")
                            )

                            OutlinedTextField(
                                value = phoneNumberInput,
                                onValueChange = { phoneNumberInput = it },
                                label = { Text("ስልክ ቁጥር / Mobile Number (+251...)") },
                                placeholder = { Text("+251911223344") },
                                singleLine = true,
                                enabled = verificationId == null && !isLoading,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                leadingIcon = {
                                    Icon(Icons.Rounded.PhoneAndroid, contentDescription = null)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("phone_signup_number_input")
                            )

                            if (verificationId == null) {
                                Button(
                                    onClick = {
                                        val normalized = normalizePhoneE164(phoneNumberInput)
                                        if (normalized == null) {
                                            errorMessage = "እባክዎ ትክክለኛ የስልክ ቁጥር ከሀገር ኮድ ጋር ያስገቡ (e.g. +251911223344)።"
                                            return@Button
                                        }
                                        if (activity == null) {
                                            errorMessage = "Phone verification requires an active screen."
                                            return@Button
                                        }
                                        phoneNumberInput = normalized
                                        errorMessage = null
                                        infoMessage = null
                                        isLoading = true

                                        startPhoneVerification(
                                            phoneNumber = normalized,
                                            activity = activity,
                                            resendToken = null,
                                            callbacks = buildPhoneAuthCallbacks(
                                                scope = scope,
                                                profileRepository = profileRepository,
                                                preferredName = fullName,
                                                phoneNumber = normalized,
                                                onAutoVerified = {
                                                    isLoading = false
                                                    onAuthSuccess()
                                                },
                                                onCodeSent = { verId, token ->
                                                    isLoading = false
                                                    verificationId = verId
                                                    resendToken = token
                                                    infoMessage = "የ6 አሃዝ ማረጋገጫ ኮድ ወደ $normalized ተልኳል • Verification code sent."
                                                },
                                                onError = { msg ->
                                                    isLoading = false
                                                    errorMessage = msg
                                                }
                                            )
                                        )
                                    },
                                    enabled = !isLoading,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("send_otp_button")
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Sms,
                                            contentDescription = stringResource(R.string.cd_send_otp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Send OTP Code • ኮድ ላክ",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = otpCodeInput,
                                    onValueChange = { input ->
                                        otpCodeInput = input.filter { it.isDigit() }.take(6)
                                    },
                                    label = { Text("የSMS ኮድ / 6-Digit OTP Code") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("phone_otp_input")
                                )

                                Button(
                                    onClick = {
                                        val code = otpCodeInput.trim()
                                        val verId = verificationId
                                        if (verId.isNullOrBlank() || code.length < 6) {
                                            errorMessage = "እባክዎ ባለ 6 አሃዝ ኮድ ያስገቡ (Enter 6-digit SMS code)።"
                                            return@Button
                                        }
                                        errorMessage = null
                                        isLoading = true
                                        val credential = PhoneAuthProvider.getCredential(verId, code)
                                        scope.launch {
                                            try {
                                                withContext(NonCancellable) {
                                                    Firebase.auth.signInWithCredential(credential).await()
                                                    profileRepository.upsertSignedInUserProfile(
                                                        authMethod = "PHONE",
                                                        preferredDisplayName = fullName.takeIf { it.isNotBlank() },
                                                        extraPhoneNumber = phoneNumberInput
                                                    )
                                                }
                                                isLoading = false
                                                onAuthSuccess()
                                            } catch (e: Exception) {
                                                isLoading = false
                                                errorMessage = e.localizedMessage
                                                    ?: "ኮዱ ትክክል አይደለም • Invalid verification code."
                                            }
                                        }
                                    },
                                    enabled = !isLoading,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("verify_otp_button")
                                ) {
                                    if (isLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.VerifiedUser,
                                            contentDescription = stringResource(R.string.cd_verify_otp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Verify & Sign Up • አረጋግጥ",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    TextButton(
                                        onClick = {
                                            verificationId = null
                                            otpCodeInput = ""
                                            errorMessage = null
                                            infoMessage = null
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text("Change Number")
                                    }
                                    if (activity != null && resendToken != null) {
                                        OutlinedButton(
                                            onClick = {
                                                errorMessage = null
                                                isLoading = true
                                                startPhoneVerification(
                                                    phoneNumber = phoneNumberInput,
                                                    activity = activity,
                                                    resendToken = resendToken,
                                                    callbacks = buildPhoneAuthCallbacks(
                                                        scope = scope,
                                                        profileRepository = profileRepository,
                                                        preferredName = fullName,
                                                        phoneNumber = phoneNumberInput,
                                                        onAutoVerified = {
                                                            isLoading = false
                                                            onAuthSuccess()
                                                        },
                                                        onCodeSent = { verId, token ->
                                                            isLoading = false
                                                            verificationId = verId
                                                            resendToken = token
                                                            infoMessage = "Code resent to $phoneNumberInput"
                                                        },
                                                        onError = { msg ->
                                                            isLoading = false
                                                            errorMessage = msg
                                                        }
                                                    )
                                                )
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text("Resend Code")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!infoMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = infoMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "✨ \"ቀስ በቀስ እንቁላል በእግሩ ይሄዳል፤ አዲስ ቀን አዲስ ተስፋ ነው።\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}

private fun normalizePhoneE164(raw: String): String? {
    val cleaned = raw.trim().replace(" ", "").replace("-", "")
    if (cleaned.startsWith("+")) {
        val digits = cleaned.drop(1)
        if (digits.all { it.isDigit() } && digits.length in 7..15) {
            return "+$digits"
        }
        return null
    }
    if (cleaned.startsWith("0") && cleaned.length == 10 && cleaned.all { it.isDigit() }) {
        // Ethiopian local format 09... or 07... -> +251...
        return "+251" + cleaned.drop(1)
    }
    return null
}

private fun startPhoneVerification(
    phoneNumber: String,
    activity: Activity,
    resendToken: PhoneAuthProvider.ForceResendingToken?,
    callbacks: PhoneAuthProvider.OnVerificationStateChangedCallbacks
) {
    val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
        .setPhoneNumber(phoneNumber)
        .setTimeout(60L, TimeUnit.SECONDS)
        .setActivity(activity)
        .setCallbacks(callbacks)
    if (resendToken != null) {
        builder.setForceResendingToken(resendToken)
    }
    PhoneAuthProvider.verifyPhoneNumber(builder.build())
}

private fun buildPhoneAuthCallbacks(
    scope: CoroutineScope,
    profileRepository: UserProfileRepository,
    preferredName: String,
    phoneNumber: String,
    onAutoVerified: () -> Unit,
    onCodeSent: (String, PhoneAuthProvider.ForceResendingToken) -> Unit,
    onError: (String) -> Unit
): PhoneAuthProvider.OnVerificationStateChangedCallbacks {
    return object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
            scope.launch {
                try {
                    withContext(NonCancellable) {
                        Firebase.auth.signInWithCredential(credential).await()
                        profileRepository.upsertSignedInUserProfile(
                            authMethod = "PHONE",
                            preferredDisplayName = preferredName.takeIf { it.isNotBlank() },
                            extraPhoneNumber = phoneNumber
                        )
                    }
                    onAutoVerified()
                } catch (e: Exception) {
                    Log.e(AUTH_TAG, "Phone auto-verification sign-in failed", e)
                    onError(e.localizedMessage ?: "Phone sign-in failed.")
                }
            }
        }

        override fun onVerificationFailed(e: FirebaseException) {
            Log.e(AUTH_TAG, "Phone verification failed", e)
            val msg = if (e is FirebaseAuthException && e.errorCode == "ERROR_OPERATION_NOT_ALLOWED") {
                "በFirebase Console ውስጥ የPhone Sign-In አገልግሎት ገና አልተከፈተም። እባክዎ አሁን በGmail ይቀጥሉ ወይም በFirebase Console -> Authentication -> Sign-in method -> Phone ያብሩ።"
            } else {
                e.localizedMessage ?: "SMS verification failed. Please check the number or use Gmail."
            }
            onError(msg)
        }

        override fun onCodeSent(
            verificationId: String,
            token: PhoneAuthProvider.ForceResendingToken
        ) {
            onCodeSent(verificationId, token)
        }
    }
}

private fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    profileRepository: UserProfileRepository,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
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

    scope.launch {
        try {
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                withContext(NonCancellable) {
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    profileRepository.upsertSignedInUserProfile(authMethod = "GOOGLE")
                }
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

private fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    profileRepository: UserProfileRepository,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val activity = context as? Activity
    if (activity == null) {
        onAuthError("Unable to launch Google Sign-In without an Activity.")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                withContext(NonCancellable) {
                    Firebase.auth.signInWithCredential(
                        GoogleAuthProvider.getCredential(token, null)
                    ).await()
                    profileRepository.upsertSignedInUserProfile(authMethod = "GOOGLE")
                }
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned by Google.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Gmail Sign-In failed")
        }
    }
}
