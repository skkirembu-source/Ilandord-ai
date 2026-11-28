package com.ilandlord.ai.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.ilandlord.ai.model.AdPaymentRecord
import com.ilandlord.ai.model.ListingStatus
import com.ilandlord.ai.model.PropertyListing
import com.ilandlord.ai.model.ServiceProviderAd
import com.ilandlord.ai.model.User
import com.ilandlord.ai.model.UserRole
import kotlinx.coroutines.tasks.await

/**
 * Powers the iLandlord AI Admin Dashboard:
 * - Reviews and approves/rejects pending property & service listings.
 * - Manages registered tenants, landlords, plumbers, and electricians.
 * - Audits M-Pesa repeat ad revenue (KES 100 / KES 150).
 */
class AdminRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    /**
     * Fetches all houses waiting for Admin approval.
     */
    suspend fun getPendingProperties(): Result<List<PropertyListing>> {
        return try {
            val snapshot = db.collection("properties")
                .whereEqualTo("status", ListingStatus.PENDING_ADMIN.name)
                .get()
                .await()
            Result.success(snapshot.toObjects(PropertyListing::class.java))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches all Plumber & Electrician ads waiting for Admin approval.
     */
    suspend fun getPendingServiceAds(): Result<List<ServiceProviderAd>> {
        return try {
            val snapshot = db.collection("services")
                .whereEqualTo("status", ListingStatus.PENDING_ADMIN.name)
                .get()
                .await()
            Result.success(snapshot.toObjects(ServiceProviderAd::class.java))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Approves or rejects a Landlord property listing.
     */
    suspend fun updatePropertyStatus(propertyId: String, newStatus: ListingStatus): Result<Unit> {
        return try {
            db.collection("properties").document(propertyId)
                .update("status", newStatus.name)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Approves or rejects a Plumber or Electrician service ad.
     */
    suspend fun updateServiceAdStatus(serviceId: String, newStatus: ListingStatus): Result<Unit> {
        return try {
            db.collection("services").document(serviceId)
                .update("status", newStatus.name)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Lists all registered users so the Admin can inspect or update roles.
     */
    suspend fun getAllUsers(): Result<List<User>> {
        return try {
            val snapshot = db.collection("users").get().await()
            Result.success(snapshot.toObjects(User::class.java))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Updates a user's role (e.g., promoting a trusted manager to ADMIN).
     */
    suspend fun updateUserRole(userId: String, newRole: UserRole): Result<Unit> {
        return try {
            db.collection("users").document(userId)
                .update("role", newRole.name)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches all M-Pesa payment records to track repeat ad revenue.
     */
    suspend fun getPaymentHistory(): Result<List<AdPaymentRecord>> {
        return try {
            val snapshot = db.collection("payments").get().await()
            Result.success(snapshot.toObjects(AdPaymentRecord::class.java))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
