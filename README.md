# MyBBM

Aplikasi Android untuk memperkirakan jarak, kebutuhan BBM, dan biaya perjalanan, dengan data harga BBM Kalimantan Timur.

## Fitur

- Memilih lokasi lewat pencarian, GPS, atau peta
- Menghitung rute, jumlah liter, dan biaya
- Menampilkan SPBU di sekitar rute
- Mengelola kendaraan dan jenis BBM sendiri
- Menyimpan riwayat perjalanan di perangkat
- Widget layar utama untuk perjalanan terakhir

Tanpa internet, aplikasi memakai data bawaan dan memperkirakan jarak dari garis lurus × 1,25.

## Teknologi

| Bagian | Yang dipakai |
|---|---|
| Tampilan | Kotlin, Jetpack Compose, Material 3 |
| Data di perangkat | Room |
| Data kendaraan dan harga BBM | Supabase (hanya baca) |
| Peta | osmdroid / OpenStreetMap |
| Pencarian lokasi | Nominatim |
| Rute | OSRM |
| SPBU | Overpass API, cadangan Nominatim |

## Menjalankan project

Kebutuhan: Android Studio, JDK 17, dan Android SDK 35. Aplikasi berjalan di Android 8.0 (API 26) ke atas.

1. Clone repository ini dan buka di Android Studio.
2. Tunggu Gradle sync selesai, lalu jalankan modul `app`.

Aplikasi sudah punya alamat Supabase bawaan. Untuk memakai project Supabase lain, jalankan `supabase_schema_mybbm.sql` di SQL Editor, lalu isi `local.properties`:

```properties
SUPABASE_URL=https://<project-id>.supabase.co
SUPABASE_ANON_KEY=<publishable key>
```

Jangan commit `local.properties`, dan jangan pernah memakai kunci `service_role` di aplikasi.

## Perintah

```bash
./gradlew testDebugUnitTest   # unit test
./gradlew lintDebug           # Android Lint
./gradlew assembleDebug       # APK debug
```

Di PowerShell atau CMD, pakai `.\gradlew.bat`. Ketiganya juga dijalankan GitHub Actions di setiap pull request.

## Struktur kode

```text
app/src/main/java/com/mybbm/app/
├── data/local/      Room: entity, DAO, migrasi, data bawaan
├── data/remote/     Supabase, lokasi, rute, SPBU
├── domain/          Model dan logika hitungan
├── ui/screens/      Layar dan dialog
├── ui/components/   Peta dan panduan pertama kali
├── viewmodel/       State aplikasi dan validasi form
└── widget/          Widget layar utama
```

## Mengubah struktur database

Riwayat dan data buatan pengguna hanya ada di perangkat, jadi setiap perubahan entity Room butuh migrasi:

1. Naikkan `version` di `AppDatabase.kt`.
2. Tambahkan migrasi di `Migrations.kt` dan masukkan ke `ALL_MIGRATIONS`.
3. Tambahkan test di `AppDatabaseMigrationTest.kt`.
4. Commit file skema baru di `app/schemas`.

Tanpa migrasi, aplikasi sengaja gagal dibuka agar data pengguna tidak terhapus.

## Rilis

Isi `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, dan `RELEASE_KEY_PASSWORD` di `local.properties`, naikkan `versionCode`, lalu jalankan `./gradlew assembleRelease`.

Tanpa keystore, APK release ditandatangani dengan debug key. Android menolak update dengan tanda tangan berbeda, jadi simpan keystore yang dipakai untuk rilis.
