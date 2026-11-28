package com.ilandlord.ai.util

import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import com.google.firebase.firestore.FirebaseFirestore
import com.ilandlord.ai.model.ListingStatus
import com.ilandlord.ai.model.PropertyListing
import com.ilandlord.ai.model.ServiceProviderAd
import com.ilandlord.ai.model.UserRole
import kotlinx.coroutines.tasks.await

/**
 * Wraps a property with its calculated GPS distance from the searching tenant.
 */
data class NearbyProperty(
    val property: PropertyListing,
    val distanceKm: Double
)

/**
 * Wraps a plumber or electrician ad with its calculated GPS distance from the customer.
 */
data class NearbyServiceProvider(
    val provider: ServiceProviderAd,
    val distanceKm: Double
)

/**
 * Handles GPS proximity filtering and direct one-tap phone calls
 * between tenants, landlords, plumbers, and electricians.
 */
class GpsDiscoveryAndCallHelper(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    /**
     * Calculates exact distance in kilometers between two GPS coordinates.
     */
    fun calculateDistanceKm(
        startLat: Double,
        startLng: Double,
        endLat: Double,
        endLng: Double
    ): Double {
        val results = FloatArray(1)
        Location.distanceBetween(startLat, startLng, endLat, endLng, results)
        return (results[0] / 1000.0)
    }

    /**
     * Finds all Admin-approved houses within [radiusKm] of the tenant's GPS location.
     * Featured listings appear at the top, followed by the closest houses.
     */
    suspend fun findNearbyHouses(
        tenantLat: Double,
        tenantLng: Double,
        radiusKm: Double = 10.0,
        propertyTypeFilter: String? = null
    ): Result<List<NearbyProperty>> {
        return try {
            val snapshot = db.collection("properties")
                .whereEqualTo("status", ListingStatus.APPROVED.name)
                .get()
                .await()

            val nearby = snapshot.toObjects(PropertyListing::class.java)
                .filter { listing ->
                    propertyTypeFilter.isNullOrBlank() ||
                        listing.propertyType.equals(propertyTypeFilter, ignoreCase = true)
                }
                .map { listing ->
                    val dist = calculateDistanceKm(
                        tenantLat, tenantLng,
                        listing.latitude, listing.longitude
                    )
                    NearbyProperty(property = listing, distanceKm = dist)
                }
                .filter { it.distanceKm <= radiusKm }
                .sortedWith(
                    compareByDescending<NearbyProperty> { it.property.isFeatured }
                        .thenBy { it.distanceKm }
                )

            Result.success(nearby)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Finds Admin-approved Plumbers or Electricians within [radiusKm] of the customer.
     */
    suspend fun findNearbyServiceProviders(
        userLat: Double,
        userLng: Double,
        category: UserRole, // UserRole.PLUMBER or UserRole.ELECTRICIAN
        radiusKm: Double = 15.0
    ): Result<List<NearbyServiceProvider>> {
        return try {
            val snapshot = db.collection("services")
                .whereEqualTo("status", ListingStatus.APPROVED.name)
                .whereEqualTo("category", category.name)
                .get()
                .await()

            val nearby = snapshot.toObjects(ServiceProviderAd::class.java)
                .map { ad ->
                    val dist = calculateDistanceKm(
                        userLat, userLng,
                        ad.latitude, ad.longitude
                    )
                    NearbyServiceProvider(provider = ad, distanceKm = dist)
                }
                .filter { it.distanceKm <= radiusKm }
                .sortedWith(
                    compareByDescending<NearbyServiceProvider> { it.provider.isFeatured }
                        .thenBy { it.distanceKm }
                )

            Result.success(nearby)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Opens the Android Phone Dialer directly with the landlord's or technician's number.
     * Uses ACTION_DIAL so no extra invasive CALL_PHONE runtime permissions are required.
     */
    fun openDirectCallDialer(context: Context, phoneNumber: String) {
        val cleanNumber = phoneNumber.trim()
        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:$cleanNumber")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(dialIntent)
    }
}
