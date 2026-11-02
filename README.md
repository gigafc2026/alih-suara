# Alih Suara — pembaca notifikasi dengan suara

Aplikasi Android native (Kotlin + Jetpack Compose) yang membaca notifikasi yang masuk
melalui Text-to-Speech, dan hanya membacakan notifikasi dari aplikasi yang kamu pilih.
Nama tampilan aplikasi: **Alih Suara**, dengan logo dari `alihsuara.png` (ikon adaptif +
logo di header). Identifier teknis sengaja tetap `com.example.notifvoice` agar paket dan
nama kelas tidak berubah.

## Fitur

- **NotificationListenerService** menangkap notifikasi masuk secara otomatis, termasuk
  saat aplikasi sedang di background.
- **Text-to-Speech** bawaan Android, otomatis memilih voice **Bahasa Indonesia** terbaik,
  format ucapan: *"Notifikasi dari [judul], isinya: [isi pesan]"*.
- **Pemilih suara TTS**: daftar voice dari mesin TTS perangkat (filter Indonesia/semua
  bahasa), penanda Online/Belum terpasang, contoh suara saat dipilih, dan pilihan yang
  tersimpan permanen di DataStore.
- **Filter per aplikasi**: daftar seluruh aplikasi yang terpasang + switch aktif/nonaktif.
- **Room Database** menyimpan hanya aplikasi yang diaktifkan (sumber kebenaran tunggal
  untuk UI dan service).
- **MVVM** dengan *manual DI* (`AppContainer`), `StateFlow`, dan Compose yang reaktif.
- **Validasi izin**: kartu "Akses Notifikasi" yang mengarah langsung ke
  `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`, plus alur `POST_NOTIFICATIONS`
  untuk Android 13+ (termasuk fallback ke pengaturan aplikasi bila ditolak permanen).
- **Uji suara** langsung dari beranda untuk memastikan mesin TTS berbunyi.
- **Deteksi masalah & log aktivitas**: kartu di beranda memeriksa akses notifikasi, sambungan
  layanan, mesin TTS, aplikasi yang dipantau, dan optimasi baterai. Setiap masalah yang
  ditemukan punya tombol yang langsung membuka pengaturan yang relevan, dan log aktivitas
  mencatat tiap notifikasi (dibacakan atau dilewati beserta alasannya) serta bisa disalin
  sebagai laporan.
- **Branding Alih Suara**: logo dari artwork `alihsuara.png` dipakai sebagai ikon adaptif
  launcher (plus PNG legacy) dan sebagai logo di header aplikasi.

## Struktur proyek

```
app/src/main/
├── AndroidManifest.xml                 # izin, package queries, service + BIND_NOTIFICATION_LISTENER_SERVICE
├── java/com/example/notifvoice/
│   ├── MainActivity.kt                 # host Compose + ViewModel
│   ├── NotifVoiceApp.kt                # Application, membuat AppContainer
│   ├── di/AppContainer.kt              # manual DI (DB, repository, TTS)
│   ├── data/
│   │   ├── local/                      # Room: entity, DAO, database singleton
│   │   ├── model/InstalledApp.kt
│   │   ├── repository/
│   │   │   ├── AppFilterRepository.kt  # set enable/disable + Flow package aktif
│   │   │   └── InstalledAppsRepository.kt
│   │   └── settings/
│   │       ├── VoicePreferences.kt     # DataStore: voice, kecepatan, nada TTS
│   │       └── SharedPreferencesNotificationLedgerStore.kt # penyimpanan ledger notifikasi
│   ├── service/NotifVoiceListenerService.kt
│   ├── notification/NotificationDispatchPolicy.kt # urutan filter + dedupe (unit-tested)
│   ├── diagnostics/                    # detektor masalah, log aktivitas, laporan teks
│   ├── speech/
│   │   ├── SpeechAnnouncer.kt          # engine TTS, pemilihan voice, kecepatan/nada, antrean
│   │   ├── TtsVoiceOption.kt           # model voice + VoiceSelector (unit-tested)
│   │   ├── SpeechTuning.kt            # batas & format kecepatan/nada (unit-tested)
│   │   ├── NotificationSpeechGate.kt   # dedupe 4 detik + LRU 50 entri (unit-tested)
│   │   ├── SpokenNotificationLedger.kt # notifikasi yang sudah dibacakan, tahan restart (unit-tested)
│   │   └── NotificationLedgerCodec.kt  # format simpan ledger (unit-tested)
│   ├── ui/
│   │   ├── main/                       # MainScreen, MainRoute, MainViewModel, MainUiState
│   │   ├── components/                 # AppRow, AppIcon, kartu izin, VoiceCard, VoicePickerSheet
│   │   └── theme/                      # warna & tipografi
│   └── util/                           # NotificationPermissions, TtsSettings
└── res/                                # string, theme, ikon adaptif + alih_suara_logo.png
```

