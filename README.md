<div align="center">

<img src="screenshots/logo.png?v=3" width="96" alt="Photon Gallery Logo" />

# Photon Gallery

**Open-source, privacy-first Android gallery built with Jetpack Compose and Material 3 Expressive.**

<br/>

<p align="center">
  <a href="https://github.com/Bn5prS/Photon_Gallery/releases/latest"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-version.svg"><img src="assets/readme/light/badge-version.svg" alt="v4.4.5" height="32"></picture></a>
  <a href="https://github.com/Bn5prS/Photon_Gallery/stargazers"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-stars.svg"><img src="assets/readme/light/badge-stars.svg" alt="182 Stars" height="32"></picture></a>
  <a href="https://github.com/Bn5prS/Photon_Gallery/releases"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-downloads.svg"><img src="assets/readme/light/badge-downloads.svg" alt="14.9K+ Downloads" height="32"></picture></a>
  <a href="LICENSE"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-license.svg"><img src="assets/readme/light/badge-license.svg" alt="GPL-3.0" height="32"></picture></a>
</p>

<p align="center">
  <a href="https://developer.android.com/about/versions/12"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-android.svg"><img src="assets/readme/light/badge-android.svg" alt="Android 12+" height="28"></picture></a>
  <a href="https://kotlinlang.org"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-kotlin.svg"><img src="assets/readme/light/badge-kotlin.svg" alt="Kotlin 2.2" height="28"></picture></a>
  <picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-m3e.svg"><img src="assets/readme/light/badge-m3e.svg" alt="Material 3 Expressive" height="28"></picture>
  <a href="CONTRIBUTING.md"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-prs.svg"><img src="assets/readme/light/badge-prs.svg" alt="PRs Welcome" height="28"></picture></a>
</p>

<br/>

<p align="center">
  <a href="https://github.com/Bn5prS/Photon_Gallery/releases/latest">
    <picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/btn-download.svg"><img src="assets/readme/light/btn-download.svg" height="44" alt="Download v4.4.5 APK"></picture>
  </a>
</p>

</div>

---

## Screenshots

<p align="center">
  <img src="screenshots/showcase-main.png" alt="Photon Gallery — Photos, Albums, Collections & Search" width="100%" />
</p>

<br/>

<p align="center">
  <img src="screenshots/showcase-tools.png" alt="Photon Gallery — Subject Cutout, QR Links, Video Player, Editor & Settings" width="100%" />
</p>

---

## Key Features

- **Media Timeline**: Configurable grid columns, burst photo stacks, fast scrolling, and pinned albums.
- **Material 3 Expressive**: 16 curated color palettes, AMOLED black mode, shape morphing, 5 home screen icon styles, and variable typography.
- **Viewer & Video Player**: Edge-to-edge zoom, Ultra HDR support, EXIF sheet, capsule scrubber, auto-loop playback toggle, and organized video controls.
- **Subject Cutout & QR Links**: Press and hold any photo to lift its main subject with Copy/Save/Share pills, plus automatic floating pills for links inside QR codes and barcodes.
- **Smart Search & Text Scan**: Find photos by natural-language description (MobileCLIP2) and copy text directly from images (PaddleOCR PP-OCRv5).
- **People & Places**: Face clustering (YuNet + MobileFaceNet) with merge controls plus an interactive OpenStreetMap photo map.
- **Collections & Albums**: Auto-grouped documents, capture modes, favorites, screenshots, videos, separate same-name albums with merge toggle, and folder exclusions.
- **Editor & Stitch Tool**: Filters, color adjustments, markup (pen, highlighter, blur redaction, text), and multi-frame stitching.
- **Cleaner & Trash**: Perceptual duplicate detection and soft-delete trash ordered by deletion time.
- **Private Space**: Biometric and PIN-locked vault hidden from Android's media store.

---

## Network Usage & Privacy

Photon Gallery includes no ads, analytics, crash telemetry, or cloud sync. Media indexing, search, face clustering, text recognition, QR scanning, editing, and duplicate cleanup run without internet access.

Network requests only occur for these optional features:

| Feature | Destination | Trigger | Purpose |
|---|---|---|---|
| **App Updates** | `api.github.com` | Update check / manual tap | Fetches release notes and APK metadata; downloads only on confirmation. |
| **AI Model Packs** | `github.com` (Releases) | First search, OCR, or cutout setup | Downloads MobileCLIP2 / PP-OCRv5 / EdgeSAM weights once, verified by SHA-256. |
| **Photo Map** | `*.tile.openstreetmap.org` | Opening Map view | Loads and caches map tiles for geotagged media. |
| **Place Names** | Android System Geocoder | Background indexing | Resolves GPS coordinates to city and country labels via system service. |
| **Google Lens** | Installed Google Lens app | Tapping Lens in viewer | Hands off the selected photo to Android's Lens intent with no direct network call. |

