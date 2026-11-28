package com.ilandlord.ai.repository

import android.app.Activity
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.ilandlord.ai.model.User
import com.ilandlord.ai.model.UserRole
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Handles Phone Number OTP Registration & Login for iLandlord AI.
 * Verifies +254 numbers during signup so each phone number gets exactly one free ad.
 */
class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val billingRepo: AdBillingRepository = AdBillingRepository()
) {

    /**
     * Step 1 of Phone Login: Sends an SMS OTP code to the user's +254 number.
     */
    fun sendOtpCode(
        activity: Activity,
        rawPhoneNumber: String,
        onCodeSent: (verificationId: String) -> Unit,
        onVerificationCompleted: (credential: PhoneAuthCredential) -> Unit,
        onVerificationFailed: (errorMessage: String) -> Unit
    ) {
        val formattedPhone = billingRepo.normalizeKenyanPhone(rawPhoneNumber)

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                onVerificationCompleted(credential)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                onVerificationFailed(e.localizedMessage ?: "SMS verification failed.")
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                onCodeSent(verificationId)
            }
        }

        val options = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(formattedPhone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
            .build()

        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    /**
     * Step 2 of Phone Login: Verifies the 6-digit SMS OTP and loads or creates the user's profile.
     */
    suspend fun verifyOtpAndSignIn(
        verificationId: String,
        smsCode: String,
        fullName: String,
        rawPhoneNumber: String,
        selectedRole: UserRole
    ): Result<User> {
        return try {
            val credential = PhoneAuthProvider.getCredential(verificationId, smsCode)
            signInWithCredential(credential, fullName, rawPhoneNumber, selectedRole)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Completes Firebase sign-in and saves the user's role (Tenant, Landlord, Plumber, Electrician).
     */
    suspend fun signInWithCredential(
        credential: PhoneAuthCredential,
        fullName: String,
        rawPhoneNumber: String,
        selectedRole: UserRole
    ): Result<User> {
        return try {
            val authResult = auth.signInWithCredential(credential).await()
            val uid = authResult.user?.uid ?: throw Exception("Authentication failed.")
            val formattedPhone = billingRepo.normalizeKenyanPhone(rawPhoneNumber)

            val userRef = db.collection("users").document(uid)
            val existingDoc = userRef.get().await()

            if (existingDoc.exists()) {
                val existingUser = existingDoc.toObject(User::class.java)
                    ?: throw Exception("Failed to load user profile.")
                Result.success(existingUser)
            } else {
                // Prevent users from self-assigning ADMIN during normal signup
                val safeRole = if (selectedRole == UserRole.ADMIN) UserRole.TENANT else selectedRole
                val newUser = User(
                    userId = uid,
                    fullName = fullName.trim(),
                    phoneNumber = formattedPhone,
                    role = safeRole,
                    freeAdClaimed = false
                )
                userRef.set(newUser).await()
                Result.success(newUser)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches the currently signed-in user's profile and role.
     */
    suspend fun getCurrentUser(): User? {
        val uid = auth.currentUser?.uid ?: return null
        val doc = db.collection("users").document(uid).get().await()
        return doc.toObject(User::class.java)
    }

    fun signOut() {
        auth.signOut()
    }
}
