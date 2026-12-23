package com.mybbm.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.mybbm.app.R
import com.mybbm.app.viewmodel.BbmViewModel
import com.mybbm.app.viewmodel.MapPickMode

/** Keempat kolom form perjalanan. Tombol Next pada keyboard memindahkan fokus ke kolom berikutnya. */
@Composable
internal fun TripFormFields(
    panel: HomePanelState,
    viewModel: BbmViewModel,
    focusManager: FocusManager,
    onPinClick: (MapPickMode) -> Unit,
    onOriginPinPositioned: (Rect) -> Unit,
    onDestinationPinPositioned: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        // 1. Lokasi Awal
        EditableInputField(
            textFieldValue = panel.origin.value,
            placeholder = "Lokasi Awal",
            iconResId = R.drawable.lokasi_awal,
            isActive = panel.activeMode == ActiveInputMode.ORIGIN,
            focusRequester = panel.origin.focusRequester,
            onExplicitTap = { panel.allowFocusExpand = true },
            onValueChange = {
                panel.allowFocusExpand = true
                panel.origin.onTyped(it)
                panel.activeMode = ActiveInputMode.ORIGIN
                viewModel.setOriginText(it.text)
                viewModel.searchLocation(it.text)
            },
            onFocusChanged = { isFocused ->
                if (isFocused) {
                    if (!panel.allowFocusExpand) {
                        focusManager.clearFocus(force = true)
                    } else if (panel.activeMode != ActiveInputMode.ORIGIN) {
                        panel.expandFor(ActiveInputMode.ORIGIN)
                        if (panel.origin.value.text.trim().length >= 2) {
                            viewModel.searchLocation(panel.origin.value.text)
                        } else {
                            viewModel.clearSearchResults()
                        }
                    }
                }
            },
            imeAction = ImeAction.Next,
            onImeAction = {
                if (panel.origin.value.text.isNotBlank()) {
                    viewModel.setOrigin(panel.origin.value.text)
                } else {
                    viewModel.setOrigin("")
                }
                panel.allowFocusExpand = true
                panel.activeMode = ActiveInputMode.DESTINATION
                viewModel.clearSearchResults()
                panel.expandAndFocus(panel.destination)
            },
            onIconClick = { onPinClick(MapPickMode.ORIGIN) },
            onIconPositioned = onOriginPinPositioned
        )

        // 2. Lokasi Tujuan
        EditableInputField(
            textFieldValue = panel.destination.value,
            placeholder = "Lokasi Tujuan",
            iconResId = R.drawable.lokasi_tujuan,
            isActive = panel.activeMode == ActiveInputMode.DESTINATION,
            focusRequester = panel.destination.focusRequester,
            onExplicitTap = { panel.allowFocusExpand = true },
            onValueChange = {
                panel.allowFocusExpand = true
                panel.destination.onTyped(it)
                panel.activeMode = ActiveInputMode.DESTINATION
                viewModel.setDestinationText(it.text)
                viewModel.searchLocation(it.text)
            },
            onFocusChanged = { isFocused ->
                if (isFocused) {
                    if (!panel.allowFocusExpand) {
                        focusManager.clearFocus(force = true)
                    } else if (panel.activeMode != ActiveInputMode.DESTINATION) {
                        panel.expandFor(ActiveInputMode.DESTINATION)
                        if (panel.destination.value.text.trim().length >= 2) {
                            viewModel.searchLocation(panel.destination.value.text)
                        } else {
                            viewModel.clearSearchResults()
                        }
                    }
                }
            },
            imeAction = ImeAction.Next,
            onImeAction = {
                if (panel.destination.value.text.isNotBlank()) {
                    viewModel.setDestination(panel.destination.value.text)
                } else {
                    viewModel.setDestination("")
                }
                panel.allowFocusExpand = true
                viewModel.clearSearchResults()
                panel.activeMode = ActiveInputMode.VEHICLE
                viewModel.filterVehicles("")
                panel.expandAndFocus(panel.vehicle)
            },
            onIconClick = { onPinClick(MapPickMode.DESTINATION) },
            onIconPositioned = onDestinationPinPositioned
        )

        // 3. Kendaraan
        EditableInputField(
            textFieldValue = panel.vehicle.value,
            placeholder = "Pilih Kendaraan",
            iconResId = null,
            isActive = panel.activeMode == ActiveInputMode.VEHICLE,
            focusRequester = panel.vehicle.focusRequester,
            onExplicitTap = { panel.allowFocusExpand = true },
            onValueChange = {
                panel.allowFocusExpand = true
                panel.vehicle.onTyped(it)
                viewModel.setVehicleQuery(it.text)
                viewModel.filterVehicles(it.text)
            },
            onFocusChanged = { isFocused ->
                if (isFocused) {
                    if (!panel.allowFocusExpand) {
                        focusManager.clearFocus(force = true)
                    } else {
                        panel.expandFor(ActiveInputMode.VEHICLE)
                        viewModel.filterVehicles("")
                    }
                }
            },
            imeAction = ImeAction.Next,
            onImeAction = {
                panel.allowFocusExpand = true
                panel.activeMode = ActiveInputMode.FUEL
                viewModel.filterFuels("")
                panel.expandAndFocus(panel.fuel)
            }
        )

        // 4. Jenis BBM
        EditableInputField(
            textFieldValue = panel.fuel.value,
            placeholder = "Jenis BBM",
            iconResId = null,
            isActive = panel.activeMode == ActiveInputMode.FUEL,
            focusRequester = panel.fuel.focusRequester,
            onExplicitTap = { panel.allowFocusExpand = true },
            onValueChange = {
                panel.allowFocusExpand = true
                panel.fuel.onTyped(it)
                viewModel.setFuelQuery(it.text)
                viewModel.filterFuels(it.text)
            },
            onFocusChanged = { isFocused ->
                if (isFocused) {
                    if (!panel.allowFocusExpand) {
                        focusManager.clearFocus(force = true)
                    } else {
                        panel.expandFor(ActiveInputMode.FUEL)
                        viewModel.filterFuels("")
                    }
                }
            },
            imeAction = ImeAction.Done,
            onImeAction = {
                panel.collapse()
            }
        )
    }
}
