package com.mybbm.app.viewmodel

import com.mybbm.app.data.local.DeletedDefaults
import com.mybbm.app.data.local.dao.BbmKustomDao
import com.mybbm.app.data.local.dao.KendaraanKustomDao
import com.mybbm.app.data.local.dao.RiwayatDao
import com.mybbm.app.data.local.entity.BbmKustomEntity
import com.mybbm.app.data.local.entity.KendaraanKustomEntity
import com.mybbm.app.domain.model.FuelModel
import com.mybbm.app.domain.model.HistoryModel
import com.mybbm.app.domain.model.VehicleModel
import com.mybbm.app.util.FuelIconResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID

/**
 * Tambah, ubah, dan hapus kendaraan, BBM, serta riwayat beserta state dialognya.
 * Pilihan di form ikut diperbarui jika kendaraan atau BBM yang sedang dipilih berubah.
 */
internal class UserDataEditor(
    private val scope: CoroutineScope,
    private val kendaraanKustomDao: KendaraanKustomDao,
    private val bbmKustomDao: BbmKustomDao,
    private val riwayatDao: RiwayatDao,
    private val deletedVehicles: DeletedDefaults,
    private val deletedFuels: DeletedDefaults,
    private val fuels: StateFlow<List<FuelModel>>,
    private val selectedVehicle: MutableStateFlow<VehicleModel?>,
    private val selectedFuel: MutableStateFlow<FuelModel?>,
    private val showToast: (String) -> Unit
) {
    // Dialog state
    val showAddVehicleDialog = MutableStateFlow(false)
    val showEditVehicleDialog = MutableStateFlow(false)
    val showDeleteVehicleDialog = MutableStateFlow(false)
    val vehicleToEditOrDelete = MutableStateFlow<VehicleModel?>(null)

    val showAddFuelDialog = MutableStateFlow(false)
    val showEditFuelDialog = MutableStateFlow(false)
    val showDeleteFuelDialog = MutableStateFlow(false)
    val fuelToEditOrDelete = MutableStateFlow<FuelModel?>(null)

    val showDeleteHistoryDialog = MutableStateFlow(false)
    val historyToDelete = MutableStateFlow<HistoryModel?>(null)
    val showDeleteAllHistoryDialog = MutableStateFlow(false)

    // CRUD Vehicle (Room Database)
    fun addVehicle(name: String, type: String, efficiency: BigDecimal) {
        scope.launch(Dispatchers.IO) {
            val entity = KendaraanKustomEntity(
                id = UUID.randomUUID().toString(),
                nama = name.uppercase().trim(),
                tipe = type,
                rasioKonsumsi = efficiency.toDouble(),
                isDefault = false
            )
            kendaraanKustomDao.insertKendaraan(entity)
            showToast("Berhasil ditambahkan!")
            showAddVehicleDialog.value = false
        }
    }

    fun updateVehicle(id: String, name: String, type: String, efficiency: BigDecimal) {
        if (id.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val formattedName = name.uppercase().trim()
            val entity = KendaraanKustomEntity(
                id = id,
                nama = formattedName,
                tipe = type,
                rasioKonsumsi = efficiency.toDouble(),
                // Tandai sebagai data edit lokal pengguna agar tidak tertimpa saat sync Supabase
                isDefault = false
            )
            kendaraanKustomDao.insertKendaraan(entity)
            if (selectedVehicle.value?.id == id) {
                selectedVehicle.value = VehicleModel(
                    id = id,
                    name = formattedName,
                    type = type,
                    fuelEfficiency = efficiency,
                    isDefault = false
                )
            }
            showToast("Berhasil disimpan!")
            showEditVehicleDialog.value = false
        }
    }

    fun deleteVehicle(id: String) {
        scope.launch(Dispatchers.IO) {
            kendaraanKustomDao.getAllKendaraanList().find { it.id == id }
                ?.let { deletedVehicles.remember(it.id, it.nama, it.isDefault) }
            kendaraanKustomDao.deleteKendaraanById(id)
            if (selectedVehicle.value?.id == id) {
                selectedVehicle.value = null
            }
            showToast("Berhasil dihapus!")
            showDeleteVehicleDialog.value = false
        }
    }

    // CRUD Fuel (Room Database)
    fun addFuel(name: String, price: BigDecimal) {
        scope.launch(Dispatchers.IO) {
            val entity = BbmKustomEntity(
                id = UUID.randomUUID().toString(),
                nama = name.uppercase().trim(),
                harga = price.toDouble(),
                iconResId = FuelIconResolver.resolveIcon(name),
                isDefault = false
            )
            bbmKustomDao.insertBbm(entity)
            showToast("Berhasil ditambahkan!")
            showAddFuelDialog.value = false
        }
    }

    fun updateFuel(id: String, name: String, price: BigDecimal) {
        if (id.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val existing = fuels.value.find { it.id == id }
            val formattedName = name.uppercase().trim()
            val iconRes = FuelIconResolver.resolveIcon(formattedName)
            val entity = BbmKustomEntity(
                id = id,
                nama = formattedName,
                harga = price.toDouble(),
                iconResId = iconRes,
                warnaHex = existing?.colorHex,
                // Tandai sebagai data edit lokal pengguna agar tidak tertimpa saat sync Supabase
                isDefault = false
            )
            bbmKustomDao.insertBbm(entity)
            if (selectedFuel.value?.id == id) {
                selectedFuel.value = FuelModel(
                    id = id,
                    name = formattedName,
                    pricePerLiter = price,
                    iconResId = iconRes,
                    colorHex = existing?.colorHex,
                    isDefault = false
                )
            }
            showToast("Berhasil disimpan!")
            showEditFuelDialog.value = false
        }
    }

    fun deleteFuel(id: String) {
        scope.launch(Dispatchers.IO) {
            bbmKustomDao.getAllBbmList().find { it.id == id }
                ?.let { deletedFuels.remember(it.id, it.nama, it.isDefault) }
            bbmKustomDao.deleteBbmById(id)
            if (selectedFuel.value?.id == id) {
                selectedFuel.value = null
            }
            showToast("Berhasil dihapus!")
            showDeleteFuelDialog.value = false
        }
    }

    // CRUD History (100% Offline via Room)
    fun deleteHistory(id: String) {
        scope.launch(Dispatchers.IO) {
            riwayatDao.deleteRiwayatById(id)
            showToast("Histori berhasil dihapus!")
            showDeleteHistoryDialog.value = false
        }
    }

    fun confirmDeleteAllHistory() {
        scope.launch(Dispatchers.IO) {
            riwayatDao.deleteAllRiwayat()
            showToast("Semua riwayat berhasil dihapus!")
            showDeleteAllHistoryDialog.value = false
        }
    }
}
