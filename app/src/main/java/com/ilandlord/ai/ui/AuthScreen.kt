package com.ilandlord.ai.ui

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ilandlord.ai.model.User
import com.ilandlord.ai.model.UserRole
import com.ilandlord.ai.repository.AuthRepository
import kotlinx.coroutines.launch

/**
 * Phone OTP Registration & Login Screen for iLandlord AI.
 * Supports Tenant, Landlord, Plumber, and Electrician onboarding.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(
    authRepository: AuthRepository = remember { AuthRepository() },
    onAuthSuccess: (User) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val coroutineScope = rememberCoroutineScope()

    var fullName by remember { mutableStateOf("") }
    var phoneNumber by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.TENANT) }
    var otpCode by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf<String?>(null) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val availableRoles = listOf(
        UserRole.TENANT to "Tenant (Find House)",
        UserRole.LANDLORD to "Landlord (Post House)",
        UserRole.PLUMBER to "Plumber",
        UserRole.ELECTRICIAN to "Electrician"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "iLandlord AI",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Houses, Plumbers & Electricians Near You",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(32.dp))

        if (verificationId == null) {
            // STEP 1: Enter Details, Choose Role & Request SMS OTP
            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Full Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = phoneNumber,
                onValueChange = { phoneNumber = it },
                label = { Text("Phone Number (e.g. 0712345678)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "I am registering as a:",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.align(Alignment.Start)
            )

            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                availableRoles.forEach { (role, label) ->
                    FilterChip(
                        selected = (selectedRole == role),
                        onClick = { selectedRole = role },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (fullName.isBlank() || phoneNumber.length < 9) {
                        errorMessage = "Please enter your full name and valid Kenyan phone number."
                        return@Button
                    }
                    if (activity == null) {
                        errorMessage = "Unable to start SMS verification on this screen."
                        return@Button
                    }

                    isLoading = true
                    errorMessage = null

                    authRepository.sendOtpCode(
                        activity = activity,
                        rawPhoneNumber = phoneNumber,
                        onCodeSent = { verId ->
                            isLoading = false
                            verificationId = verId
                        },
                        onVerificationCompleted = { credential ->
                            coroutineScope.launch {
                                val result = authRepository.signInWithCredential(
                                    credential, fullName, phoneNumber, selectedRole
                                )
                                isLoading = false
                                result.onSuccess { onAuthSuccess(it) }
                                    .onFailure { errorMessage = it.localizedMessage }
                            }
                        },
                        onVerificationFailed = { err ->
                            isLoading = false
                            errorMessage = err
                        }
                    )
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Send SMS Verification Code")
                }
            }
        } else {
            // STEP 2: Verify 6-Digit SMS OTP Code
            Text(
                text = "Enter the 6-digit SMS code sent to $phoneNumber",
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = otpCode,
                onValueChange = { if (it.length <= 6) otpCode = it },
                label = { Text("6-Digit OTP Code") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    val verId = verificationId ?: return@Button
                    if (otpCode.length < 6) {
                        errorMessage = "Enter the full 6-digit code."
                        return@Button
                    }

                    isLoading = true
                    errorMessage = null

                    coroutineScope.launch {
                        val result = authRepository.verifyOtpAndSignIn(
                            verificationId = verId,
                            smsCode = otpCode,
                            fullName = fullName,
                            rawPhoneNumber = phoneNumber,
                            selectedRole = selectedRole
                        )
                        isLoading = false
                        result.onSuccess { onAuthSuccess(it) }
                            .onFailure { errorMessage = it.localizedMessage ?: "Invalid OTP code." }
                    }
                },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text("Verify & Continue")
                }
            }

            TextButton(
                onClick = {
                    verificationId = null
                    otpCode = ""
                    errorMessage = null
                },
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text("Change Phone Number")
            }
        }

        errorMessage?.let { msg ->
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = msg,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
