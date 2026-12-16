# Veloura — Liquid Glassroom Music Player

[![Download Veloura APK](https://img.shields.io/badge/Download-Veloura%20APK-10B981?style=for-the-badge&logo=android&logoColor=white)](https://github.com/khawarizmiadityapp-ui/Veloura/releases/latest)
[![Latest Release](https://img.shields.io/github/v/release/khawarizmiadityapp-ui/Veloura?style=for-the-badge&color=0EA5E9&label=Version)](https://github.com/khawarizmiadityapp-ui/Veloura/releases/latest)
[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/khawarizmiadityapp-ui/Veloura/releases/latest)

> **Ingin langsung mencoba di HP Android?** Klik tombol **Download Veloura APK** di atas (atau buka halaman [Releases](https://github.com/khawarizmiadityapp-ui/Veloura/releases/latest)), unduh `app-release.apk` di bagian **Assets**, lalu install di perangkat Android (minimal Android 7.0 / API 24). Untuk update versi berikutnya, kamu juga bisa mengecek langsung dari dalam aplikasi lewat **Setelan → Tentang → Cek Pembaruan Aplikasi**.

**Veloura** adalah aplikasi pemutar musik Android modern yang mengusung identitas visual **“Liquid Glassroom”** — memadukan estetika kaca transparan yang halus, animasi berbasis fisika 60/120fps, palet warna dinamis mengikuti sampul album, analitik dengar lokal di perangkat, serta mesin audio hybrid yang stabil bahkan saat bermain game di latar belakang.

Dibangun 100% menggunakan **Kotlin + Jetpack Compose** (tanpa XML layout), **Material 3**, **Android Media3 (ExoPlayer + MediaSession)**, SQLite lokal, dan arsitektur **Clean Architecture / MVVM** (`minSdk 24` – `targetSdk 35`).

---

## ✨ Fitur Utama

### 1. Identitas Visual, Beranda & Jelajahi (Explore)
- **4 Mode Tema Adaptif**: **Light Glass**, **Dark Glass**, **Paper (Kertas)**, dan **Otomatis** mengikuti sistem.
- **Transparansi Kaca Veloura (`25% – 95%`)**: Slider real-time dengan preset cepat (*Bening 35%*, *Buram 75%*, *Pekat 95%*) dan pratinjau langsung di menu Setelan.
- **Glass Aurora & Dynamic Album Artwork**: Latar belakang aurora mengalir lembut yang mengekstrak dan menyesuaikan palet warna secara otomatis dari sampul album lagu yang sedang diputar.
- **Beranda Modern**: Dilengkapi **Hero Mix Banner Carousel**, kartu **Baru Diputar** dengan tombol Play melayang, kartu ringkas **Listening Insights 7 Hari**, panel **Lagu Populer**, koleksi Playlist, dan tangga **Trending Sekarang**.
- **Halaman Cari & Jelajahi**: Grid Bento kategori warna kaca (*Pop, Electronic, ROCK ANTHEMS, Hip-Hop, Indie*), kartu **Mood & Suasana** (*Santai Malam, Fokus Kerja, Olahraga, Perjalanan*), **Trending Sekarang**, serta pencarian **Artis** yang menormalisasi & menggabungkan katalog lagu artis dengan rapi.

### 2. Veloura Listening Insights (100% Lokal di Perangkat)
- Dashboard analitik musik pribadi yang tersimpan sepenuhnya di **SQLite lokal perangkat (`glassroom_music.db`, tabel `play_events`)** — tanpa cloud, tanpa Firebase/Supabase, dan tanpa mengirim riwayat ke server.
- **Pelacakan Sesi Akurat (`PlaybackSessionTracker`)**:
  - Hanya mencatat lagu yang benar-benar diputar (tidak mencatat track yang sekadar di-preload/antre).
  - Pause/resume tidak membuat duplikat sesi, dan durasi buffering/jeda tidak ikut dihitung.
  - Aturan kualifikasi terpusat (`>= 30 detik` atau `>= 50%` untuk lagu pendek), checkpoint periodik, dan pemulihan aman jika proses aplikasi dimatikan OS.
- **Statistik Lengkap**: Overview 2×2 (*Waktu Dengar, Total Putar, Lagu Unik, Artis Unik*), grafik batang **Aktivitas Harian** interaktif (native Compose `Canvas`) + ringkasan 7 & 30 hari, **Top 10 Tracks**, **Top Artists**, dan **Recently Played** dengan filter rentang tanggal (*7 Hari, 30 Hari, Semua*).

### 3. Audio Equalizer, Bass Boost & Kecepatan Putar
- **Liquid Glass EQ (`AudioEqualizerController`)**: Equalizer 5-band native Android (`Equalizer` + `BassBoost`) yang terhubung langsung ke `audioSessionId` ExoPlayer.
- **6 Preset Instan**: *Flat, Bass Boost, Pop, Rock, Vokal, Santai Malam*, plus pengaturan band manual (`dB`) dan slider **Bass Boost (`0% – 100%`)**.
- **Kecepatan & Vibe**: Kontrol playback speed (`0.75x – 1.50x`) serta preset cepat **Normal**, **Slowed** (`0.85x`), dan **Nightcore** (`1.20x`) langsung dari tombol **`EQ`** di Full Player atau menu Setelan.

### 4. Lirik Imersif & Share Kartu Lirik (PNG)
- **Lirik Rata Tengah dengan Luminous Glow (`GlassLyricsView`)**: Tanpa kotak pembatas, teks aktif bercahaya lembut dengan *depth falloff* bertahap, fade-out halus atas & bawah, auto-scroll terpusat, dan *tap-to-seek* langsung dari **LRCLIB** (gratis tanpa API key).
- **Mode Lirik Penuh + Kontrol Lengkap**: Kartu header kaca ringkas di atas, area lirik lega di tengah, dengan seekbar, kontrol transport, dan tombol fitur tetap tersedia di bawah.
- **Bagikan Kartu Lirik (`LyricCardShareHelper`)**: Saat membuka lirik, ketuk **Bagikan** untuk langsung menghasilkan kartu **Liquid Glass PNG (1080×1350)** berisi 3 baris lirik aktif, artwork, judul, artis, dan watermark *VELOURA* — siap dibagikan ke WhatsApp Status / Instagram Story.

### 5. Floating Mini Player (Liquid Glass Overlay di Luar Aplikasi)
- Muncul otomatis mengambang saat keluar dari Veloura dalam keadaan lagu diputar (dapat diatur di **Setelan → Pemutaran**).
- **Real-Time Background Blur (Android 12+)**: Menggunakan `FLAG_BLUR_BEHIND` (`WindowManager`).
- **2 Mode Tampilan**: Mode Ringkas (judul, artis, seek bar, kontrol) dan Mode Lengkap (artwork kotak besar, tombol Favorit, sisa waktu, serta **slider Volume media sistem**). Bebas digeser ke mana saja di layar.

### 6. Sistem Animasi, Playlist, Offline & Cadangan Lokal
- **Motion Experience**: Shared Element Transition, `MorphingPlayPauseIcon`, `AnimatedFavoriteHeart`, `SonicLineVisualizer`, *press-and-drag scrubbing* di `GlassBottomBar`, double-tap gesture (`-10d` / `+10d` / Like), Queue Drag & Drop, serta *staggered fade + slide-up*, *artwork touch scale*, dan *visual lift* di Library & Playlist.
- **Spotify Import & Rekomendasi Playlist**: Impor & sinkronisasi playlist Spotify, ditambah bagian **Lagu yang Direkomendasikan** di bagian bawah detail playlist.
- **Mode Offline & Sleep Timer**: Unduh lagu tunggal maupun *batch download* satu playlist sekaligus ke penyimpanan internal HP, serta jadwal Sleep Timer (menit / akhir lagu).
- **Cadangkan & Pulihkan Lokal (`.json`)**: Ekspor dan impor seluruh Playlist, Favorit, Track, dan Listening Insights ke 1 file `.json` offline melalui Android Storage Access Framework (SAF).
- **In-App Update Checker**: Cek & unduh rilis terbaru langsung dari GitHub Releases lewat **Setelan → Tentang**.

---

## ⚡ Arsitektur Audio & Stabilitas Pemutaran

```text
[Veloura Android App]
   ├── 1. Primary: On-Device YouTube Engine (InnerTube API - VISIONOS / ANDROID_VR)
   │      └── Menggunakan koneksi langsung HP pengguna (bebas blokir IP Cloud / Anti-Bot)
   │
   └── 2. Fallback: Backend Service (https://veloura.sentinelofc.web.id/ / backend/server.py)
          └── Pencarian, rekomendasi lagu, impor playlist Spotify, dan cadangan stream URL
```

- **Gapless Pre-Queueing & Background/Gaming Playback**: Lagu berikutnya dipersiapkan langsung di ExoPlayer (`addMediaItem` + `onMediaItemTransition`) dengan `C.WAKE_MODE_NETWORK` dan `transitionWakeLock` agar tidak terhenti saat bermain game di layar depan.
- **Audio-Optimized Buffering**: Custom `DefaultLoadControl` (`minBufferMs = 30s`, `maxBufferMs = 90s`, `bufferForPlaybackMs = 1.5s`, `bufferForPlaybackAfterRebufferMs = 3s`) dengan penundaan pre-queue hingga lagu aktif stabil (`>= 8 detik`).
- **Auto-Retry Bertahap & Resume Posisi**: Saat jaringan kedip atau pindah Wi-Fi ↔ 4G/5G (`HTTP 403`), player otomatis mencoba pemulihan hingga 2× dengan URL baru dan melanjutkan tepat dari detik terakhir.
- **Autoplay Anti-Repetisi (`AutoplayRecommendationSelector`)**: Menyaring variasi upload judul yang sama (*Lyrics, Official Audio, Live, Slowed*), menghindari loop artis yang sama terus-menerus, dan memfilter mix berdurasi panjang.

---

## 🏛️ Struktur Proyek

```text
com.glassroom.music
├── data
│   ├── local
│   │   ├── GlassroomDbHelper.kt          (SQLite v3: tracks, playlists, favorites, history, play_events)
│   │   ├── LocalDataSource.kt            (CRUD lokal & query play_events)
│   │   ├── LocalBackupManager.kt         (Export/Import cadangan 1 file .json via SAF)
│   │   ├── OfflineAudioManager.kt        (Download & penyimpanan audio offline)
│   │   └── PreferencesManager.kt         (DataStore: tema, transparansi, overlay, sesi putar, server URL)
│   ├── remote
│   │   ├── AppUpdateChecker.kt           (Cek rilis terbaru dari GitHub Releases API)
│   │   ├── MusicApiService.kt            (Retrofit endpoints)
│   │   ├── NetworkClient.kt              (Dynamic base URL Retrofit & OkHttp)
│   │   └── dto/NetworkDto.kt             (DTO Models)
│   └── repository
│       ├── MusicRepositoryImpl.kt        (On-device stream resolution, search, Spotify import, LRCLIB)
│       ├── PlaylistRepositoryImpl.kt     (Manajemen playlist, reorder, & favorit lokal)
│       └── ListeningInsightsRepositoryImpl.kt (Agregasi & caching statistik lokal)
│
├── domain
│   ├── model                             (@Immutable Track, Playlist, Lyrics, ListeningInsights, dll.)
│   └── repository                        (MusicRepository, PlaylistRepository, ListeningInsightsRepository)
│
├── playback
│   ├── MusicService.kt                   (Media3 MediaSessionService + Foreground Notification)
│   ├── PlayerManager.kt                  (ExoPlayer, custom LoadControl, auto-retry, speed/pitch, sleep timer)
│   ├── AudioEqualizerController.kt       (Native Android Equalizer & BassBoost)
│   ├── PlaybackSessionTracker.kt         (Pelacak sesi dengar akurat berbasis monotonic clock)
│   └── AutoplayRecommendationSelector.kt (Filter anti-duplikat judul & variasi artis autoplay)
│
├── ui
│   ├── components/                       (GlassCard, GlassBottomBar, VelouraDiscoveryComponents, MotionPrimitives, dll.)
│   ├── overlay/                          (FloatingPlayerService — Liquid Glass Overlay 2 Mode)
│   ├── insights/                         (ListeningInsightsScreen + ListeningInsightsViewModel)
│   ├── home/                             (HomeScreen + HomeViewModel)
│   ├── search/                           (SearchScreen + SearchViewModel)
│   ├── library/                          (LibraryScreen + LibraryViewModel)
│   ├── playlist/                         (PlaylistsScreen, PlaylistDetailScreen, PlaylistViewModel)
│   ├── player/                           (FullPlayerScreen, GlassLyricsView, EqualizerDialog, LyricCardShareHelper)
│   ├── queue/                            (QueueSheet dengan Drag & Drop)
│   ├── settings/                         (SettingsScreen)
│   └── GlassroomApp.kt                   (Root NavHost, Shared Element Transitions, Mini & Full Player)
│
├── di/GlassroomContainer.kt              (Singleton dependency container)
├── MainActivity.kt                       (Edge-to-edge host, lifecycle auto-show/hide Floating Overlay)
└── GlassroomApplication.kt               (App entry point & Coil RGB565 cache)
```

---

## 📦 Build, Testing & Rilis Otomatis

### Build APK Debug (Terpisah — Aman Berdampingan dengan Veloura Utama)
Build debug memakai `applicationIdSuffix = ".debug"` (`com.glassroom.music.debug`, label **Veloura Debug**) sehingga bisa di-install bersamaan tanpa menimpa data Veloura utama:
```bash
.\gradlew.bat assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

### Menjalankan Unit Test
```bash
.\gradlew.bat testDebugUnitTest
```

### Build APK Release (Teroptimasi R8)
```bash
.\gradlew.bat assembleRelease
```
Output: `app/build/outputs/apk/release/app-release.apk`

### Rilis Otomatis via GitHub Actions
Push tag versi baru (contoh `v1.2.0`) akan otomatis memicu workflow [android-release.yml](file:///c:/Users/khawarizmi/AndroidStudioProjects/Veloura/.github/workflows/android-release.yml) untuk mem-build APK tertanda tangan dan menerbitkannya di **GitHub Releases**.

---

## 👤 Pembuat Aplikasi

**Khawarizmi Aditya Pratama Putra**
