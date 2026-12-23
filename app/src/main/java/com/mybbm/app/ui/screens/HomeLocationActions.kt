package com.mybbm.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalContext
import com.mybbm.app.domain.model.LatLng
import com.mybbm.app.util.DeviceLocationHelper
import com.mybbm.app.viewmodel.BbmViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Aksi berbasis GPS di beranda beserta izin lokasi, dialog GPS mati, dan posisi kamera peta. */
@Stable
internal class HomeLocationActions(
    private val context: Context,
    private val viewModel: BbmViewModel,
    private val panel: HomePanelState,
    private val coroutineScope: CoroutineScope,
    private val focusManager: FocusManager
) {
    lateinit var settingsLauncher: ActivityResultLauncher<Intent>
    lateinit var permissionLauncher: ActivityResultLauncher<Array<String>>

    // State untuk kontrol posisi kamera dan marker lokasi fisik pengguna saat ini
    var userLocationCoord by mutableStateOf<LatLng?>(null)
        private set
    var mapCameraTarget by mutableStateOf<LatLng?>(null)
        private set
    var mapCameraTrigger by mutableLongStateOf(0L)
        private set
    var isLocatingUser by mutableStateOf(false)
        private set
    var showEnableLocationDialog by mutableStateOf(false)
        private set

    private var pendingLocationAction by mutableStateOf<(() -> Unit)?>(null)
    private var pendingGpsRetryAction by mutableStateOf<(() -> Unit)?>(null)

    fun moveMapTo(target: LatLng) {
        mapCameraTarget = target
        mapCameraTrigger = System.currentTimeMillis()
    }

    /** Mengisi kolom asal dengan lokasi pengguna saat ini. */
    fun useCurrentLocationForOrigin() = runWithPermission { runWithGpsEnabled(::fillOriginFromGps) }

    /** Memusatkan peta ke lokasi pengguna saat ini. */
    fun centerMapToCurrentLocation() = runWithPermission { runWithGpsEnabled(::centerMapFromGps) }

    fun openLocationSettings() {
        showEnableLocationDialog = false
        settingsLauncher.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }

    fun dismissEnableLocationDialog() {
        showEnableLocationDialog = false
        pendingGpsRetryAction = null
    }

    fun onLocationSettingsClosed() {
        val retry = pendingGpsRetryAction
        pendingGpsRetryAction = null
        if (retry != null && DeviceLocationHelper.isLocationEnabled(context)) {
            retry.invoke()
        }
    }

    fun onPermissionResult(permissions: Map<String, Boolean>) {
        val isGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (isGranted) {
            val pending = pendingLocationAction
            pendingLocationAction = null
            if (pending != null) {
                pending.invoke()
            } else {
                runWithGpsEnabled(::fillOriginFromGps)
            }
        } else {
            pendingLocationAction = null
            viewModel.showToast("Izin lokasi diperlukan untuk mengakses fitur GPS.")
        }
    }

    private fun runWithPermission(action: () -> Unit) {
        if (DeviceLocationHelper.hasLocationPermission(context)) {
            action()
        } else {
            pendingLocationAction = action
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun runWithGpsEnabled(action: () -> Unit) {
        if (!DeviceLocationHelper.isLocationEnabled(context)) {
            pendingGpsRetryAction = action
            showEnableLocationDialog = true
        } else {
            action()
        }
    }

    private fun fillOriginFromGps() {
        viewModel.useCurrentLocation(
            context = context,
            onLocationResolved = { name, latLng ->
                userLocationCoord = latLng
                panel.fillDetectedOrigin(name)
            }
        )
    }

    private fun centerMapFromGps() {
        coroutineScope.launch {
            if (isLocatingUser) return@launch
            isLocatingUser = true
            try {
                // Tutup keyboard dan persempit panel agar pengguna melihat peta secara leluasa
                focusManager.clearFocus()
                panel.activeMode = ActiveInputMode.NONE
                panel.sheet.collapse()

                val loc = DeviceLocationHelper.getCurrentLocation(context)
                if (loc != null) {
                    userLocationCoord = loc
                    moveMapTo(loc)
                    viewModel.showToast("Peta dipusatkan ke lokasi Anda")
                } else {
                    viewModel.showToast("Tidak dapat mendeteksi lokasi GPS. Pastikan sinyal GPS tersedia.")
                }
            } finally {
                isLocatingUser = false
            }
        }
    }
}

@Composable
internal fun rememberHomeLocationActions(
    viewModel: BbmViewModel,
    panel: HomePanelState,
    coroutineScope: CoroutineScope,
    focusManager: FocusManager
): HomeLocationActions {
    val context = LocalContext.current
    val actions = remember {
        HomeLocationActions(context, viewModel, panel, coroutineScope, focusManager)
    }
    // Launcher di-remember oleh Compose, jadi instance yang dipasang di sini tidak berubah antar recomposition
    actions.settingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        actions.onLocationSettingsClosed()
    }
    actions.permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        actions.onPermissionResult(permissions)
    }
    return actions
}
