package com.example.core

import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun MapLocationPickerDialog(
    initialLat: Double,
    initialLng: Double,
    initialQuery: String = "",
    onLocationConfirmed: (lat: Double, lng: Double, formattedAddress: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val startLat = if (initialLat != 0.0) initialLat else 22.5726
    val startLng = if (initialLng != 0.0) initialLng else 88.3639

    var selectedLatLng by remember { mutableStateOf(LatLng(startLat, startLng)) }
    var searchQuery by remember { mutableStateOf(initialQuery) }
    var resolvedAddress by remember { mutableStateOf(initialQuery.ifBlank { "Tap map to place pin" }) }
    val cameraPositionState = remember {
        CameraPositionState(position = CameraPosition.fromLatLngZoom(selectedLatLng, 14f))
    }
    val hasMapsKey = BuildConfig.MAPS_API_KEY.isNotBlank() &&
        BuildConfig.MAPS_API_KEY != "YOUR_GOOGLE_MAPS_API_KEY"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Select Shop Location", style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close map picker")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search city, area, or address") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            scope.launch {
                                val found = geocodeAddress(context, searchQuery)
                                if (found != null) {
                                    selectedLatLng = found.first
                                    resolvedAddress = found.second
                                    cameraPositionState.animate(
                                        CameraUpdateFactory.newLatLngZoom(found.first, 15f)
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Search location")
                    }
                }

                if (!hasMapsKey) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Google Maps tiles require MAPS_API_KEY in AI Studio Secrets. Coordinates & geocoding remain active below.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraPositionState,
                        uiSettings = MapUiSettings(zoomControlsEnabled = true),
                        onMapClick = { latLng ->
                            selectedLatLng = latLng
                            scope.launch {
                                resolvedAddress = reverseGeocode(context, latLng)
                            }
                        }
                    ) {
                        Marker(
                            state = MarkerState(position = selectedLatLng),
                            title = "Shop Location",
                            snippet = resolvedAddress
                        )
                    }
                }

                Text(
                    text = String.format(
                        Locale.US,
                        "Pin: %.5f, %.5f • %s",
                        selectedLatLng.latitude,
                        selectedLatLng.longitude,
                        resolvedAddress
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = {
                        onLocationConfirmed(
                            selectedLatLng.latitude,
                            selectedLatLng.longitude,
                            resolvedAddress
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_location_button")
                ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null)
                    Text(" CONFIRM LOCATION")
                }
            }
        }
    }
}

@Composable
fun ShopBranchMapDialog(
    shopName: String,
    branchName: String,
    address: String,
    branchLat: Double,
    branchLng: Double,
    customerLocation: LatLngPoint?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val targetLat = if (branchLat != 0.0) branchLat else 22.5726
    val targetLng = if (branchLng != 0.0) branchLng else 88.3639
    val branchPos = LatLng(targetLat, targetLng)
    val cameraPositionState = remember {
        CameraPositionState(position = CameraPosition.fromLatLngZoom(branchPos, 15f))
    }
    val distanceKm = customerLocation?.let {
        LocationHelper.distanceKm(it.latitude, it.longitude, targetLat, targetLng)
    } ?: -1.0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(shopName, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "$branchName • $address",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close map")
                    }
                }

                if (distanceKm >= 0.0) {
                    Text(
                        String.format(Locale.US, "Approx. %.2f km from your location", distanceKm),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraPositionState,
                        uiSettings = MapUiSettings(zoomControlsEnabled = true)
                    ) {
                        Marker(
                            state = MarkerState(position = branchPos),
                            title = "$shopName ($branchName)",
                            snippet = address
                        )
                        customerLocation?.let { cust ->
                            Marker(
                                state = MarkerState(position = LatLng(cust.latitude, cust.longitude)),
                                title = "You"
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Close")
                    }
                    Button(
                        onClick = {
                            val navUri = Uri.parse(
                                "google.navigation:q=$targetLat,$targetLng"
                            )
                            val mapIntent = Intent(Intent.ACTION_VIEW, navUri).apply {
                                setPackage("com.google.android.apps.maps")
                            }
                            if (mapIntent.resolveActivity(context.packageManager) != null) {
                                context.startActivity(mapIntent)
                            } else {
                                val fallback = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("geo:$targetLat,$targetLng?q=$targetLat,$targetLng(${Uri.encode(shopName)})")
                                )
                                context.startActivity(fallback)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_directions_button")
                    ) {
                        Icon(Icons.Default.Directions, contentDescription = null)
                        Text(" Directions")
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private suspend fun geocodeAddress(
    context: android.content.Context,
    query: String
): Pair<LatLng, String>? = withContext(Dispatchers.IO) {
    if (query.isBlank()) return@withContext null
    try {
        val results = Geocoder(context, Locale.getDefault()).getFromLocationName(query, 1)
        val first = results?.firstOrNull() ?: return@withContext null
        val formatted = (0..first.maxAddressLineIndex).joinToString(", ") { first.getAddressLine(it) }
        LatLng(first.latitude, first.longitude) to formatted.ifBlank { query }
    } catch (_: Exception) {
        null
    }
}

@Suppress("DEPRECATION")
private suspend fun reverseGeocode(
    context: android.content.Context,
    latLng: LatLng
): String = withContext(Dispatchers.IO) {
    try {
        val results = Geocoder(context, Locale.getDefault()).getFromLocation(latLng.latitude, latLng.longitude, 1)
        val first = results?.firstOrNull() ?: return@withContext String.format(Locale.US, "%.4f, %.4f", latLng.latitude, latLng.longitude)
        (0..first.maxAddressLineIndex).joinToString(", ") { first.getAddressLine(it) }
            .ifBlank { String.format(Locale.US, "%.4f, %.4f", latLng.latitude, latLng.longitude) }
    } catch (_: Exception) {
        String.format(Locale.US, "%.4f, %.4f", latLng.latitude, latLng.longitude)
    }
}
