package com.mybbm.app.viewmodel

import com.mybbm.app.data.local.database.AppDatabase
import org.junit.rules.ExternalResource

/** Robolectric membuang database di akhir setiap test, jadi singleton-nya harus dibuat ulang. */
class AppDatabaseRule : ExternalResource() {
    override fun before() {
        AppDatabase::class.java.getDeclaredField("INSTANCE").apply {
            isAccessible = true
            set(null, null)
        }
    }
}
