# Release Notes — v4.4.0

### What's New
* **Replaced Google ML Kit with PaddleOCR v5 (#55)**: Select and copy text directly inside the full-screen photo viewer without depending on Google Play Services.
* **Search Match Spotlight**: Opening a photo from text search briefly dims the rest of the image so the highlighted words stand out immediately.
* **New Face & Video Scanning**: Upgraded face detection to YuNet for better small-face detection in group shots and sparse video frame scanning.
* **One-Tap Empty Trash (#70)**: Added an Empty Trash button with confirmation right inside the Trash view.
* **Redesigned People & Places**: Updated People and Places from carousels to cleaner cards to reduce visual fatigue.
* **Simplified & Traditional Chinese + Italian**: Added full Simplified Chinese and Traditional Chinese translations, completed Italian strings (#67), and clarified how excluded folders behave in search (#68).

---

### Bug Fixes
* **Video Playback & Long Screenshot Zoom Crashes (#58, #72, #73)**: Fixed ONNX session concurrency crashes while playing videos and crash bugs when zooming into long screenshots.
* **Vault & Excluded Folder Privacy (#74)**: Kept hidden and locked items out of Places, Documents, People, Picker, Collage, Stitch, and Cleanup stats.
* **Trash Auto-Cleanup Timing (#74)**: Fixed Trash retention so items expire based on when you trashed them rather than when the photo was originally taken.
* **Navigation, EXIF Stripping & Stability (#71, #75)**: Fixed special-character album route crashes, large-gallery query limits, EXIF strip fallbacks when sharing, Collections Cleanup text clipping, zero-photo ghost person clusters, and background indexing stalls.

---

### Downloads & Assets
* **PhotonGallery-arm64-v8a.apk** — Recommended for 64-bit ARM devices (Android 12+)
* **PhotonGallery-universal.apk** — Compatible across all supported architectures
* **PhotonGallery-armeabi-v7a.apk** — 32-bit ARM devices
* **PhotonGallery-x86_64.apk** — 64-bit x86 emulators and devices
