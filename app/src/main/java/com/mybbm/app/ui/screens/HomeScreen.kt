package com.mybbm.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mybbm.app.R
import com.mybbm.app.domain.model.LatLng
import com.mybbm.app.domain.model.SearchSuggestionItem
import com.mybbm.app.ui.components.AppWalkthroughOverlay
import com.mybbm.app.ui.components.OsmMapView
import com.mybbm.app.ui.components.WalkthroughAnchor
import com.mybbm.app.util.FuelCalculator
import com.mybbm.app.viewmodel.BbmViewModel
import com.mybbm.app.viewmodel.MapPickMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

enum class ActiveInputMode {
    NONE,
    ORIGIN,
    DESTINATION,
    VEHICLE,
    FUEL
}

@Composable
fun HomeScreen(
    viewModel: BbmViewModel,
    onNavigateToSettings: () -> Unit = {},
    onNavigateToHistory: () -> Unit = {},
    onNavigateToVehicles: () -> Unit = {},
    onNavigateToFuels: () -> Unit = {}
) {
    val origin by viewModel.origin.collectAsState()
    val destination by viewModel.destination.collectAsState()
    val originCoord by viewModel.originCoord.collectAsState()
    val destinationCoord by viewModel.destinationCoord.collectAsState()
    val homeMapCenter by viewModel.homeMapCenter.collectAsState()
    val homeMapZoom by viewModel.homeMapZoom.collectAsState()
    val routePoints by viewModel.routePoints.collectAsState()
    val estimatedDistanceKm by viewModel.estimatedDistanceKm.collectAsState()
    val selectedVehicle by viewModel.selectedVehicle.collectAsState()
    val selectedFuel by viewModel.selectedFuel.collectAsState()
    val vehicles by viewModel.vehicles.collectAsState()
    val fuels by viewModel.fuels.collectAsState()
    val activeSearchList by viewModel.activeSearchList.collectAsState()
    val isSearchingLocation by viewModel.isSearchingLocation.collectAsState()
    val isDetectingLocation by viewModel.isDetectingLocation.collectAsState()
    val isCalculating by viewModel.isCalculating.collectAsState()
    val mapPickMode by viewModel.mapPickMode.collectAsState()
    val showWalkthrough by viewModel.showWalkthrough.collectAsState()
    val context = LocalContext.current

    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val panel = rememberHomePanelState(
        viewModel = viewModel,
        coroutineScope = coroutineScope,
        focusManager = focusManager,
        currentDestination = { destination },
        initialOrigin = origin,
        initialVehicle = selectedVehicle?.name ?: "",
        initialFuel = selectedFuel?.name ?: ""
    )

    // Peta koordinat target spotlight untuk App Walkthrough (Referensi Gambar 1)
    val walkthroughTargets = remember { mutableStateMapOf<WalkthroughAnchor, Rect>() }
    var originPinRect by remember { mutableStateOf<Rect?>(null) }
    var destinationPinRect by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(originPinRect, destinationPinRect) {
        val a = originPinRect
        val b = destinationPinRect
        if (a != null && b != null) {
            walkthroughTargets[WalkthroughAnchor.PIN_ICONS] = Rect(
                left = minOf(a.left, b.left),
                top = minOf(a.top, b.top),
                right = maxOf(a.right, b.right),
                bottom = maxOf(a.bottom, b.bottom)
            )
        }
    }

    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        delay(150L)
        panel.allowFocusExpand = true
    }

    // Filter saran autocomplete sesuai input field yang sedang aktif
    val filteredSuggestions = remember(activeSearchList, vehicles, fuels, panel.activeMode, panel.vehicle.query, panel.fuel.query, selectedVehicle, selectedFuel) {
        filterSuggestions(panel.activeMode, activeSearchList, vehicles, fuels, panel.vehicle.query, panel.fuel.query, selectedVehicle, selectedFuel)
    }

    val location = rememberHomeLocationActions(viewModel, panel, coroutineScope, focusManager)

    // Tampilkan perubahan dari ViewModel di kolom teks. Alirannya dibaca langsung, bukan lewat nilai recomposition:
    // nilai itu bisa tertinggal saat pengguna mengetik cepat dan menimpa huruf yang baru diketik.
    LaunchedEffect(Unit) {
        launch { viewModel.origin.collect { panel.origin.syncText(it) } }
        launch { viewModel.destination.collect { panel.destination.syncText(it) } }
        // null berarti teksnya belum cocok dengan daftar (masih diketik), jadi teks dibiarkan
        launch { viewModel.selectedVehicle.collect { if (it != null) panel.vehicle.syncText(it.name) } }
        launch { viewModel.selectedFuel.collect { if (it != null) panel.fuel.syncText(it.name) } }
        launch {
            viewModel.formResets.drop(1).collect {
                panel.clearFields()
                panel.collapse()
            }
        }
    }

    val effectiveDetent = when {
        mapPickMode != MapPickMode.NONE -> SheetDetent.PEEK
        panel.activeMode != ActiveInputMode.NONE -> SheetDetent.EXPANDED
        else -> panel.sheet.detent
    }

    // Sinkronisasi otomatis BottomSheet dengan mode pilih lokasi di peta (Figma 36:236 & 36:200)
    var previousMapPickMode by remember { mutableStateOf(MapPickMode.NONE) }
    LaunchedEffect(mapPickMode) {
        if (mapPickMode != MapPickMode.NONE) {
            panel.closeInput()
            panel.sheet.minimize()
        } else if (previousMapPickMode != MapPickMode.NONE && panel.sheet.detent == SheetDetent.PEEK) {
            panel.dragOffsetPx = 0f
            panel.sheet.collapse()
        }
        previousMapPickMode = mapPickMode
    }

    // Pastikan BottomSheet berada pada posisi COMPACT saat App Walkthrough aktif
    LaunchedEffect(showWalkthrough) {
        if (showWalkthrough) {
            if (mapPickMode != MapPickMode.NONE) {
                viewModel.cancelPickingLocation()
            }
            panel.collapse()
        }
    }

    // Tombol Back sistem mengembalikan BottomSheet ke compact / keluar dari pick mode sebelum keluar aplikasi
    BackHandler(enabled = effectiveDetent != SheetDetent.COMPACT || mapPickMode != MapPickMode.NONE) {
        if (mapPickMode != MapPickMode.NONE) {
            viewModel.cancelPickingLocation()
        } else {
            panel.collapse()
        }
    }

    // Root Container
    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        val configuration = LocalConfiguration.current
        val screenHeightDp = configuration.screenHeightDp.dp
        val navBarBottomDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val hasEstimatedDistance = estimatedDistanceKm != null && originCoord != null && destinationCoord != null
        val peekVisibleHeightDp = 44.dp
        val peekSheetHeightDp = peekVisibleHeightDp + navBarBottomDp
        val minCompactDp = (if (hasEstimatedDistance) 405.dp else 365.dp) + navBarBottomDp
        val compactSheetHeightDp = maxOf(screenHeightDp * 0.44f + navBarBottomDp * 0.5f, minCompactDp)
        val expandedSheetHeightDp = maxOf(screenHeightDp * 0.92f, compactSheetHeightDp + 160.dp)
            .coerceAtMost(screenHeightDp * 0.93f)

        // Animasi tinggi BottomSheet: PEEK (46dp) <-> COMPACT (~44%) <-> EXPANDED (~92%)
        val animatedSheetHeightDp by animateDpAsState(
            targetValue = when (effectiveDetent) {
                SheetDetent.PEEK -> peekSheetHeightDp
                SheetDetent.COMPACT -> compactSheetHeightDp
                SheetDetent.EXPANDED -> expandedSheetHeightDp
            },
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "sheetHeightDp"
        )

        val dragOffsetDp = with(density) { panel.dragOffsetPx.toDp() }
        val bottomSheetHeightDp = (animatedSheetHeightDp - dragOffsetDp)
            .coerceIn(peekSheetHeightDp, screenHeightDp * 0.94f)
        val dragThresholdPx = with(density) { 24.dp.toPx() }
        val jumpThresholdPx = with(density) { (expandedSheetHeightDp - compactSheetHeightDp + 48.dp).toPx() }
        val currentEffectiveDetent by rememberUpdatedState(effectiveDetent)
        val currentMapPickMode by rememberUpdatedState(mapPickMode)

        val finishSheetDrag: (Float) -> Unit = { velocity ->
            val targetDetent = resolveSheetDetentAfterDrag(
                currentDetent = currentEffectiveDetent,
                cumulativeDragPx = panel.dragOffsetPx,
                velocityPxPerSec = velocity,
                stepThresholdPx = dragThresholdPx,
                jumpThresholdPx = jumpThresholdPx
            )
            panel.dragOffsetPx = 0f
            if (currentMapPickMode != MapPickMode.NONE && targetDetent != SheetDetent.PEEK) {
                viewModel.cancelPickingLocation()
            }
            when (targetDetent) {
                SheetDetent.EXPANDED -> panel.expand()
                SheetDetent.COMPACT -> panel.collapse()
                SheetDetent.PEEK -> panel.minimize()
            }
        }

        val sheetNestedScrollConnection = rememberBottomSheetNestedScrollConnection(
            currentDetent = effectiveDetent,
            getDragOffsetPx = { panel.dragOffsetPx },
            onDragDelta = { panel.dragOffsetPx += it },
            onDragFinished = { finishSheetDrag(it) }
        )

        // 1. Latar Belakang Peta OSM Interaktif (Tema Terang #E8ECEF / #ECEBFF & Polyline Halus #7542EF)
        OsmMapView(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomSheetHeightDp),
            centerCoordinate = LatLng(-0.5021, 117.1536), // Samarinda (Polnes)
            zoomLevel = 12.5,
            savedCameraCenter = homeMapCenter,
            savedCameraZoom = homeMapZoom,
            onCameraMoved = { center, zoom ->
                viewModel.updateHomeMapCamera(center, zoom)
            },
            originCoordinate = originCoord,
            originLabel = origin.ifBlank { "Lokasi Asal" },
            destinationCoordinate = destinationCoord,
            destinationLabel = destination.ifBlank { "Lokasi Tujuan" },
            userLocationCoordinate = location.userLocationCoord,
            cameraTarget = location.mapCameraTarget,
            cameraZoom = 16.5,
            cameraTrigger = location.mapCameraTrigger,
            routePoints = routePoints,
            onMapTap = {
                if (currentEffectiveDetent == SheetDetent.EXPANDED) {
                    panel.collapse()
                }
            }
        )

        // Tombol Mengambang di Kanan Atas (FABs) — sembunyikan saat sheet naik penuh atau mode pilih pin di peta
        AnimatedVisibility(
            visible = effectiveDetent != SheetDetent.EXPANDED && mapPickMode == MapPickMode.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 16.dp, end = 16.dp)
                    .onGloballyPositioned { coords ->
                        walkthroughTargets[WalkthroughAnchor.TOP_RIGHT_FABS] = coords.boundsInRoot()
                    },
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FloatingMapAction(
                    iconResId = R.drawable.settings_icon,
                    onClick = onNavigateToSettings
                )
                FloatingMapAction(
                    iconResId = R.drawable.history,
                    onClick = onNavigateToHistory
                )
                FloatingMapAction(
                    iconResId = R.drawable.current_location_icon,
                    isLoading = location.isLocatingUser,
                    onClick = { location.centerMapToCurrentLocation() }
                )
            }
        }

        // Map Location Picker Overlay (Jika sedang mode pilih lokasi di peta)
        if (mapPickMode != MapPickMode.NONE) {
            // Pin statis tepat di tengah area map yang terlihat (identik dengan box OsmMapView)
            // Bisa langsung dipencet/diklik untuk memilih lokasi!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomSheetHeightDp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .wrapContentSize()
                        // Ujung bawah pin, bukan bagian tengahnya, yang harus tepat di titik tengah peta
                        .padding(bottom = 54.dp)
                        .clickable {
                            val targetCoord = homeMapCenter ?: LatLng(-0.5021, 117.1536)
                            viewModel.confirmPickedLocationWithReverseGeocode(targetCoord, context)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = if (mapPickMode == MapPickMode.ORIGIN) R.drawable.lokasi_awal else R.drawable.lokasi_tujuan),
                        contentDescription = "Center Pin",
                        modifier = Modifier.size(54.dp)
                    )
                }
            }
        }

        // Tombol Kembali Kiri Atas (Figma 36:236 & 36:200) — hanya muncul saat mode pilih lokasi di peta aktif
        AnimatedVisibility(
            visible = mapPickMode != MapPickMode.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            MapPickBackButton(onClick = { viewModel.cancelPickingLocation() })
        }

        // Panel Input Perjalanan (Draggable 1:1 3-Tahap: PEEK 46dp <-> COMPACT 44% <-> EXPANDED 92%)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(bottomSheetHeightDp)
                .shadow(
                    elevation = 24.dp,
                    spotColor = Color(0x40000000),
                    ambientColor = Color(0x40000000),
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                )
                .background(
                    color = Color(0xFFC0BEF8), // Lilac warna tema
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                )
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .nestedScroll(sheetNestedScrollConnection)
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                        panel.dragOffsetPx += delta
                    },
                    onDragStopped = { velocity ->
                        finishSheetDrag(velocity)
                    }
                )
                .imePadding() // Menjamin tidak tertutup keyboard layar
                .padding(start = 20.dp, end = 20.dp, top = 3.dp, bottom = 3.dp + navBarBottomDp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Drag Handle Bar dengan area sentuh luas (38dp) tanpa kotak ripple abu-abu — pas di tengah 44dp di atas nav bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        when {
                            mapPickMode != MapPickMode.NONE -> {
                                viewModel.cancelPickingLocation()
                                panel.collapse()
                            }
                            effectiveDetent == SheetDetent.PEEK -> panel.collapse()
                            effectiveDetent == SheetDetent.EXPANDED -> panel.collapse()
                            else -> panel.expand()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(46.dp)
                        .height(5.dp)
                        .onGloballyPositioned { coords ->
                            walkthroughTargets[WalkthroughAnchor.BOTTOM_SHEET] = coords.boundsInRoot()
                        }
                        .background(
                            color = Color(0xFF7289D2),
                            shape = RoundedCornerShape(3.dp)
                        )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 2. Konten form + daftar saran di dalam BoxWithConstraints:
            // Ke-4 TextField selalu tampil penuh saat compact/collapse (tidak pernah terpotong jadi 2)
            // dan hanya di-scroll secara adaptif jika keyboard benar-benar menyempitkan ruang layar.
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val fieldsScrollState = rememberScrollState()
                val shouldCapFieldsForKeyboard = panel.activeMode != ActiveInputMode.NONE &&
                    panel.dragOffsetPx <= 0f &&
                    maxHeight < 430.dp
                val fieldsModifier = if (shouldCapFieldsForKeyboard) {
                    val maxFieldsHeight = (maxHeight - 190.dp).coerceIn(115.dp, 232.dp)
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxFieldsHeight)
                        .verticalScroll(fieldsScrollState)
                } else {
                    Modifier.fillMaxWidth()
                }

                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TripFormFields(
                        panel = panel,
                        viewModel = viewModel,
                        focusManager = focusManager,
                        onPinClick = { mode ->
                            if (mapPickMode == mode) {
                                viewModel.cancelPickingLocation()
                            } else {
                                viewModel.startPickingLocation(mode)
                            }
                        },
                        onOriginPinPositioned = { originPinRect = it },
                        onDestinationPinPositioned = { destinationPinRect = it },
                        modifier = fieldsModifier
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Tombol Hitung Biaya Perjalanan (Tetap berada di bawah ke-4 TextField)
                    Button(
                        onClick = { viewModel.calculateTripCost() },
                        enabled = !isCalculating,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7542EF)),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .onGloballyPositioned { coords ->
                                walkthroughTargets[WalkthroughAnchor.CALCULATE_BUTTON] = coords.boundsInRoot()
                            }
                            .shadow(
                                elevation = 6.dp,
                                spotColor = Color(0x5544308D),
                                shape = RoundedCornerShape(24.dp)
                            )
                    ) {
                        Text(
                            text = if (isCalculating) "Mencari lokasi..." else "Hitung Biaya Perjalanan",
                            style = TextStyle(
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Default,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            )
                        )
                    }

                    // Info estimasi jarak OSRM jika rute telah dihitung
                    if (estimatedDistanceKm != null && originCoord != null && destinationCoord != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        EstimatedDistanceRow(estimatedDistanceKm?.let(FuelCalculator::formatDistance).orEmpty())
                    }

                    // 3. Penampung Dinamis di BAGIAN PALING BAWAH (Tepat setelah tombol Hitung Biaya)
                    // Hanya masuk layout saat activeMode != NONE agar tidak mencuri ruang ke-4 TextField saat sheet diturunkan
                    if (panel.activeMode != ActiveInputMode.NONE) {
                        SuggestionsPanel(
                            activeMode = panel.activeMode,
                            activeQuery = panel.activeQuery,
                            suggestions = filteredSuggestions,
                            isDetectingLocation = isDetectingLocation,
                            isSearchingLocation = isSearchingLocation,
                            onUseCurrentLocation = { location.useCurrentLocationForOrigin() },
                            onPickFromMap = { mode -> viewModel.startPickingLocation(mode) },
                            onSuggestionClick = { item ->
                                if (item is SearchSuggestionItem.Location) {
                                    location.moveMapTo(LatLng(item.searchResult.lat, item.searchResult.lon))
                                }
                                panel.selectSuggestion(item)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

        if (showWalkthrough) {
            AppWalkthroughOverlay(
                targetRects = walkthroughTargets,
                onFinish = { viewModel.completeWalkthrough() },
                onSkip = { viewModel.completeWalkthrough() }
            )
        }

        if (location.showEnableLocationDialog) {
            EnableLocationDialog(
                onOpenSettings = { location.openLocationSettings() },
                onDismiss = { location.dismissEnableLocationDialog() }
            )
        }
    }
}

@Preview(showSystemUi = true, device = "spec:width=412dp,height=917dp,dpi=440")
@Composable
fun HomeScreenPreview() {
    HomeScreen(
        viewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    )
}
