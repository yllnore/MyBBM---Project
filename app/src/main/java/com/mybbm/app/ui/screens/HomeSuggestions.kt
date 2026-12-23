package com.mybbm.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mybbm.app.domain.model.SearchSuggestionItem
import com.mybbm.app.util.FuelIconResolver
import com.mybbm.app.util.VehicleTypeIcon
import com.mybbm.app.domain.model.FuelModel
import com.mybbm.app.domain.model.VehicleModel

/** Saran untuk kolom yang sedang aktif. Kolom yang sudah terpilih menampilkan seluruh daftar. */
internal fun filterSuggestions(
    activeMode: ActiveInputMode,
    activeSearchList: List<SearchSuggestionItem>,
    vehicles: List<VehicleModel>,
    fuels: List<FuelModel>,
    vehicleQuery: String,
    fuelQuery: String,
    selectedVehicle: VehicleModel?,
    selectedFuel: FuelModel?
): List<SearchSuggestionItem> {
    return when (activeMode) {
        ActiveInputMode.ORIGIN, ActiveInputMode.DESTINATION -> {
            activeSearchList.filterIsInstance<SearchSuggestionItem.Location>()
        }
        ActiveInputMode.VEHICLE -> {
            val trimmed = vehicleQuery.trim()
            val baseVehicles = vehicles
            val list = if (trimmed.isBlank() || trimmed.equals(selectedVehicle?.name, ignoreCase = true)) {
                baseVehicles
            } else {
                baseVehicles.filter {
                    it.name.contains(trimmed, ignoreCase = true) ||
                    it.type.contains(trimmed, ignoreCase = true)
                }
            }
            list.map { SearchSuggestionItem.Vehicle(it) }
        }
        ActiveInputMode.FUEL -> {
            val trimmed = fuelQuery.trim()
            val baseFuels = fuels
            val list = if (trimmed.isBlank() || trimmed.equals(selectedFuel?.name, ignoreCase = true)) {
                baseFuels
            } else {
                baseFuels.filter {
                    it.name.contains(trimmed, ignoreCase = true)
                }
            }
            list.map { SearchSuggestionItem.Fuel(it) }
        }
        ActiveInputMode.NONE -> emptyList()
    }
}

@Composable
internal fun CurrentLocationRow(isDetectingLocation: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 4.dp)
    ) {
        if (isDetectingLocation) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.5.dp,
                color = Color(0xFF7542EF)
            )
        } else {
            Icon(
                imageVector = Icons.Default.LocationOn,
                contentDescription = "Lokasi Saat Ini",
                tint = Color.Black,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = if (isDetectingLocation) "Mendeteksi Lokasi GPS..." else "Lokasi Saat Ini",
            style = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF11133E)
            )
        )
    }
    HorizontalDivider(
        color = Color(0xFFE2E0FA),
        thickness = 1.dp,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun SearchingLocationRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = Color(0xFF7542EF)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = "Mencari lokasi di OpenStreetMap...",
            style = TextStyle(
                fontSize = 13.sp,
                color = Color(0xFF303B65)
            )
        )
    }
}

/** [subject] adalah jenis data yang dicari. [onPickFromMap] null berarti kolom yang aktif bukan kolom lokasi. */
@Composable
internal fun EmptySuggestions(subject: String, query: String, onPickFromMap: (() -> Unit)?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Tidak ada $subject ditemukan untuk \"$query\".",
            style = TextStyle(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF303B65),
                textAlign = TextAlign.Center
            )
        )
        if (onPickFromMap != null) {
            Button(
                onClick = onPickFromMap,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7542EF)),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Pilih Lokasi dari Peta",
                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                )
            }
        }
    }
}

@Composable
internal fun SuggestionRow(item: SearchSuggestionItem, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 11.dp, horizontal = 4.dp)
    ) {
        when (item) {
            is SearchSuggestionItem.Vehicle -> {
                VehicleTypeIcon(
                    type = item.vehicle.type,
                    tint = Color(0xFF11133E),
                    modifier = Modifier.size(24.dp)
                )
            }
            is SearchSuggestionItem.Fuel -> {
                val iconRes = FuelIconResolver.resolveIcon(item.fuel.name)
                Image(
                    painter = painterResource(id = iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            }
            is SearchSuggestionItem.Location -> {
                // Text-only matching reference image or subtle pin
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF11133E)
                )
            )
            if (item.subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.subtitle,
                    style = TextStyle(
                        fontSize = 12.sp,
                        color = Color(0xFF303B65)
                    ),
                    maxLines = 2
                )
            }
        }
    }
    HorizontalDivider(
        color = Color(0xFFE2E0FA),
        thickness = 1.dp,
        modifier = Modifier.fillMaxWidth()
    )
}
