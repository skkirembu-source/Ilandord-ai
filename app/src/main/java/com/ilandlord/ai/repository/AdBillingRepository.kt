package com.ilandlord.ai.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

enum class AdvertiserRole {
    LANDLORD,
    SERVICE_PROVIDER
}

data class BillingCheckResult(
    val normalizedPhone: String,
    val previousAdsCount: Int,
    val isFirstAdFree: Boolean,
    val amountDueKes: Int,
    val reason: String
)

class AdBillingRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    companion object {
        // Pricing in Kenyan Shillings (KES) - adjust as needed
        const val LANDLORD_REPEAT_AD_FEE_KES = 500
        const val SERVICE_PROVIDER_REPEAT_AD_FEE_KES = 300
        const val FEATURED_AD_ADDON_KES = 200
    }

    /**
     * Normalizes Kenyan phone numbers into standard 2547XXXXXXXX or 2541XXXXXXXX format
     * so users cannot bypass the 1-free-ad limit using 07..., +254..., or spaces.
     */
    fun normalizePhoneNumber(rawPhone: String): String {
        val digitsOnly = rawPhone.replace(Regex("[^0-9]"), "")
        return when {
            digitsOnly.startsWith("254") && digitsOnly.length == 12 -> digitsOnly
            digitsOnly.startsWith("0") && digitsOnly.length == 10 -> "254" + digitsOnly.substring(1)
            (digitsOnly.startsWith("7") || digitsOnly.startsWith("1")) && digitsOnly.length == 9 -> "254$digitsOnly"
            else -> digitsOnly
        }
    }

    /**
     * Checks how many ads have already been posted with this phone number
     * and calculates whether the current ad is free or requires payment.
     */
    suspend fun evaluateAdFee(
        rawPhone: String,
        role: AdvertiserRole,
        isFeatured: Boolean = false
    ): Result<BillingCheckResult> {
        return try {
            val normalizedPhone = normalizePhoneNumber(rawPhone)
            if (normalizedPhone.length < 12) {
                return Result.failure(IllegalArgumentException("Enter a valid Kenyan phone number (e.g., 0712345678)."))
            }

            val usageDoc = firestore.collection("phone_ad_usage")
                .document(normalizedPhone)
                .get()
                .await()

            val previousCount = usageDoc.getLong("totalAdsPosted")?.toInt() ?: 0
            val isFirstAd = previousCount == 0

            val baseFee = if (isFirstAd) {
                0
            } else {
                when (role) {
                    AdvertiserRole.LANDLORD -> LANDLORD_REPEAT_AD_FEE_KES
                    AdvertiserRole.SERVICE_PROVIDER -> SERVICE_PROVIDER_REPEAT_AD_FEE_KES
                }
            }

            val featuredFee = if (isFeatured) FEATURED_AD_ADDON_KES else 0
            val totalDue = baseFee + featuredFee

            val message = when {
                isFirstAd && !isFeatured -> "First advertisement is FREE."
                isFirstAd && isFeatured -> "First advertisement is FREE (+ KES $featuredFee for Featured placement)."
                else -> "Repeat advertisement fee applies (Previous ads: $previousCount)."
            }

            Result.success(
                BillingCheckResult(
                    normalizedPhone = normalizedPhone,
                    previousAdsCount = previousCount,
                    isFirstAdFree = isFirstAd && !isFeatured,
                    amountDueKes = totalDue,
                    reason = message
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Records a newly posted ad against the normalized phone number
     * and sets the ad's billing/payment status in Firestore.
     */
    suspend fun registerAdBilling(
        adId: String,
        collectionName: String, // e.g., "properties" or "service_providers"
        rawPhone: String,
        amountDueKes: Int,
        mpesaReceiptNumber: String? = null
    ): Result<Unit> {
        return try {
            val normalizedPhone = normalizePhoneNumber(rawPhone)
            val isPaidOrFree = amountDueKes == 0 || !mpesaReceiptNumber.isNullOrBlank()
            val paymentStatus = when {
                amountDueKes == 0 -> "FREE_FIRST_AD"
                !mpesaReceiptNumber.isNullOrBlank() -> "PAID"
                else -> "PENDING_PAYMENT"
            }

            // 1. Update payment fields on the listing itself
            val adBillingUpdate = hashMapOf<String, Any>(
                "ownerPhoneNormalized" to normalizedPhone,
                "billingAmountKes" to amountDueKes,
                "paymentStatus" to paymentStatus,
                "isApproved" to false // Admin dashboard approves after verifying payment/details
            )
            if (!mpesaReceiptNumber.isNullOrBlank()) {
                adBillingUpdate["mpesaReceipt"] = mpesaReceiptNumber
            }

            firestore.collection(collectionName)
                .document(adId)
                .set(adBillingUpdate, SetOptions.merge())
                .await()

            // 2. Increment ad counter for this phone number if free or already paid
            if (isPaidOrFree) {
                val usageRef = firestore.collection("phone_ad_usage").document(normalizedPhone)
                firestore.runTransaction { transaction ->
                    val snapshot = transaction.get(usageRef)
                    val currentCount = snapshot.getLong("totalAdsPosted") ?: 0L
                    transaction.set(
                        usageRef,
                        mapOf(
                            "normalizedPhone" to normalizedPhone,
                            "totalAdsPosted" to currentCount + 1,
                            "lastAdId" to adId,
                            "updatedAt" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
                }.await()
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Called once M-Pesa Daraja STK Push callback confirms payment.
     */
    suspend fun markAdAsPaid(
        adId: String,
        collectionName: String,
        rawPhone: String,
        mpesaReceiptNumber: String
    ): Result<Unit> {
        return registerAdBilling(
            adId = adId,
            collectionName = collectionName,
            rawPhone = rawPhone,
            amountDueKes = 1, // Non-zero triggers PAID status when receipt is present
            mpesaReceiptNumber = mpesaReceiptNumber
        )
    }
    // --- Compatibility methods for AuthRepository & PostAdScreen ---

    fun normalizeKenyanPhone(rawPhone: String): String {
        return normalizePhoneNumber(rawPhone)
    }

    suspend fun hasUsedFreeAd(rawPhone: String): Boolean {
        return try {
            val normalizedPhone = normalizePhoneNumber(rawPhone)
            val usageDoc = firestore.collection("phone_ad_usage")
                .document(normalizedPhone)
                .get()
                .await()
            val previousCount = usageDoc.getLong("totalAdsPosted")?.toInt() ?: 0
            previousCount > 0
        } catch (e: Exception) {
            false
        }
    }

    suspend fun calculateLandlordFeeKes(rawPhone: String, isFeatured: Boolean = false): Double {
        val usedFree = hasUsedFreeAd(rawPhone)
        val base = if (usedFree) 150.0 else 0.0
        val boost = if (isFeatured) 300.0 else 0.0
        return base + boost
    }

    suspend fun calculateServiceFeeKes(rawPhone: String, isFeatured: Boolean = false): Double {
        val usedFree = hasUsedFreeAd(rawPhone)
        val base = if (usedFree) 100.0 else 0.0
        val boost = if (isFeatured) 300.0 else 0.0
        return base + boost
    }
}
