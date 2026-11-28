package com.ilandlord.ai.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ilandlord.ai.model.ListingStatus
import com.ilandlord.ai.model.PropertyListing
import com.ilandlord.ai.model.ServiceProviderAd
import com.ilandlord.ai.repository.AdminRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    adminRepo: AdminRepository = remember { AdminRepository() },
    onBack: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var pendingProperties by remember { mutableStateOf<List<PropertyListing>>(emptyList()) }
    var pendingServices by remember { mutableStateOf<List<ServiceProviderAd>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    fun refreshData() {
        coroutineScope.launch {
            isLoading = true
            pendingProperties = adminRepo.getPendingProperties().getOrDefault(emptyList())
            pendingServices = adminRepo.getPendingServiceAds().getOrDefault(emptyList())
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        refreshData()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Admin Dashboard", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { refreshData() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
        ) {
            feedbackMessage?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Text(
                        text = msg,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (pendingProperties.isEmpty() && pendingServices.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No pending listings or service ads to review.")
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    // Pending Property Listings
                    if (pendingProperties.isNotEmpty()) {
                        item {
                            Text(
                                "Pending Houses (${pendingProperties.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(pendingProperties) { house ->
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(house.title, fontWeight = FontWeight.Bold)
                                    Text("Rent: KES ${house.monthlyRentKes.toInt()}/mo • ${house.areaName}")
                                    Text("Landlord: ${house.landlordPhone}")
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                coroutineScope.launch {
                                                    adminRepo.updatePropertyStatus(house.propertyId, ListingStatus.APPROVED)
                                                    feedbackMessage = "Approved: ${house.title}"
                                                    refreshData()
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Approve")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    adminRepo.updatePropertyStatus(house.propertyId, ListingStatus.REJECTED)
                                                    feedbackMessage = "Rejected: ${house.title}"
                                                    refreshData()
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reject")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Pending Service Providers
                    if (pendingServices.isNotEmpty()) {
                        item {
                            Text(
                                "Pending Plumbers & Electricians (${pendingServices.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(pendingServices) { ad ->
                            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("${ad.businessName} (${ad.category.name})", fontWeight = FontWeight.Bold)
                                    Text("Call-out: KES ${ad.callOutFeeKes.toInt()} • ${ad.serviceArea}")
                                    Text("Phone: ${ad.providerPhone}")
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                coroutineScope.launch {
                                                    adminRepo.updateServiceAdStatus(ad.serviceId, ListingStatus.APPROVED)
                                                    feedbackMessage = "Approved: ${ad.businessName}"
                                                    refreshData()
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Approve")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    adminRepo.updateServiceAdStatus(ad.serviceId, ListingStatus.REJECTED)
                                                    feedbackMessage = "Rejected: ${ad.businessName}"
                                                    refreshData()
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reject")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
