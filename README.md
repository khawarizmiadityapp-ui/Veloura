# Veloura — Liquid Glassroom Music Player

[![Download Veloura APK](https://img.shields.io/badge/Download-Veloura%20APK-10B981?style=for-the-badge&logo=android&logoColor=white)](https://github.com/khawarizmiadityapp-ui/Veloura/releases/latest)
[![Latest Release](https://img.shields.io/github/v/release/khawarizmiadityapp-ui/Veloura?style=for-the-badge&color=0EA5E9&label=Version)](https://github.com/khawarizmiadityapp-ui/Veloura/releases/latest)
[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/khawarizmiadityapp-ui/Veloura/releases/latest)

> **Ingin langsung mencoba di HP Android?** Klik tombol **Download Veloura APK** di atas (atau buka halaman [Releases](https://github.com/khawarizmiadityapp-ui/Veloura/releases/latest)), unduh `app-release.apk` di bagian **Assets**, lalu install di perangkat Android (minimal Android 7.0 / API 24).

**Veloura** adalah aplikasi pemutar musik Android modern yang mengusung identitas visual **“Liquid Glassroom”** — memadukan estetika kaca transparan yang halus, animasi berbasis fisika 60/120fps, palet warna dinamis mengikuti sampul album, serta mesin audio hybrid yang stabil bahkan saat bermain game di latar belakang.

Dibangun 100% menggunakan **Kotlin + Jetpack Compose** (tanpa XML layout), **Material 3**, **Android Media3 (ExoPlayer + MediaSession)**, dan arsitektur **Clean Architecture / MVVM** (`minSdk 24` – `targetSdk 35`).

---

## ✨ Fitur Utama

### 1. Identitas Visual & Tema Adaptif
- **4 Mode Tema**: **Light Glass**, **Dark Glass**, **Paper (Kertas)**, dan **Otomatis** mengikuti sistem.
- **Transparansi Kaca Veloura (`25% – 95%`)**: Slider real-time dengan preset cepat (*Bening 35%*, *Buram 75%*, *Pekat 95%*) dan pratinjau langsung di menu Setelan.
- **Glass Aurora & Dynamic Album Artwork**: Latar belakang aurora mengalir lembut yang mengekstrak dan menyesuaikan palet warna secara otomatis dari sampul album lagu yang sedang diputar.

### 2. Floating Mini Player (Liquid Glass Overlay di Luar Aplikasi)
- Muncul otomatis mengambang saat keluar dari Veloura dalam keadaan lagu diputar (dapat diaktifkan/nonaktifkan di **Setelan → Pemutaran**).
- **Real-Time Background Blur (Android 12+)**: Menggunakan `FLAG_BLUR_BEHIND` (`WindowManager`) untuk efek kaca buram yang benar-benar memburamkan layar di belakangnya.
- **2 Mode Tampilan**:
  - **Mode Ringkas**: Kartu kaca transparan berisi judul, artis, seek bar real-time yang bisa digeser, dan kontrol Prev / Play-Pause / Next.
  - **Mode Lengkap**: Artwork kotak besar, judul & artis, tombol Favorit, progress bar dengan waktu berjalan & sisa waktu, kontrol transport, serta **slider Volume media sistem** langsung.
- Bebas digeser ke mana saja di layar; ketuk judul atau artwork untuk langsung kembali ke Veloura.

### 3. Sistem Animasi & Interaksi (Motion Experience)
- **Essential Motion**: Transisi halaman directional, Shared Element Transition (artwork, judul, artis) saat membuka Full Player, `MorphingPlayPauseIcon` (Canvas vector morph), dan `AnimatedFavoriteHeart` dengan efek *shockwave & sparkle burst*.
- **Signature Experience**: Floating Artwork dengan efek *3D swipe tilt* untuk berpindah lagu, `SonicLineVisualizer` gelombang harmonik ganda, serta **GlassBottomBar** yang mendukung *press-and-drag scrubbing* dengan liquid glass pill yang meluncur mengikuti jari.
- **Advanced Interaction**:
  - Gesture **double-tap** (`-10d` kiri, `+10d` kanan, Like tengah) di Full Player.
  - **Queue Drag & Drop** langsung di `QueueSheet` untuk mengatur urutan antrean.
  - **Library & Playlist Card Motion**: Animasi *fade + slide-up* bertahap (*stagger*), efek *scale* ringan pada artwork saat disentuh, dan efek *visual lift* pada card yang dipilih.

### 4. Lirik Sinkron Editorial (`GlassLyricsView`)
- Tipografi editorial tebal dan bersih (tanpa kotak/badge berlebihan) dengan hierarki opacity jelas antara baris yang sudah lewat, baris aktif, dan baris berikutnya.
- Efek *fade-out* halus di ujung atas & bawah, auto-scroll terpusat, serta **ketuk baris lirik untuk langsung melompat** ke detik tersebut.
- Mengambil lirik sinkron (LRC) & lirik polos secara gratis langsung dari **LRCLIB** tanpa API key.

### 5. Playlist, Rekomendasi & Penyimpanan Offline
- **Impor & Sinkronisasi Spotify**: Tempel tautan playlist Spotify untuk mencocokkan dan mengimpor lagu ke Veloura, lengkap dengan tombol sinkronisasi ulang.
- **Lagu yang Direkomendasikan**: Bagian rekomendasi ala Spotify di bagian bawah halaman detail playlist berdasarkan artis di dalam playlist, dilengkapi tombol **`+ Tambah`** instan dan **`Segarkan`**.
- **Mode Offline**: Unduh lagu tunggal atau *batch download* seluruh isi playlist ke penyimpanan internal HP agar tetap bisa diputar tanpa internet.
- **Sleep Timer**: Jadwalkan jeda otomatis berdasarkan durasi menit atau berhenti setelah lagu saat ini selesai.

---

## ⚡ Arsitektur Audio & Stream Resolution (Hybrid Engine)

Veloura menggunakan pendekatan **Hybrid Stream Resolution** untuk memastikan audio cepat dimulai, stabil, dan bebas blokir:

```text
[Veloura Android App]
   ├── 1. Primary: On-Device YouTube Engine (InnerTube API - ANDROID_VR)
   │      └── Menggunakan koneksi langsung HP pengguna (bebas blokir IP Cloud / Anti-Bot)
   │
   └── 2. Fallback: Backend Service (https://veloura.sentinelofc.web.id/ / backend/server.py)
          └── Pencarian, rekomendasi lagu, impor playlist Spotify, dan cadangan stream URL
```

### Optimasi Pemutaran Latar Belakang, Gaming & Anti-Stutter
- **Gapless Pre-Queueing di ExoPlayer**: Lagu berikutnya dipersiapkan langsung ke ExoPlayer (`addMediaItem` + `onMediaItemTransition`) dengan `C.WAKE_MODE_NETWORK` dan `transitionWakeLock`, sehingga transisi lagu ke-1 → ke-2 tetap mulus tanpa kehilangan AudioFocus atau terhenti saat bermain game di layar depan.
- **Audio-Optimized Buffering**: Menggunakan custom `DefaultLoadControl` (`minBufferMs = 30s`, `maxBufferMs = 90s`, `bufferForPlaybackMs = 1.5s`, `bufferForPlaybackAfterRebufferMs = 3s`) dengan penundaan pre-queue lagu berikutnya hingga lagu aktif stabil (`>= 8 detik`) agar tidak berebut bandwidth.
- **Audio Focus & Noisy Handling**: Otomatis menjeda saat earphone/headset terlepas atau panggilan telepon masuk.

### Endpoint Backend (Opsional / Self-Host)
Backend Python (`backend/server.py`) berjalan sebagai server produksi default di `https://veloura.sentinelofc.web.id/` dan juga dapat dijalankan secara lokal:
- `GET /api/health` — Status kesehatan server.
- `GET /api/search?q={query}&category={songs}` — Pencarian lagu.
- `GET /api/track/{id}` — Detail metadata track.
- `GET /api/stream/{id}` — Ekstraksi audio stream URL cadangan.
- `GET /api/recommendations` — Rekomendasi lagu populer, made for you, dan trending.
- `POST /api/spotify/import` — Membaca metadata playlist dari URL Spotify.

Menjalankan backend secara lokal:
```bash
python backend/server.py
```
URL server dapat diubah atau direset kapan saja lewat menu **Setelan** di dalam aplikasi.

---

## 🏛️ Struktur Proyek

```text
com.glassroom.music
├── data
│   ├── local
│   │   ├── GlassroomDbHelper.kt      (SQLite Open Helper + reactive invalidation signals)
│   │   ├── LocalDataSource.kt        (CRUD Playlist, PlaylistTrack, Track, Favorites, History)
│   │   ├── OfflineAudioManager.kt    (Download & manajemen penyimpanan audio offline)
│   │   └── PreferencesManager.kt     (DataStore: tema, transparansi, overlay, sesi putar, server URL)
│   ├── remote
│   │   ├── MusicApiService.kt        (Retrofit endpoints)
│   │   ├── NetworkClient.kt          (Dynamic base URL Retrofit & OkHttp)
│   │   └── dto/NetworkDto.kt         (DTO Models)
│   └── repository
│       ├── MusicRepositoryImpl.kt    (On-device stream resolution, search, Spotify import, LRCLIB)
│       └── PlaylistRepositoryImpl.kt (Manajemen playlist, reorder, & favorit lokal)
│
├── domain
│   ├── model                         (@Immutable Track, Playlist, Lyrics, SpotifyImportState, MusicSource)
│   └── repository                    (MusicRepository, PlaylistRepository)
│
├── playback
│   ├── MusicService.kt               (Media3 MediaSessionService + Foreground Notification)
│   └── PlayerManager.kt              (ExoPlayer, custom LoadControl, gapless pre-queue, sleep timer)
│
├── ui
│   ├── components/                   (GlassCard, GlassBottomBar, GlassSongCard, GlassPlaylistCard,
│   │                                  MotionPrimitives, VelouraBackdrop, GlassSlider, dll.)
│   ├── overlay/                      (FloatingPlayerService — Liquid Glass Overlay 2 Mode)
│   ├── theme/                        (Color, Type, Theme tokens, ArtworkPalette)
│   ├── navigation/                   (Screen routes)
│   ├── home/                         (HomeScreen + HomeViewModel)
│   ├── search/                       (SearchScreen + SearchViewModel)
│   ├── library/                      (LibraryScreen + LibraryViewModel)
│   ├── playlist/                     (PlaylistsScreen, PlaylistDetailScreen, PlaylistViewModel)
│   ├── player/                       (FullPlayerScreen, GlassLyricsView)
│   ├── queue/                        (QueueSheet dengan Drag & Drop)
│   ├── settings/                     (SettingsScreen)
│   └── GlassroomApp.kt               (Root NavHost, Shared Element Transitions, Mini & Full Player)
│
├── di
│   └── GlassroomContainer.kt         (Dependency container singleton)
│
├── MainActivity.kt                   (Edge-to-edge host, lifecycle auto-show/hide Floating Overlay)
└── GlassroomApplication.kt           (App entry point & Coil RGB565 disk/memory cache)
```

---

## 🚀 Performa & Optimasi Release

- **Compose Stability**: Model domain dan konfigurasi tema ditandai `@Immutable`, dengan caching `Brush` untuk meminimalkan recomposition.
- **Optimasi Artwork**: Coil menggunakan `RGB_565` dengan ukuran decode eksplisit dan cache memori/disk terpisah.
- **R8 Minification & Resource Shrinking**: Build release mengaktifkan `isMinifyEnabled = true` dan `isShrinkResources = true` dengan aturan ProGuard khusus Media3, Retrofit, Gson, dan Coil.

---

## 📦 Build & Instalasi

### Build APK Release (Direkomendasikan — Teroptimasi R8)
```bash
.\gradlew.bat assembleRelease
```
Output APK berada di:
`app/build/outputs/apk/release/app-release.apk`

### Build APK Debug
```bash
.\gradlew.bat assembleDebug
```
Output APK berada di:
`app/build/outputs/apk/debug/app-debug.apk`