## Cara kerja satu notifikasi

1. `onNotificationPosted()` dipanggil sistem.
2. Notifikasi disaring: abaikan notifikasi aplikasi sendiri, *group summary*,
   notifikasi *ongoing* (progress/media), dan notifikasi tanpa isi teks.
3. Dedupe dua lapis:
   - `NotificationSpeechGate` menahan konten identik yang datang beruntun dalam 4 detik;
   - `SpokenNotificationLedger` mencatat `key` notifikasi + sidik teksnya ke SharedPreferences,
     jadi notifikasi yang sudah dibacakan **tidak dibacakan ulang** meski service di-restart
     sistem (rebind, proses dimatikan, HP reboot, izin akses notifikasi dimatikan-nyalakan).
     Isi yang berubah (mis. chat dapat pesan baru) tetap dianggap baru dan dibacakan.
4. Saat listener terhubung, semua notifikasi yang masih ada di shade ditandai “sudah dibaca”
   tanpa suara — jadi antrean lama yang belum ditutup pemilik tidak dibacakan beramai-ramai.
5. Package dicek terhadap set aplikasi aktif di Room (di-cache, dibaca ulang lewat Flow).
   Pengecekan ini terjadi **sebelum** dedupe, jadi notifikasi dari aplikasi yang belum
   diaktifkan tidak pernah ditandai "sudah dibaca".
6. `SpeechAnnouncer.announce()` mengucapkan judul + isi dengan voice yang aktif, dengan
   antrean agar tidak tumpang tindih.

Catatan: entri ledger dihapus ketika pemilik **menutup atau membuka** notifikasi itu
(`REASON_CANCEL`, `REASON_CANCEL_ALL`, `REASON_CLICK`). Jadi pengingat berulang dengan teks
sama tetap dibacakan lagi pada kemunculan berikutnya, sedangkan notifikasi yang masih
terbengkalai di shade tidak diulang.

Judul diambil dari `EXTRA_TITLE`/`EXTRA_TITLE_BIG`; isi dari `EXTRA_BIG_TEXT`,
`EXTRA_TEXT`, `EXTRA_SUMMARY_TEXT`, lalu `EXTRA_TEXT_LINES`. Teks panjang dipotong ±280 karakter.

## Deteksi masalah (1.0.3)

Kalau sebuah notifikasi tidak dibacakan, penyebabnya sekarang bisa dilihat langsung di
aplikasi, bukan ditebak.

- **Kartu "Deteksi masalah"** di beranda menampilkan tiga syarat utama (akses notifikasi,
  layanan terhubung, mesin suara siap), jumlah notifikasi masuk/dibacakan/dilewati, dan daftar
  masalah yang terdeteksi: izin belum diberikan, izin ada tetapi layanan tidak tersambung,
  belum ada aplikasi yang dipantau, mesin TTS gagal/ belum siap, voice belum terpasang, atau
  optimasi baterai yang mematikan proses background. Tiap masalah membawa tombol aksi ke
  pengaturan yang sesuai, dan tombol **Uji sekarang** menjalankan uji suara sekaligus
  mencatat hasilnya.
- **Log aktivitas** (juga bisa disalin sebagai laporan) mencatat tiap kejadian dengan kode
  tetap: layanan dibuat/tersambung/terputus, notifikasi masuk, notifikasi dibacakan, alasan
  sebuah notifikasi dilewati (`APP_NOT_ENABLED`, `DUPLICATE_BURST`, `ALREADY_SPOKEN`,
  `ONGOING`, `EMPTY_CONTENT`, `GROUP_SUMMARY`, `OWN_APP`), serta kegagalan mesin suara.
  Log disimpan di SharedPreferences sehingga tetap terbaca setelah proses dimatikan, tetapi
  **isi pesan tidak disimpan** - hanya nama paket, label aplikasi dan alasannya.