---

## App Permissions

| Permission | Category | Purpose |
|---|---|---|
| `READ_MEDIA_IMAGES` | Media | Read and display photos on Android 13+. |
| `READ_MEDIA_VIDEO` | Media | Play videos on Android 13+. |
| `READ_MEDIA_VISUAL_USER_SELECTED` | Media | Supports selected-photos-only access on Android 14+. |
| `READ_EXTERNAL_STORAGE` | Media | Read media on Android 12. |
| `MANAGE_EXTERNAL_STORAGE` | File Management | Move, rename, and delete files across albums/SD cards, and move items into Private Space. |
| `INTERNET` | Network | Map tiles, one-time model pack downloads, and update checks. |
| `ACCESS_NETWORK_STATE` | Network | Checks connectivity before update or model downloads. |
| `REQUEST_INSTALL_PACKAGES` | Updater | Lets Android install a downloaded APK update after confirmation. |
| `POST_NOTIFICATIONS` | Notifications | Indexing, model download, and update progress notifications on Android 13+. |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_DATA_SYNC` | Background Work | Finishes media indexing smoothly in the background. |
| `VIBRATE` | System | Haptic feedback for gestures, editor tools, and the vault PIN pad. |
| `USE_BIOMETRIC` | Security | Fingerprint or face unlock for Private Space. |

---

## Tech Stack

| Layer | Technology |
|---|---|
| **UI** | Jetpack Compose, Material 3 Expressive, Material Symbols icons |
| **Architecture** | MVVM, ViewModel, Room (SQLite + FTS5) |
| **Image Loading** | Coil 3 (GIF, WebP, HEIF, RAW/DNG, SVG, Video thumbnails) |
| **AI & Vision** | ONNX Runtime 1.22 (MobileCLIP2, YuNet, MobileFaceNet, PP-OCRv5, EdgeSAM), ZXing Core |
| **Navigation** | Compose Navigation with Shared Element Transitions |
| **Maps** | osmdroid (OpenStreetMap with disk caching) |
| **Media** | Media3 / ExoPlayer |
| **Background** | WorkManager |
| **Min / Target SDK** | API 31 (Android 12) / API 37 |

---

## Getting Started

### Prerequisites
- Android Studio Meerkat or newer
- JDK 11+
- Android SDK with API 37

### Build & Deploy

```bash
git clone https://github.com/Bn5prS/Photon_Gallery.git
cd Photon_Gallery

# Compile debug build
./gradlew compileDebugKotlin

# Assemble release APK (requires signing config)
./gradlew assembleRelease

# Install on connected device
adb install -r app/build/outputs/apk/release/app-release.apk
```

> Release builds require a signing config — see Android's [app signing guide](https://developer.android.com/studio/publish/app-signing).

---

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for architecture notes, code style, and PR checks:

1. **Fork** the repository
2. **Branch**: `git checkout -b feature/your-feature`
3. **Commit**: `git commit -m "feat: add your feature"`
4. **Verify**: `./gradlew lint testDebugUnitTest`

---

## License & Attribution

Photon Gallery is licensed under the **GNU General Public License v3.0 (GPLv3)** with **Section 7 Additional Terms & Anti-Theft Provisions**:

- **Attribution & Legal Notices (Section 7b):** Copies, forks, and derivative works must preserve original copyright notices, author attribution (`Bn5prS`), and repository links (`https://github.com/Bn5prS/Photon_Gallery`) in source code and About/Legal screens.
- **Origin Integrity (Section 7c):** Do not misrepresent the origin of this software or claim authorship of the original code, UI design, or search/face algorithms. Unofficial forks must be clearly labeled.
- **Trademark & Branding (Section 7e):** The "Photon Gallery" name, icon, branding, and package namespace (`com.inferno.gallery`) may not be used to brand derived works without prior written permission.
- **Store Re-Packaging:** Redistributing this app with ads, trackers, or paywalls on app stores (Google Play, Amazon Appstore, GetApps, etc.) without substantial functional changes and explicit author permission is prohibited.

See [LICENSE](LICENSE) for complete terms and [LICENSES.md](LICENSES.md) for third-party font and icon notices.

---

<div align="center">

Built with Kotlin & Jetpack Compose · [Bn5prS/Photon_Gallery](https://github.com/Bn5prS/Photon_Gallery)

</div>
