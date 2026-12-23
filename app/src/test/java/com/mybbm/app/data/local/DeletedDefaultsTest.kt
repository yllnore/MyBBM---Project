package com.mybbm.app.data.local

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DeletedDefaultsTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun deletedDefault_isRecognisedAfterRestartEvenWithAnotherId() {
        DeletedDefaults(app, DeletedDefaults.VEHICLES).remember("seed-veh-01", "HONDA BEAT 110 ESP", isDefault = true)
        val afterRestart = DeletedDefaults(app, DeletedDefaults.VEHICLES)

        assertTrue(afterRestart.contains("seed-veh-01", "HONDA BEAT 110 ESP"))
        assertTrue("Id di Supabase berbeda dengan seed", afterRestart.contains("uuid-supabase", "Honda Beat 110 ESP"))
        assertFalse(afterRestart.contains("seed-veh-02", "HONDA SCOOPY 110"))
        assertFalse(DeletedDefaults(app, DeletedDefaults.FUELS).contains("seed-veh-01", "HONDA BEAT 110 ESP"))
    }

    /** Menghapus kendaraan buatan sendiri tidak boleh menyembunyikan data bawaan bernama sama. */
    @Test
    fun deletedCustomItem_onlyBlocksItsOwnId() {
        val deleted = DeletedDefaults(app, DeletedDefaults.VEHICLES)
        deleted.remember("buatan-sendiri", "TOYOTA AVANZA", isDefault = false)

        assertTrue(deleted.contains("buatan-sendiri", "TOYOTA AVANZA"))
        assertFalse(deleted.contains("uuid-supabase", "TOYOTA AVANZA"))
    }
}
