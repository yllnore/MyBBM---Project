package com.mybbm.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mybbm.app.domain.model.SearchSuggestionItem
import com.mybbm.app.viewmodel.MapPickMode

/** Daftar saran untuk kolom yang sedang aktif, tepat di bawah tombol hitung. */
@Composable
internal fun SuggestionsPanel(
    activeMode: ActiveInputMode,
    activeQuery: String,
    suggestions: List<SearchSuggestionItem>,
    isDetectingLocation: Boolean,
    isSearchingLocation: Boolean,
    onUseCurrentLocation: () -> Unit,
    onPickFromMap: (MapPickMode) -> Unit,
    onSuggestionClick: (SearchSuggestionItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .padding(top = 10.dp)
    ) {
        // Garis Pembatas Horizontal Sesuai Referensi Gambar
        HorizontalDivider(
            color = Color.Black,
            thickness = 1.dp,
            modifier = Modifier.fillMaxWidth()
        )

        // 4. Render daftar saran di dalam penampung bawah yang scrollable secara natural
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(bottom = 36.dp)
        ) {
            // Opsi Lokasi Saat Ini (Hanya saat aktif di mode Lokasi Awal)
            if (activeMode == ActiveInputMode.ORIGIN) {
                CurrentLocationRow(
                    isDetectingLocation = isDetectingLocation,
                    onClick = onUseCurrentLocation
                )
            }

            // State Loading saat mencari di Nominatim (hanya saat mode pencarian lokasi)
            if (isSearchingLocation && (activeMode == ActiveInputMode.ORIGIN || activeMode == ActiveInputMode.DESTINATION)) {
                SearchingLocationRow()
            } else {
                if (activeMode != ActiveInputMode.NONE && suggestions.isEmpty() && activeQuery.trim().length >= 2) {
                    val pickMode = when (activeMode) {
                        ActiveInputMode.ORIGIN -> MapPickMode.ORIGIN
                        ActiveInputMode.DESTINATION -> MapPickMode.DESTINATION
                        else -> null
                    }
                    EmptySuggestions(
                        subject = when (activeMode) {
                            ActiveInputMode.VEHICLE -> "kendaraan"
                            ActiveInputMode.FUEL -> "jenis BBM"
                            else -> "lokasi"
                        },
                        query = activeQuery,
                        onPickFromMap = pickMode?.let { mode -> { onPickFromMap(mode) } }
                    )
                }
            }

            // 5 & 6. Menampilkan item saran yang sudah terfilter sesuai kategori field yang aktif
            val displaySuggestions = when (activeMode) {
                ActiveInputMode.ORIGIN, ActiveInputMode.DESTINATION -> suggestions.take(10)
                ActiveInputMode.VEHICLE, ActiveInputMode.FUEL -> suggestions
                ActiveInputMode.NONE -> emptyList()
            }

            displaySuggestions.forEach { item ->
                SuggestionRow(
                    item = item,
                    onClick = { onSuggestionClick(item) }
                )
            }
        }
    }
}
