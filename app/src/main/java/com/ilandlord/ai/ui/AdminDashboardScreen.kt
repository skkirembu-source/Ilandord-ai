package com.ilandlord.ai.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ilandlord.ai.model.AdPaymentRecord
import com.ilandlord.ai.model.ListingStatus
import com.ilandlord.ai.model.PropertyListing
import com.ilandlord.ai.model.ServiceProviderAd
import com.ilandlord.ai.model.User
import com.ilandlord.ai.model.UserRole
import com.ilandlord.ai.repository.AdminRepository
import kotlinx.coroutines.launch

/**
 * Admin Control Panel for iLandlord AI:
 * - Tab 0: Pending Approvals (Houses & Service Providers)
 * - Tab 1: Registered Users & Role Management
 * - Tab 2: M-Pesa Revenue & Payment Audit
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    adminRepo: AdminRepository = remember { AdminRepository() },
    onBack: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()

    // 0 = Approvals, 1 = Users, 2 = M-Pesa Revenue
    var selectedTab by remember { mutableIntStateOf(0) }

    var pendingHouses by remember { mutableStateOf<List<PropertyListing>>(emptyList()) }
    var pendingServices by remember { mutableStateOf<List<ServiceProviderAd>>(emptyList()) }
    var allUsers by remember { mutableStateOf<List<User>>(emptyList()) }
    var payments by remember { mutableStateOf<List<AdPaymentRecord>>(emptyList()) }

    var isLoading by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    fun refreshData() {
        coroutineScope.launch {
            isLoading = true
            when (selectedTab) {
                0 -> {
                    adminRepo.getPendingProperties().onSuccess { pendingHouses = it }
                    adminRepo.getPendingServiceAds().onSuccess { pendingServices = it }
                }
                1 -> {
                    adminRepo.getAllUsers().onSuccess { allUsers = it }
                }
                2 -> {
                    adminRepo.getPaymentHistory().onSuccess { payments = it }
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(selectedTab) {
        refreshData()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("iLandlord Admin Panel") },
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
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Approvals (${pendingHouses.size + pendingServices.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Users") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Revenue (KES)") }
                )
            }

            feedbackMessage?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            // Pending Houses
                            if (pendingHouses.isNotEmpty()) {
                                item {
                                    Text(
                                        "Pending Houses (${pendingHouses.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                items(pendingHouses) { house ->
                                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Text(house.title, fontWeight = FontWeight.Bold)
                                            Text("Rent: KES ${house.monthlyRentKes.toInt()} • ${house.areaName}")
                                            Text("Landlord: ${house.landlordName} (${house.landlordPhone})")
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
