package com.ilandlord.ai.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.ilandlord.ai.model.AdPaymentRecord
import com.ilandlord.ai.model.ListingStatus
import com.ilandlord.ai.model.PropertyListing
import com.ilandlord.ai.model.ServiceProviderAd
import kotlinx.coroutines.tasks.await

/**
 * Enforces iLandlord AI's core business rules:
 * - 1st advertisement per phone number is FREE.
 * - Repeat advertisements cost KES 150 for Landlords and KES 100 for Service Providers.
 * - Optional Featured boost costs an extra KES 300.
 */
class AdBillingRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    companion object {
        const val LANDLORD_REPEAT_FEE_KES = 150.0
        const val SERVICE_REPEAT_FEE_KES = 100.0
        const val FEATURED_BOOST_FEE_KES = 300.0
    }

    /**
     * Normalizes Kenyan numbers (e.g., 0712345678 or 0112345678 -> +254712345678)
     * so users cannot bypass the 1-free-ad limit by changing number formats.
     */
    fun normalizeKenyanPhone(rawPhone: String): String {
        val digits = rawPhone.replace(Regex("[^0-9]"), "")
        return when {
            digits.startsWith("254") && digits.length == 12 -> "+$digits"
            (digits.startsWith("07") || digits.startsWith("01")) && digits.length == 10 -> "+254${digits.substring(1)}"
            (digits.startsWith("7") || digits.startsWith("1")) && digits.length == 9 -> "+254$digits"
            else -> "+$digits"
        }
    }

    /**
     * Checks if a phone number has already claimed its free first advertisement.
     */
    suspend fun hasUsedFreeAd(rawPhone: String): Boolean {
        val phone = normalizeKenyanPhone(rawPhone)
        val doc = db.collection("ad_quotas").document(phone).get().await()
        return doc.exists() && (doc.getBoolean("freeAdUsed") == true)
    }

    /**
     * Calculates the exact fee in KES before posting a Landlord property.
     */
    suspend fun calculateLandlordFeeKes(rawPhone: String, isFeatured: Boolean): Double {
        val baseFee = if (hasUsedFreeAd(rawPhone)) LANDLORD_REPEAT_FEE_KES else 0.0
        val featuredFee = if (isFeatured) FEATURED_BOOST_FEE_KES else 0.0
        return baseFee + featuredFee
    }

    /**
     * Calculates the exact fee in KES before posting a Plumber/Electrician ad.
     */
    suspend fun calculateServiceFeeKes(rawPhone: String, isFeatured: Boolean): Double {
        val baseFee = if (hasUsedFreeAd(rawPhone)) SERVICE_REPEAT_FEE_KES else 0.0
        val featuredFee = if (isFeatured) FEATURED_BOOST_FEE_KES else 0.0
        return baseFee + featuredFee
    }

    /**
     * Submits a Landlord property listing.
     * Free first ads go straight to PENDING_ADMIN; paid ads wait in PENDING_PAYMENT.
     */
    suspend fun submitPropertyListing(listing: PropertyListing): Result<Double> {
        return try {
            val phone = normalizeKenyanPhone(listing.landlordPhone)
            val feeDue = calculateLandlordFeeKes(phone, listing.isFeatured)
            val isFirstFree = (feeDue == 0.0)

            val docRef = db.collection("properties").document()
            val finalListing = listing.copy(
                propertyId = docRef.id,
                landlordPhone = phone,
                status = if (isFirstFree) ListingStatus.PENDING_ADMIN else ListingStatus.PENDING_PAYMENT
            )

            docRef.set(finalListing).await()

            if (isFirstFree) {
                markFreeAdUsed(phone, docRef.id)
            }

            Result.success(feeDue)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Submits a Plumber or Electrician service ad.
     */
    suspend fun submitServiceAd(ad: ServiceProviderAd): Result<Double> {
        return try {
            val phone = normalizeKenyanPhone(ad.providerPhone)
            val feeDue = calculateServiceFeeKes(phone, ad.isFeatured)
            val isFirstFree = (feeDue == 0.0)

            val docRef = db.collection("services").document()
            val finalAd = ad.copy(
                serviceId = docRef.id,
                providerPhone = phone,
                status = if (isFirstFree) ListingStatus.PENDING_ADMIN else ListingStatus.PENDING_PAYMENT
            )

            docRef.set(finalAd).await()

            if (isFirstFree) {
                markFreeAdUsed(phone, docRef.id)
            }

            Result.success(feeDue)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Locks the phone number in Firestore so future ads require KES 100 / KES 150.
     */
    private suspend fun markFreeAdUsed(normalizedPhone: String, listingId: String) {
        val quotaData = mapOf(
            "phoneNumber" to normalizedPhone,
            "freeAdUsed" to true,
            "firstListingId" to listingId,
            "claimedAt" to System.currentTimeMillis()
        )
        db.collection("ad_quotas").document(normalizedPhone).set(quotaData).await()
    }

    /**
     * Called once M-Pesa Daraja callback confirms payment of KES 100 / KES 150.
     * Moves the listing to PENDING_ADMIN so you can approve it.
     */
    suspend fun confirmMpesaPayment(
        collectionName: String, // "properties" or "services"
        listingId: String,
        phone: String,
        amountKes: Double,
        mpesaReceipt: String
    ): Result<Unit> {
        return try {
            val paymentRef = db.collection("payments").document()
            val record = AdPaymentRecord(
                transactionId = paymentRef.id,
                phoneNumber = normalizeKenyanPhone(phone),
                listingId = listingId,
                amountKes = amountKes,
                mpesaReceiptNumber = mpesaReceipt,
                isFirstFreeAd = false
            )
            paymentRef.set(record).await()

            db.collection(collectionName).document(listingId)
                .update("status", ListingStatus.PENDING_ADMIN)
                .await()

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