- Deteksi dilakukan oleh `DiagnosticsChecker` (murni, unit-tested) dan ditampilkan oleh
  `DiagnosticsCard` / `DiagnosticsSheet`. Tersambung atau tidaknya layanan dilaporkan oleh
  `NotifVoiceListenerService` sendiri, jadi service yang mati terlihat sebagai masalah, bukan
  sebagai diam.

## Bug yang diperbaiki di 1.0.3

1. **Notifikasi tidak dibacakan setelah aplikasi diaktifkan.** Urutan filter dulu membalik:
   dedupe dijalankan lebih dulu, sehingga notifikasi dari aplikasi yang belum aktif tetap
   dicatat ke ledger "sudah dibaca" (padahal tidak pernah dibacakan). Setelah aplikasi
   diaktifkan, notifikasi dengan key dan teks yang sama dibungkam selamanya. Sekarang
   `NotificationDispatchPolicy` mengecek daftar aplikasi aktif paling awal.
2. **Pengumuman hilang saat mesin TTS gagal disiapkan.** Kegagalan `TextToSpeech` hanya
   dicatat ke logcat, antrean dikosongkan, dan aplikasi tetap bisu sampai prosesnya mati.
   Sekarang mesin diinisialisasi ulang otomatis (hingga 3 percobaan), antrean dipertahankan,
   dan kegagalannya muncul di kartu deteksi masalah.
3. **Notifikasi yang gagal dibacakan tetap dianggap sudah dibaca.** `announce()` sekarang
   mengembalikan hasil; bila mesin suara belum siap, tanda "sudah dibaca" dibatalkan sehingga
   notifikasi berikutnya tetap dibacakan.
4. **Crash saat membaca notifikasi aplikasi lain.** `notification.extras` bisa melempar
   `BadParcelableException` (Parcelable milik aplikasi lain). Semua pembacaan extras kini
   dibungkus dan dicatat sebagai `NOTIFICATION_UNREADABLE`.
5. **Notifikasi baru bisa termakan baseline.** Saat listener tersambung, seluruh isi shade
   ditandai "sudah dibaca". Notifikasi yang masuk berdekatan dengan waktu koneksi ikut
   tertelan. Sekarang hanya notifikasi yang lebih tua dari 1,5 detik sebelum koneksi yang
   di-baseline, dan hanya untuk aplikasi yang memang dipantau.
6. **Layanan tidak pernah meminta sambung ulang.** `onListenerDisconnected()` kini memanggil
   `requestRebind()` sehingga layanan mencoba tersambung lagi pada OEM yang tidak melakukannya
   sendiri.

## Suara TTS

- Default **Otomatis** memilih voice Bahasa Indonesia terbaik dari mesin TTS perangkat:
  voice lokal/offline diprioritaskan, lalu yang terpasang, kualitas tertinggi, dan varian
  `id-ID`. Kalau perangkat sama sekali tidak punya voice Indonesia, aplikasi jatuh ke
  bahasa sistem (dulu perilaku ini yang membuat pengucapan terdengar Inggris).
- Tombol **Atur suara** membuka daftar voice dengan filter **Indonesia** / **Semua bahasa**,
  penanda **Online** dan **Belum terpasang**. Mengetuk voice langsung menerapkan dan
  memutar contoh suara.
- **Kecepatan bicara** dan **nada suara** bisa diatur lewat dua slider di sheet yang sama
  (0,5×–2,0×). Nilainya diterapkan seketika, diperdengarkan sebagai contoh saat geseran
  dilepas, dan bisa diulang lewat tombol **Pratinjau**. Kartu di beranda menampilkan
  nilai aktif, mis. *Kecepatan 1,2× · nada 1,0×*.
- Suara, kecepatan, dan nada disimpan di DataStore (`voice_preferences`) dan dipakai ulang
  oleh service, termasuk setelah proses aplikasi dimatikan. Memilih **Otomatis**
  mengembalikan ke pemilihan Indonesia terbaik.
- Bila belum ada voice Indonesia, tombol **Pengaturan TTS** membuka pengaturan mesin TTS
  untuk memasang data suara.

## Menjalankan

Prasyarat: JDK 17, Android SDK 35 (Android Studio Ladybug atau lebih baru).

