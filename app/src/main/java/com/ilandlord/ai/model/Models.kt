package com.ilandlord.ai.model

/**
 * User roles across the iLandlord AI platform.
 */
enum class UserRole {
    TENANT,
    LANDLORD,
    PLUMBER,
    ELECTRICIAN,
    ADMIN
}

/**
 * Approval & billing status for listings and service ads.
 */
enum class ListingStatus {
    PENDING_PAYMENT, // Waiting for M-Pesa STK push confirmation (for 2nd+ ads)
    PENDING_ADMIN,   // Paid or free first ad; waiting for Admin approval
    APPROVED,        // Live and visible on GPS map & search
    REJECTED         // Rejected by Admin
}

/**
 * Registered platform user (Tenant, Landlord, Service Provider, or Admin).
 */
data class User(
    val userId: String = "",
    val fullName: String = "",
    val phoneNumber: String = "", // Format: +2547XXXXXXXX
    val role: UserRole = UserRole.TENANT,
    val freeAdClaimed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * House / Apartment listing posted by a Landlord.
 */
data class PropertyListing(
    val propertyId: String = "",
    val landlordId: String = "",
    val landlordName: String = "",
    val landlordPhone: String = "", // Used for direct calling & free ad quota check
    val title: String = "",         // e.g., "Spacious 2-Bedroom Apartment in Syokimau"
    val description: String = "",
    val monthlyRentKes: Double = 0.0,
    val depositKes: Double = 0.0,
    val propertyType: String = "",  // Bedsitter, 1-Bedroom, 2-Bedroom, Own Compound
    val latitude: Double = 0.0,     // GPS Latitude
    val longitude: Double = 0.0,    // GPS Longitude
    val areaName: String = "",      // e.g., "Syokimau, Katani Road"
    val imageUrls: List<String> = emptyList(),
    val isFeatured: Boolean = false,
    val status: ListingStatus = ListingStatus.PENDING_ADMIN,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Home service advertisement posted by a Plumber or Electrician.
 */
data class ServiceProviderAd(
    val serviceId: String = "",
    val providerId: String = "",
    val businessName: String = "",
    val providerPhone: String = "", // Direct customer call number (+254...)
    val category: UserRole = UserRole.PLUMBER, // PLUMBER or ELECTRICIAN
    val bio: String = "",
    val callOutFeeKes: Double = 0.0,
    val latitude: Double = 0.0,     // GPS Latitude for nearby discovery
    val longitude: Double = 0.0,    // GPS Longitude
    val serviceArea: String = "",
    val isFeatured: Boolean = false,
    val status: ListingStatus = ListingStatus.PENDING_ADMIN,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Tracks phone numbers and M-Pesa payments for repeat advertisements.
 */
data class AdPaymentRecord(
    val transactionId: String = "",
    val phoneNumber: String = "",       // Normalized +254 number
    val listingId: String = "",
    val amountKes: Double = 0.0,        // 0.0 for 1st ad; standard/featured fee for 2nd+
    val mpesaReceiptNumber: String = "",// e.g., "SBL89XYZ12"
    val isFirstFreeAd: Boolean = false,
    val paidAt: Long = System.currentTimeMillis()
)
