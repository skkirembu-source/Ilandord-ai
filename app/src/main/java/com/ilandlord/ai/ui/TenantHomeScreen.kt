package com.ilandlord.ai.ui
import com.ilandlord.ai.model.ServiceProviderAd
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ilandlord.ai.model.UserRole
import com.ilandlord.ai.util.GpsDiscoveryAndCallHelper
import com.ilandlord.ai.util.NearbyProperty
import com.ilandlord.ai.util.NearbyServiceProvider
import java.util.Locale

/**
 * Main Discovery Screen for Tenants & Customers:
 * - Free GPS search for Houses, Plumbers, and Electricians.
 * - Adjustable GPS radius filter.
 * - Direct one-tap phone call button on every listing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TenantHomeScreen(
    currentLat: Double = -1.3614, // Default GPS fallback (Syokimau, Kenya)
    currentLng: Double = 36.9351,
    gpsHelper: GpsDiscoveryAndCallHelper = remember { GpsDiscoveryAndCallHelper() },
    onNavigateToPostAd: () -> Unit = {}
) {
    val context = LocalContext.current

    // 0 = Houses, 1 = Plumbers, 2 = Electricians
    var selectedTab by remember { mutableIntStateOf(0) }
    var radiusKm by remember { mutableDoubleStateOf(10.0) }

    var houses by remember { mutableStateOf<List<NearbyProperty>>(emptyList()) }
    var providers by remember { mutableStateOf<List<NearbyServiceProvider>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val radiusOptions = listOf(2.0, 5.0, 10.0, 25.0)

    // Automatically reload nearby results whenever tab, GPS, or radius changes
    LaunchedEffect(selectedTab, currentLat, currentLng, radiusKm) {
        isLoading = true
        errorMessage = null

        when (selectedTab) {
            0 -> {
                val res = gpsHelper.findNearbyHouses(currentLat, currentLng, radiusKm)
                res.onSuccess { houses = it }
                    .onFailure { errorMessage = it.localizedMessage }
            }
            1 -> {
                val res = gpsHelper.findNearbyServiceProviders(
                    currentLat, currentLng, UserRole.PLUMBER, radiusKm
                )
                res.onSuccess { providers = it }
                    .onFailure { errorMessage = it.localizedMessage }
            }
            2 -> {
                val res = gpsHelper.findNearbyServiceProviders(
                    currentLat, currentLng, UserRole.ELECTRICIAN, radiusKm
                )
                res.onSuccess { providers = it }
                    .onFailure { errorMessage = it.localizedMessage }
            }
        }
        isLoading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("iLandlord AI – Nearby") },
                actions = {
                    TextButton(onClick = onNavigateToPostAd) {
                        Text("+ Post Ad")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Category Tabs: Houses | Plumbers | Electricians
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Houses") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Plumbers") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Electricians") }
                )
            }

            // GPS Radius Selector Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = "GPS Radius",
                    tint = MaterialTheme.colorScheme.primary
                )
                Text("Within:", style = MaterialTheme.typography.labelLarge)
                radiusOptions.forEach { km ->
                    FilterChip(
                        selected = radiusKm == km,
                        onClick = { radiusKm = km },
                        label = { Text("${km.toInt()} km") }
                    )
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (errorMessage != null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = errorMessage ?: "Error loading listings.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                                        if (selectedTab == 0) {
                        if (houses.isEmpty()) {
                            item {
                                Text("No houses found within ${radiusKm.toInt()} km. Try expanding your GPS radius.")
                            }
                        } else {
                            items(houses) { item ->
                                PropertyCard(
                                    item = item,
                                    onCallClick = {
                                        gpsHelper.openDirectCallDialer(context, item.property.landlordPhone)
                                    }
                                )
                            }
                        }
                    } else {
                        if (providers.isEmpty()) {
                            item {
                                val label = if (selectedTab == 1) "plumbers" else "electricians"
                                Text("No $label found within ${radiusKm.toInt()} km.")
                            }
                        } else {
                            items(providers) { item ->
                                ServiceProviderCard(
                                    provider = item.provider,
                                    distanceKm = item.distanceKm,
                                    onCallClick = {
                                        gpsHelper.openDirectCallDialer(context, item.provider.providerPhone)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PropertyCard(
    item: NearbyProperty,
    onCallClick: () -> Unit
) {
    val property = item.property
    val distanceText = item.distanceKm?.let {
        String.format(Locale.US, "%.1f km away", it)
    } ?: property.areaName

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = property.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (property.isFeatured) {
                    AssistChip(
                        onClick = {},
                        label = { Text("Featured") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "KES ${property.monthlyRentKes.toInt()}/month • ${property.propertyType}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = "${property.areaName} ($distanceText)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (property.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = property.description, style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onCallClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Call, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Call Landlord")
            }
        }
    }
}

@Composable
fun ServiceProviderCard(
    provider: ServiceProviderAd,
    distanceKm: Double?,
    onCallClick: () -> Unit
) {
    val distanceText = distanceKm?.let {
        String.format(Locale.US, "%.1f km away", it)
    } ?: provider.serviceArea

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = provider.businessName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (provider.isFeatured) {
                    AssistChip(
                        onClick = {},
                        label = { Text("Featured") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "${provider.category.name} • Call-out: KES ${provider.callOutFeeKes.toInt()}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = "${provider.serviceArea} ($distanceText)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
                        Text(
                text = "${provider.serviceArea} ($distanceText)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onCallClick,
                modifier = Modifier.fillMaxWidth()
            ) {

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onCallClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Call, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Call ${provider.businessName}")
            }
        }
    }
}