1. Buka folder ini di Android Studio, biarkan Gradle sync.
2. Jalankan `app` di perangkat/emulator **Android 8.0 (API 26)+**.
3. Di aplikasi, tekan **Buka pengaturan** pada kartu izin. Di Android 11+ aplikasi
   membuka halaman detail Alih Suara di *Akses Notifikasi*; di versi lain daftar
   listener ditampilkan. Aktifkan **Alih Suara** di sana.
4. Kembali ke aplikasi, aktifkan switch aplikasi yang ingin didengarkan
   (mis. WhatsApp). Uji dengan tombol **Uji suara**.

Build dari terminal:

```bash
./gradlew :app:assembleDebug
```

## Rilis & signing

Build rilis ditandatangani dengan keystore lokal (dibuat khusus untuk proyek ini):

- **Keystore:** `keystore/alihsuara-release.jks`, alias `alihsuara`, RSA 2048 bit, berlaku 10.000 hari.
- **Kredensial:** `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`)
  dibaca oleh [app/build.gradle.kts](app/build.gradle.kts). Keduanya **git-ignored**.
- **Backup wajib.** Tanpa keystore + password yang sama, update aplikasi tidak bisa
  ditandatangani dengan identitas yang sama dan tidak bisa menimpa instalasi lama.

```bash
source .tools/env.sh
./gradlew :app:assembleRelease   # APK siap pasang
./gradlew :app:bundleRelease     # AAB untuk Play Store
```

Artefak siap pakai ada di `dist/`:

| File | Kegunaan |
| --- | --- |
| `dist/Alih-Suara-1.0.3.apk` | versi terbaru (1.0.3 / versionCode 4): notifikasi dari aplikasi yang dipantau kini benar-benar dibacakan, plus deteksi masalah di beranda |
| `dist/Alih-Suara-1.0.2.apk` | versi lama 1.0.2 (versionCode 3); tanda tangannya berbeda, lihat catatan tanda tangan di bawah |
| `dist/Alih-Suara-1.0.0.apk` | versi lama 1.0.0 (tanpa perbaikan di atas) |
| `dist/Alih-Suara-1.0.0.aab` | unggah ke Google Play Console |

`dist/Alih-Suara-1.0.1-diagnostik.apk` sengaja tidak dipakai lagi: versi itu masih
mengandung crash service yang diperbaiki di 1.0.2.

Sertifikat penandatangan (SHA-256):
`A2:40:B8:52:0B:51:59:09:25:40:47:83:3D:84:73:FE:BF:AF:F0:DE:4E:7D:E6:84:26:B1:6D:58:CF:C3:7A:3E`

**Catatan 1.0.3:** keystore 1.0.2 tidak lagi tersedia, jadi 1.0.3 ditandatangani dengan
keystore baru. Akibatnya APK 1.0.3 **tidak bisa menimpa** instalasi 1.0.2 — pengguna harus
uninstall 1.0.2 lebih dulu. Mulai 1.0.3, `keystore/alihsuara-release.jks` dan
`keystore.properties` yang sekarang wajib disimpan untuk semua rilis berikutnya.

Untuk rilis berikutnya, naikkan `versionCode` dan `versionName` di
[app/build.gradle.kts](app/build.gradle.kts) sebelum build ulang.

## Verifikasi

Dijalankan di mesin build ini (JDK 17, Android SDK 35, Gradle 8.9):

| Perintah | Hasil |
| --- | --- |
| `./gradlew :app:assembleDebug` | ✅ `app-debug.apk` (11 MB) |
| `./gradlew :app:testDebugUnitTest` | ✅ 39 test lulus (`SpokenNotificationLedgerTest`, `NotificationLedgerCodecTest`, `NotificationSpeechGateTest`, `SpeechTuningTest`, `VoiceSelectorTest`, `CrashReporterTest`, `ListenerServiceConstructionTest`, dan `MainActivityStartupTest` di API 26/30/31/33) |
| `./gradlew :app:lintDebug` | ✅ 0 error |
| `./gradlew :app:assembleRelease` | ✅ R8 minify + signed, `app-release.apk` (1,8 MB) |
| `./gradlew :app:bundleRelease` | ✅ signed AAB, `app-release.aab` (3,5 MB) |
| `apksigner verify` | ✅ APK Signature Scheme v2, 1 signer (`CN=Alih Suara`) |
| `jarsigner -verify` | ✅ `jar verified.` untuk AAB |

