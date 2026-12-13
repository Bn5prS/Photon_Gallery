<div align="center">

<img src="screenshots/logo.png?v=3" width="96" alt="Photon Gallery Logo" />

# Photon Gallery

**An open-source, privacy-first Android gallery designed around performance and stunning visuals.**

<br/>

<p align="center">
  <a href="https://github.com/Bn5prS/Photon_Gallery/stargazers"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-stars.svg"><img src="assets/readme/light/badge-stars.svg" alt="149 Stars" height="32"></picture></a>
  <a href="https://github.com/Bn5prS/Photon_Gallery/releases"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-downloads.svg"><img src="assets/readme/light/badge-downloads.svg" alt="11.8K+ Downloads" height="32"></picture></a>
  <a href="https://github.com/Bn5prS/Photon_Gallery/releases/latest"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-version.svg"><img src="assets/readme/light/badge-version.svg" alt="v4.4.4" height="32"></picture></a>
  <a href="https://developer.android.com/about/versions/12"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-android.svg"><img src="assets/readme/light/badge-android.svg" alt="Android 12+" height="32"></picture></a>
  <a href="https://kotlinlang.org"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-kotlin.svg"><img src="assets/readme/light/badge-kotlin.svg" alt="Kotlin 2.2" height="32"></picture></a>
  <a href="LICENSE"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-license.svg"><img src="assets/readme/light/badge-license.svg" alt="GPL-3.0" height="32"></picture></a>
</p>

<p align="center">
  <picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-m3e.svg"><img src="assets/readme/light/badge-m3e.svg" alt="Material 3 Expressive" height="30"></picture>
  <a href="CONTRIBUTING.md"><picture><source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/badge-prs.svg"><img src="assets/readme/light/badge-prs.svg" alt="PRs Welcome" height="30"></picture></a>
</p>

<br/>

<a href="https://github.com/Bn5prS/Photon_Gallery/releases/latest">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/btn-download.svg">
    <img src="assets/readme/light/btn-download.svg" height="52" alt="Download Latest Release">
  </picture>
</a>

<br/><br/>


</div>

---

<picture id="screenshots">
  <source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/h-screenshots.svg">
  <img src="assets/readme/light/h-screenshots.svg" alt="Screenshots" width="100%">
</picture>

<br/>

| Onboarding | Home | Collections |
|:---:|:---:|:---:|
| <img src="screenshots/00-onboarding.jpg?v=5" width="220" /> | <img src="screenshots/01-home-screen.jpg?v=5" width="220" /> | <img src="screenshots/02-album-screen.jpg?v=5" width="220" /> |

| Viewer | Video | Multi-Select |
|:---:|:---:|:---:|
| <img src="screenshots/03-image-viewer.jpg?v=5" width="220" /> | <img src="screenshots/04-video-player.jpg?v=5" width="220" /> | <img src="screenshots/05-multi-select.jpg?v=4" width="220" /> |

| Photo Editor | Stitch Tool | Settings |
|:---:|:---:|:---:|
| <img src="screenshots/06-photo-editor.jpg?v=4" width="220" /> | <img src="screenshots/07-stitch-tool.jpg?v=4" width="220" /> | <img src="screenshots/08-settings.jpg?v=4" width="220" /> |

---

<picture id="features">
  <source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/h-features.svg">
  <img src="assets/readme/light/h-features.svg" alt="Key Features" width="100%">
</picture>

<br/>

- **Media Timeline**: Configurable grid columns, burst photo stacks, fast scrolling, and pinned albums.
- **Material 3 Expressive**: 16 preset color themes, AMOLED black mode, shape morphing, and variable typography.
- **Viewer & Video Player**: Edge-to-edge zoom, Ultra HDR support, EXIF sheet, capsule scrubber, and mute/speed controls.
- **Smart Search & Text Scan**: Find photos by natural-language description (MobileCLIP2) and copy text directly from images.
- **People & Places**: Automatic face clustering with merge controls plus an interactive OpenStreetMap photo map.
- **Collections & Documents**: Auto-grouped receipts, notes, IDs, favorites, screenshots, videos, and custom folder exclusions.
- **Editor & Stitch Tool**: Filters, color adjustments, markup (pen, highlighter, blur redaction, text), and multi-frame stitching.
- **Cleaner & Trash**: Perceptual duplicate detection and recoverable soft-delete trash.
- **Private Space**: Biometric and PIN-locked vault hidden from Android's media store.

---

<picture id="privacy">
  <source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/h-privacy.svg">
  <img src="assets/readme/light/h-privacy.svg" alt="Network Usage & Privacy" width="100%">
</picture>

<br/>

Photon Gallery includes no ads, analytics, crash telemetry, or cloud sync. Media indexing, search, face clustering, text recognition, editing, and duplicate cleanup run without internet access.

Network requests only occur for these optional features:

| Feature | Destination | Trigger | Purpose |
|---|---|---|---|
| **App Updates** | `api.github.com` | Update check / manual tap | Fetches release notes and APK metadata; downloads only on confirmation. |
| **AI Model Packs** | `github.com` (Releases) | First search or face setup | Downloads MobileCLIP2 / MobileFaceNet weights once, verified by SHA-256. |
| **Photo Map** | `*.tile.openstreetmap.org` | Opening Map view | Loads and caches map tiles for geotagged media. |
| **Place Names** | Android System Geocoder | Background indexing | Resolves GPS coordinates to city and country labels via system service. |
| **Google Lens** | Installed Google Lens app | Tapping Lens in viewer | Hands off the selected photo to Android's Lens intent with no direct network call. |

---

<picture id="security">
  <source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/h-security.svg">
  <img src="assets/readme/light/h-security.svg" alt="Security & Private Space" width="100%">
</picture>

<br/>

- **Signature & Checksum Verification**: APK updates require a matching developer signing key; downloaded model packs are checked against expected SHA-256 hashes before saving.
- **Private Space**: Hidden items move to app-private storage, invisible to Android's MediaStore, locked behind BiometricPrompt or your Master PIN, and auto-lock when backgrounded.
- **Google ML Kit**: Face detection and text recognition execute on device hardware without uploading images or recognized text to Google.

---

<picture id="permissions">
  <source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/h-permissions.svg">
  <img src="assets/readme/light/h-permissions.svg" alt="App Permissions" width="100%">
</picture>

<br/>

| Permission | Category | Purpose |
|---|---|---|
| `READ_MEDIA_IMAGES` | Media | Read and display photos on Android 13+. |
| `READ_MEDIA_VIDEO` | Media | Play videos on Android 13+. |
| `READ_MEDIA_VISUAL_USER_SELECTED` | Media | Supports selected-photos-only access on Android 14+. |
| `READ_EXTERNAL_STORAGE` | Media | Read media on Android 12. |
| `ACCESS_MEDIA_LOCATION` | Media | Read EXIF location metadata for Places and Photo Map. |
| `MANAGE_MEDIA` | Media (Optional) | Optional Android media-management access for promptless trash, delete, rename, and edits via MediaStore. |
| `INTERNET` | Network | Map tiles, one-time model pack downloads, and update checks. |
| `ACCESS_NETWORK_STATE` | Network | Checks connectivity before update or model downloads. |
| `REQUEST_INSTALL_PACKAGES` | Updater | Lets Android install a downloaded APK update after confirmation. |
| `POST_NOTIFICATIONS` | Notifications | Indexing, model download, and update progress notifications on Android 13+. |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_DATA_SYNC` | Background Work | Finishes media indexing smoothly in the background. |
| `VIBRATE` | System | Haptic feedback for gestures, editor tools, and the vault PIN pad. |
| `USE_BIOMETRIC` | Security | Fingerprint or face unlock for Private Space. |

---

<picture id="tech-stack">
  <source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/h-techstack.svg">
  <img src="assets/readme/light/h-techstack.svg" alt="Tech Stack" width="100%">
</picture>

<br/>

| Layer | Technology |
|---|---|
| **UI** | Jetpack Compose, Material 3 Expressive, Material Symbols icons, Google Sans Flex / Outfit & Urbanist |
| **Architecture** | MVVM, ViewModel, Room (SQLite + FTS5) |
| **Image Loading** | Coil 3 (GIF, WebP, HEIF, SVG, Video thumbnails) |
| **AI / ML** | ONNX Runtime (MobileCLIP2, MobileFaceNet), Google ML Kit (Face Detection, Text Recognition OCR) |
| **Navigation** | Compose Navigation with Shared Element Transitions |
| **Maps** | osmdroid (OpenStreetMap with disk caching) |
| **Media** | Media3 / ExoPlayer |
| **Background** | WorkManager |
| **Min / Target SDK** | API 31 (Android 12) / API 37 |

---

<picture id="getting-started">
  <source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/h-getstarted.svg">
  <img src="assets/readme/light/h-getstarted.svg" alt="Getting Started" width="100%">
</picture>

<br/>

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

<picture id="contributing">
  <source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/h-contributing.svg">
  <img src="assets/readme/light/h-contributing.svg" alt="Contributing" width="100%">
</picture>

<br/>

See [CONTRIBUTING.md](CONTRIBUTING.md) for architecture notes, code style, and PR checks:

1. **Fork** the repository
2. **Branch**: `git checkout -b feature/your-feature`
3. **Commit**: `git commit -m "feat: add your feature"`
4. **Verify**: `./gradlew lint testDebugUnitTest`

---

<picture id="license">
  <source media="(prefers-color-scheme: dark)" srcset="assets/readme/dark/h-license.svg">
  <img src="assets/readme/light/h-license.svg" alt="License & Attribution" width="100%">
</picture>

<br/>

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
