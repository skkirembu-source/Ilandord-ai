I'mpackage com.ilandlord.ai.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ilandlord.ai.model.PropertyListing
import com.ilandlord.ai.model.ServiceProviderAd
import com.ilandlord.ai.model.User
import com.ilandlord.ai.model.UserRole
import com.ilandlord.ai.repository.AdBillingRepository
import kotlinx.coroutines.launch

/**
 * Screen for Landlords, Plumbers, and Electricians to post listings with GPS.
 * Automatically checks phone number quota:
 * - 1st Ad = FREE
 * - Repeat Landlord Ad = KES 150
 * - Repeat Service Provider Ad = KES 100
 * - Optional Featured Boost = +KES 300
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostAdScreen(
    currentUser: User,
    currentLat: Double = -1.3614, // Default GPS fallback (Syokimau)
    currentLng: Double = 36.9351,
    billingRepo: AdBillingRepository = remember { AdBillingRepository() },
    onBack: () -> Unit,
    onPaymentRequired: (amountKes: Double, phone: String) -> Unit = { _, _ -> }
) {
    val coroutineScope = rememberCoroutineScope()

    // Determine if posting a House or a Service Provider ad
    val isServiceProvider = currentUser.role == UserRole.PLUMBER || currentUser.role == UserRole.ELECTRICIAN
    var serviceCategory by remember {
        mutableStateOf(
            if (currentUser.role == UserRole.ELECTRICIAN) UserRole.ELECTRICIAN else UserRole.PLUMBER
        )
    }

    // Shared form fields
    var titleOrBusinessName by remember { mutableStateOf("") }
    var areaOrLocationName by remember { mutableStateOf("") }
    var priceKesText by remember { mutableStateOf("") }
    var descriptionText by remember { mutableStateOf("") }
    var propertyType by remember { mutableStateOf("1-Bedroom") }
    var isFeatured by remember { mutableStateOf(false) }

    // Live fee calculation state
    var hasUsedFreeAd by remember { mutableStateOf(false) }
    var totalFeeKes by remember { mutableDoubleStateOf(0.0) }
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Check free-ad eligibility and recalculate fee whenever Featured toggle changes
    LaunchedEffect(currentUser.phoneNumber, isFeatured, isServiceProvider) {
        hasUsedFreeAd = billingRepo.hasUsedFreeAd(currentUser.phoneNumber)
        totalFeeKes = if (isServiceProvider) {
            billingRepo.calculateServiceFeeKes(currentUser.phoneNumber, isFeatured)
        } else {
            billingRepo.calculateLandlordFeeKes(currentUser.phoneNumber, isFeatured)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(if (isServiceProvider) "Advertise Service" else "Post Property Listing")
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Free Ad / Repeat Pricing Banner
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (!hasUsedFreeAd) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (!hasUsedFreeAd) {
                            "First Advertisement is FREE!"
                        } else {
                            val rate = if (isServiceProvider) "KES 100" else "KES 150"
                            "Standard Repeat Ad Rate: $rate"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Registered Phone: ${currentUser.phoneNumber}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Category selector if Service Provider
            if (isServiceProvider) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = serviceCategory == UserRole.PLUMBER,
                        onClick = { serviceCategory = UserRole.PLUMBER },
                        label = { Text("Plumber") }
                    )
                    FilterChip(
                        selected = serviceCategory == UserRole.ELECTRICIAN,
                        onClick = { serviceCategory = UserRole.ELECTRICIAN },
                        label = { Text("Electrician") }
                    )
                }
            } else {
                // Property Type selector for Landlords
                val types = listOf("Bedsitter", "1-Bedroom", "2-Bedroom", "Own Compound")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    types.forEach { type ->
                        FilterChip(
                            selected = propertyType == type,
                            onClick = { propertyType = type },
                            label = { Text(type) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = titleOrBusinessName,
                onValueChange = { titleOrBusinessName = it },
                label = {
                    Text(if (isServiceProvider) "Business / Technician Name" else "Property Title (e.g. Modern 2BR in Syokimau)")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = priceKesText,
                onValueChange = { priceKesText = it },
                label = {
                    Text(if (isServiceProvider) "Standard Call-Out Fee (KES)" else "Monthly Rent (KES)")
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = areaOrLocationName,
                onValueChange = { areaOrLocationName = it },
                label = { Text("Area / Estate Name (e.g. Katani Road, Syokimau)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Live GPS Pin Confirmation
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "GPS Pin Attached: $currentLat, $currentLng",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = descriptionText,
                onValueChange = { descriptionText = it },
                label = {
                    Text(if (isServiceProvider) "Services Offered (e.g. Pipe repairs, wiring, emergency)" else "House Details (Water, security, parking, deposit)")
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

                        // Featured Top-of-Search Boost (+KES 300)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Feature Ad at Top (+KES 300)", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Appear above standard listings in GPS search results",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = isFeatured,
                    onCheckedChange = { isFeatured = it }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    val amount = priceKesText.toDoubleOrNull() ?: 0.0
                    if (titleOrBusinessName.isBlank() || areaOrLocationName.isBlank() || amount <= 0.0) {
                        statusMessage = "Please fill in the name, area, and a valid amount in KES."
                        return@Button
                    }

                    isLoading = true
                    statusMessage = null

                    coroutineScope.launch {
                        try {
                            val result = billingRepo.submitAdWithBilling(
                                phone = userPhone,
                                isLandlord = isLandlord,
                                titleOrBusiness = titleOrBusinessName,
                                areaOrLocation = areaOrLocationName,
                                amountKes = amount,
                                isFeatured = isFeatured
                            )
                            statusMessage = result.getOrElse {
                                "Submitted for review! (Check M-Pesa prompt if repeat/featured ad)"
                            }
                            if (result.isSuccess) {
                                titleOrBusinessName = ""
                                areaOrLocationName = ""
                                priceKesText = ""
                                isFeatured = false
                            }
                        } catch (e: Exception) {
                            statusMessage = "Error: ${e.message ?: "Could not submit ad"}"
                        } finally {
                            isLoading = false
                        }
                    }
                },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Processing...")
                } else {
                    Text("Submit Listing")
                }
            }

            statusMessage?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}


                    isLoading = true
                    statusMessage = null

                    coroutineScope.launch {