Toolchain portabel untuk build di mesin ini ada di `.tools/` (git-ignored):
`source .tools/env.sh && ./gradlew :app:assembleDebug`.

### Build 1.0.3 (2 November 2026)

| Pemeriksaan | Hasil |
| --- | --- |
| `./gradlew :app:testDebugUnitTest` | ✅ 70 tes lulus, 0 gagal (11 kelas, termasuk `NotificationDispatchPolicyTest`, `DiagnosticsCheckerTest`, `DiagnosticsStoreTest`) |
| `./gradlew :app:assembleRelease` | ✅ BUILD SUCCESSFUL, `app-release.apk` bertanda tangan (1,8 MB) |
| `apksigner verify` | ✅ APK Signature Scheme v2, 1 signer `CN=Alih Suara` |
| `aapt2 dump badging` | ✅ `com.example.notifvoice`, versionCode 4, versionName 1.0.3, minSdk 26, targetSdk 35 |

APK: `app/build/outputs/apk/release/app-release.apk`, salinannya `dist/Alih-Suara-1.0.3.apk`,
SHA-256 `503ddb577eab93d91dbe9eb09a735f012c97f22730f9b25baccac1c0ac2dc9a5`.

Diperiksa pada APK rilis: tidak `debuggable`, label `Alih Suara`, ikon adaptif `mipmap-anydpi-v26/ic_launcher.xml`
(+ PNG legacy mdpi–xxxhdpi), `minSdkVersion=26`, `targetSdkVersion=35`, service
`NotifVoiceListenerService` terdaftar dengan `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE`,
`exported=true`, dan intent-filter `android.service.notification.NotificationListenerService`.

**Belum diuji**: perilaku runtime di perangkat (penangkapan notifikasi nyata, suara TTS,
alur izin, dan tampilan Compose) karena tidak ada perangkat/emulator di lingkungan build ini.
Langkah uji manual ada di bagian *Menjalankan* di atas.

Cara cepat memeriksa perbaikan *tidak membaca ulang*: kirim beberapa notifikasi, biarkan
tetap di shade, lalu matikan-nyalakan izin akses notifikasi Alih Suara (atau `adb shell am
force-stop com.example.notifvoice`). Setelah service tersambung lagi, notifikasi lama tidak
boleh dibacakan, sedangkan notifikasi yang datang setelahnya tetap dibacakan.

## Catatan

- Daftar voice berasal dari mesin TTS yang aktif (biasanya *Google Speech Services*).
  Ketersediaan voice Indonesia bergantung pada data suara yang terpasang di perangkat.
- **POST_NOTIFICATIONS** tidak dibutuhkan agar service bisa membaca notifikasi. Izin ini
  disiapkan untuk pemberitahuan status milik Alih Suara sendiri di Android 13+, dan
  diminta hanya lewat tombol pada kartu izin (tidak memblokir fitur utama).
- Beberapa produsen (Xiaomi, Oppo, Vivo) membatasi proses background; jika service
  berhenti setelah beberapa lama, matikan optimasi baterai untuk Alih Suara.
- Label & ikon aplikasi dibaca lewat `PackageManager` dengan deklarasi `<queries>` untuk
  intent `MAIN/LAUNCHER`, sehingga tidak perlu izin `QUERY_ALL_PACKAGES` yang restriktif.
- Ganti `applicationId`/`namespace` bila ingin memakai nama paket sendiri.
- Kalau aplikasi berhenti saat dibuka, peluncuran berikutnya menampilkan layar **Aplikasi berhenti
  saat dibuka** berisi versi aplikasi, versi Android, perangkat, dan stack trace (`CrashReporter`),
  dengan tombol **Salin detail**. Laporan disimpan di `filesDir/last_crash.txt` dan dihapus
  setelah ditutup.
- **Jangan sentuh `Context` di constructor/inisialisasi properti** `Service`, `BroadcastReceiver`,
  atau `ContentProvider`. Sistem membuat objeknya lebih dulu lalu baru memasang base context,
  sehingga `applicationContext` di sana melempar `NullPointerException` (persis penyebab crash
  Galaxy S10 / Android 12 yang diperbaiki di 1.0.2). Gunakan `by lazy` atau inisialisasi di
  `onCreate()`; `ListenerServiceConstructionTest` menjaga aturan ini.
