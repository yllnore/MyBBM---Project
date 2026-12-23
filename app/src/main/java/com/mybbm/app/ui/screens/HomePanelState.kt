package com.mybbm.app.ui.screens

import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.mybbm.app.domain.model.SearchSuggestionItem
import com.mybbm.app.viewmodel.BbmViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Isi satu kolom form. [query] adalah teks untuk menyaring saran dan awalnya kosong walau kolom sudah terisi. */
@Stable
internal class HomeFieldState(initialText: String) {
    var value by mutableStateOf(TextFieldValue(initialText, selection = TextRange(initialText.length)))
    var query by mutableStateOf("")
    val focusRequester = FocusRequester()

    fun onTyped(newValue: TextFieldValue) {
        value = newValue
        query = newValue.text
    }

    /** Mengganti isi kolom dengan kursor di akhir teks. */
    fun setText(text: String) {
        value = TextFieldValue(text, selection = TextRange(text.length))
        query = text
    }

    fun syncText(text: String) {
        if (value.text != text) {
            setText(text)
        }
    }
}

/**
 * State panel input di beranda: posisi sheet, kolom yang sedang aktif, dan isi keempat kolom.
 * [currentDestination] harus membaca nilai terbaru karena dipanggil dari coroutine dan callback.
 */
@Stable
internal class HomePanelState(
    private val viewModel: BbmViewModel,
    val sheet: BottomSheetState,
    private val coroutineScope: CoroutineScope,
    private val focusManager: FocusManager,
    private val keyboardController: SoftwareKeyboardController?,
    private val currentDestination: () -> String,
    initialOrigin: String,
    initialVehicle: String,
    initialFuel: String
) {
    var activeMode by mutableStateOf(ActiveInputMode.NONE)
    var dragOffsetPx by mutableFloatStateOf(0f)

    // Cegah auto-focus bawaan sistem saat layar pertama kali muncul meng-expand bottom sheet secara tidak sengaja
    var allowFocusExpand by mutableStateOf(false)

    val origin = HomeFieldState(initialOrigin)
    val destination = HomeFieldState(currentDestination())
    val vehicle = HomeFieldState(initialVehicle)
    val fuel = HomeFieldState(initialFuel)

    val activeQuery: String
        get() = when (activeMode) {
            ActiveInputMode.ORIGIN -> origin.query
            ActiveInputMode.DESTINATION -> destination.query
            ActiveInputMode.VEHICLE -> vehicle.query
            ActiveInputMode.FUEL -> fuel.query
            ActiveInputMode.NONE -> ""
        }

    /** Menutup keyboard dan daftar saran tanpa mengubah posisi sheet. */
    fun closeInput() {
        dragOffsetPx = 0f
        activeMode = ActiveInputMode.NONE
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        viewModel.clearSearchResults()
    }

    fun clearFields() = listOf(origin, destination, vehicle, fuel).forEach { it.setText("") }

    fun collapse() {
        closeInput()
        coroutineScope.launch {
            sheet.collapse()
        }
    }

    fun minimize() {
        closeInput()
        coroutineScope.launch {
            sheet.minimize()
        }
    }

    /** Membuka sheet dan mengaktifkan kolom pertama yang masih kosong. */
    fun expand() {
        dragOffsetPx = 0f
        allowFocusExpand = true
        coroutineScope.launch {
            sheet.expand()
            if (activeMode == ActiveInputMode.NONE) {
                activeMode = when {
                    origin.value.text.isBlank() -> ActiveInputMode.ORIGIN
                    destination.value.text.isBlank() -> ActiveInputMode.DESTINATION
                    vehicle.value.text.isBlank() -> ActiveInputMode.VEHICLE
                    fuel.value.text.isBlank() -> ActiveInputMode.FUEL
                    else -> ActiveInputMode.ORIGIN
                }
            }
        }
    }

    /** Membuka sheet untuk kolom yang baru saja mendapat fokus. */
    fun expandFor(mode: ActiveInputMode) {
        dragOffsetPx = 0f
        coroutineScope.launch { sheet.expand() }
        activeMode = mode
    }

    fun expandAndFocus(field: HomeFieldState) {
        coroutineScope.launch {
            sheet.expand()
            delay(50L)
            field.focusRequester.requestFocus()
        }
    }

    /** Mengisi kolom asal dari GPS dengan animasi ketik, lalu memindahkan fokus setelah animasi selesai. */
    fun fillDetectedOrigin(name: String) {
        typeOrigin(name)
        coroutineScope.launch {
            sheet.expand()
        }
        val nextField = activateFieldAfterOrigin()
        coroutineScope.launch {
            delay(name.length * 25L + 100L)
            nextField.focusRequester.requestFocus()
        }
    }

    fun selectSuggestion(item: SearchSuggestionItem) {
        when (item) {
            is SearchSuggestionItem.Location -> {
                if (activeMode == ActiveInputMode.ORIGIN) {
                    viewModel.selectOriginResult(item.searchResult)
                    origin.setText(item.title)
                    expandAndFocus(activateFieldAfterOrigin())
                } else {
                    viewModel.selectDestinationResult(item.searchResult)
                    destination.setText(item.title)
                    activeMode = ActiveInputMode.VEHICLE
                    viewModel.filterVehicles("")
                    expandAndFocus(vehicle)
                }
            }
            is SearchSuggestionItem.Vehicle -> {
                viewModel.selectVehicle(item.vehicle)
                vehicle.setText(item.vehicle.name)
                activeMode = ActiveInputMode.FUEL
                viewModel.filterFuels("")
                expandAndFocus(fuel)
            }
            is SearchSuggestionItem.Fuel -> {
                viewModel.selectFuel(item.fuel)
                fuel.setText(item.fuel.name)
                collapse()
            }
        }
    }

    /** Setelah asal terisi: lanjut ke tujuan jika masih kosong, selain itu ke kendaraan. */
    private fun activateFieldAfterOrigin(): HomeFieldState {
        if (destination.query.isBlank() && currentDestination().isBlank()) {
            activeMode = ActiveInputMode.DESTINATION
            viewModel.clearSearchResults()
            return destination
        }
        activeMode = ActiveInputMode.VEHICLE
        viewModel.filterVehicles("")
        return vehicle
    }

    // Animasi ketik (typewriter) halus saat lokasi terdeteksi, dengan kursor selalu di akhir teks
    private fun typeOrigin(fullText: String) {
        coroutineScope.launch {
            origin.value = TextFieldValue("", selection = TextRange(0))
            for (i in 1..fullText.length) {
                // Berhenti jika pengguna sudah mengubah isi kolom di tengah animasi
                if (origin.value.text != fullText.substring(0, i - 1)) return@launch
                origin.setText(fullText.substring(0, i))
                delay(25L)
            }
        }
    }
}

@Composable
internal fun rememberHomePanelState(
    viewModel: BbmViewModel,
    coroutineScope: CoroutineScope,
    focusManager: FocusManager,
    currentDestination: () -> String,
    initialOrigin: String,
    initialVehicle: String,
    initialFuel: String
): HomePanelState {
    val sheet = rememberBottomSheetState()
    val keyboardController = LocalSoftwareKeyboardController.current
    return remember {
        HomePanelState(
            viewModel = viewModel,
            sheet = sheet,
            coroutineScope = coroutineScope,
            focusManager = focusManager,
            keyboardController = keyboardController,
            currentDestination = currentDestination,
            initialOrigin = initialOrigin,
            initialVehicle = initialVehicle,
            initialFuel = initialFuel
        )
    }
}
