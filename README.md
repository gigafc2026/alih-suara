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
6. `SpeechAnnouncer.announce()` mengucapkan judul + isi dengan voice yang aktif, dengan
   antrean agar tidak tumpang tindih.

Catatan: entri ledger dihapus ketika pemilik **menutup atau membuka** notifikasi itu
(`REASON_CANCEL`, `REASON_CANCEL_ALL`, `REASON_CLICK`). Jadi pengingat berulang dengan teks
sama tetap dibacakan lagi pada kemunculan berikutnya, sedangkan notifikasi yang masih
terbengkalai di shade tidak diulang.

Judul diambil dari `EXTRA_TITLE`/`EXTRA_TITLE_BIG`; isi dari `EXTRA_BIG_TEXT`,
`EXTRA_TEXT`, `EXTRA_SUMMARY_TEXT`, lalu `EXTRA_TEXT_LINES`. Teks panjang dipotong ±280 karakter.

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
| `dist/Alih-Suara-1.0.2.apk` | versi terbaru (1.0.2 / versionCode 3): perbaikan baca-ulang notifikasi, perbaikan crash saat listener service dibuat, dan layar laporan kesalahan |
| `dist/Alih-Suara-1.0.0.apk` | versi lama 1.0.0 (tanpa perbaikan di atas) |
| `dist/Alih-Suara-1.0.0.aab` | unggah ke Google Play Console |

`dist/Alih-Suara-1.0.1-diagnostik.apk` sengaja tidak dipakai lagi: versi itu masih
mengandung crash service yang diperbaiki di 1.0.2.

Sertifikat penandatangan (SHA-256):
`41:86:21:61:DE:92:ED:1E:6A:01:F6:E6:CE:21:24:DF:37:92:DC:AA:3C:53:F4:7E:A7:99:63:A9:2A:12:8C:E6`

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
