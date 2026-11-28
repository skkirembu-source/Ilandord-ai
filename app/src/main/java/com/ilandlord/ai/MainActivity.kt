package com.ilandlord.ai

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.ilandlord.ai.model.User
import com.ilandlord.ai.model.UserRole
import com.ilandlord.ai.repository.AuthRepository
import com.ilandlord.ai.ui.AdminDashboardScreen
import com.ilandlord.ai.ui.AuthScreen
import com.ilandlord.ai.ui.PostAdScreen
import com.ilandlord.ai.ui.TenantHomeScreen

/**
 * Main Entry Point for iLandlord AI Android Application.
 * Connects Phone OTP Auth, Live GPS Location, Tenant Discovery, Post Ad, and Admin Panel.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    ILandlordApp()
                }
            }
        }
    }
}

private enum class AppScreen {
    LOADING,
    AUTH,
    HOME,
    POST_AD,
    ADMIN
}

@SuppressLint("MissingPermission")
@Composable
fun ILandlordApp() {
    val context = LocalContext.current
    val authRepo = remember { AuthRepository() }

    var currentUser by remember { mutableStateOf<User?>(null) }
    var currentScreen by remember { mutableStateOf(AppScreen.LOADING) }

    // Live GPS coordinates (defaults to Syokimau, Kenya until GPS lock completes)
    var userLat by remember { mutableDoubleStateOf(-1.3614) }
    var userLng by remember { mutableDoubleStateOf(36.9351) }

    // Request runtime GPS permission & fetch live coordinates
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

        if (granted) {
            val fusedClient = LocationServices.getFusedLocationProviderClient(context)
            fusedClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    userLat = location.latitude
                    userLng = location.longitude
                }
            }
        }
    }

    // Check login status and request GPS permissions when app opens
    LaunchedEffect(Unit) {
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (hasFine) {
            val fusedClient = LocationServices.getFusedLocationProviderClient(context)
            fusedClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    userLat = location.latitude
                    userLng = location.longitude
                }
            }
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        val loggedInUser = authRepo.getCurrentUser()
        if (loggedInUser != null) {
            currentUser = loggedInUser
            currentScreen = AppScreen.HOME
        } else {
            currentScreen = AppScreen.AUTH
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (currentScreen) {
            AppScreen.LOADING -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            AppScreen.AUTH -> {
                AuthScreen(
                    authRepository = authRepo,
                    onAuthSuccess = { user ->
                        currentUser = user
                        currentScreen = AppScreen.HOME
                    }
                )
            }

            AppScreen.HOME -> {
                TenantHomeScreen(
                    currentLat = userLat,
                    currentLng = userLng,
                    onNavigateToPostAd = {
                        currentScreen = AppScreen.POST_AD
                    }
                )

                // Floating Admin button shown only if signed-in user has ADMIN role
                if (currentUser?.role == UserRole.ADMIN) {
                    FloatingActionButton(
                        onClick = { currentScreen = AppScreen.ADMIN },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(20.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AdminPanelSettings,
                            contentDescription = "Admin Dashboard"
                        )
                    }
                }
            }

            AppScreen.POST_AD -> {
                val user = currentUser
                if (user != null) {
                    PostAdScreen(
                        currentUser = user,
                        currentLat = userLat,
                        currentLng = userLng,
                        onBack = { currentScreen = AppScreen.HOME }
                    )
                } else {
                    currentScreen = AppScreen.AUTH
                }
            }

            AppScreen.ADMIN -> {
                AdminDashboardScreen(
                    onBack = { currentScreen = AppScreen.HOME }
                )
            }
        }
    }
}
