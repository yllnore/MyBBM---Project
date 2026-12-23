package com.mybbm.app.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Menyimpan layar yang sedang tampil beserta riwayat navigasinya. */
internal class ScreenNavigator {
    private val _currentScreen = MutableStateFlow(AppScreen.SPLASH)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val screenBackStack = mutableListOf<AppScreen>()

    fun navigateTo(screen: AppScreen) {
        if (_currentScreen.value != screen) {
            screenBackStack.add(_currentScreen.value)
            _currentScreen.value = screen
        }
    }

    fun navigateBack() {
        if (screenBackStack.isNotEmpty()) {
            val prev = screenBackStack.removeAt(screenBackStack.size - 1)
            _currentScreen.value = prev
        } else {
            _currentScreen.value = AppScreen.HOME
        }
    }

    /** Mengganti layar tanpa mencatatnya di riwayat navigasi, dipakai saat memulihkan state. */
    fun restoreScreen(screen: AppScreen) {
        _currentScreen.value = screen
    }
}
