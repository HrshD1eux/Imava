<p align="center">
  <img src="assets/icon.png" width="128" height="128" alt="Imava Gallery Icon" />
</p>

<h1 align="center">Imava Gallery</h1>

<p align="center">
  <b>The private, offline-first, zero-cloud gallery for Android.</b><br>
  Engineered with Jetpack Compose, Material 3, Room, Coil, and hardware-backed cryptography.
</p>

<p align="center">
  <a href="#license"><img src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" alt="License: GPL-3.0" /></a>
  <img src="https://img.shields.io/badge/Platform-Android%2010%2B%20(API%2029%2B)-brightgreen.svg" alt="Platform" />
  <img src="https://img.shields.io/badge/Privacy-100%25%20Offline%20%7C%20Zero%20Tracking-success.svg" alt="Privacy" />
  <img src="https://img.shields.io/badge/FOSS-Audit%20Verified-blue.svg" alt="FOSS" />
</p>

---

<!-- SCREENSHOTS_START -->
## Screenshots

<div align="center">
  <table>
    <tr>
      <td align="center" width="25%">
        <b>Photos Timeline</b><br><br>
        <img src="screenshots/01_photos.png" width="100%" alt="Photos Timeline" />
      </td>
      <td align="center" width="25%">
        <b>Albums & Memories</b><br><br>
        <img src="screenshots/02_albums.png" width="100%" alt="Albums & Memories" />
      </td>
      <td align="center" width="25%">
        <b>Batch Selection & Tools</b><br><br>
        <img src="screenshots/03_selection.png" width="100%" alt="Batch Selection & Tools" />
      </td>
      <td align="center" width="25%">
        <b>Filter & Tag Manager</b><br><br>
        <img src="screenshots/04_tag_manager.png" width="100%" alt="Filter & Tag Manager" />
      </td>
    </tr>
    <tr>
      <td align="center" width="25%">
        <b>Hardware Encrypted Vault</b><br><br>
        <img src="screenshots/05_vault_setup.png" width="100%" alt="Hardware Encrypted Vault" />
      </td>
      <td align="center" width="25%">
        <b>App Switcher Shield</b><br><br>
        <img src="screenshots/06_privacy_shield.png" width="100%" alt="App Switcher Shield" />
      </td>
      <td align="center" width="25%">
        <b>About & FOSS Transparency</b><br><br>
        <img src="screenshots/07_about_legal.png" width="100%" alt="About & FOSS Transparency" />
      </td>
      <td align="center" width="25%">
        <b>Album Privacy & Security</b><br><br>
        <img src="screenshots/08_album_privacy.png" width="100%" alt="Album Privacy & Security" />
      </td>
    </tr>
    <tr>
      <td align="center" width="25%">
        <b>Language Localization</b><br><br>
        <img src="screenshots/09_languages.png" width="100%" alt="Language Localization" />
      </td>
      <td align="center" width="25%">
        <b>Imava Drop (Wi-Fi P2P)</b><br><br>
        <img src="screenshots/10_imava_drop.png" width="100%" alt="Imava Drop (Wi-Fi P2P)" />
      </td>
      <td align="center" width="25%">
        <b>Imava Drop Web Portal</b><br><br>
        <img src="screenshots/11_drop_web.png" width="100%" alt="Imava Drop Web Portal" />
      </td>
      <td align="center" width="25%">
        <b>Tablets & Foldables UI</b><br><br>
        <img src="screenshots/12_tablet_view.png" width="100%" alt="Tablets & Foldables UI" />
      </td>
    </tr>
  </table>
</div>
<!-- SCREENSHOTS_END -->

---

## Killer & Unique Features

Imava is built specifically for users who refuse cloud telemetry, mandatory accounts, and corporate tracking. Below are the advanced features that set Imava apart from standard Android galleries:

### 1. Direct Wi-Fi P2P Drop (Imava Drop - Zero Cloud)
- **Instant 50–100+ MB/s Transfers**: Stream full, lossless original photos and 4K videos directly between your Android phone and any PC, Mac, iPhone, Linux, or secondary Android device over local Wi-Fi.
- **Zero Client Software Needed**: Receivers don't install an app or create an account. They simply scan an on-device QR code or open `http://192.168.x.x:8765` in any standard web browser (Chrome, Safari, Firefox, Edge).
- **On-the-Fly Dynamic ZIP Generator**: Download hundreds of selected photos as a single uncompressed ZIP stream with zero intermediate disk space used on your phone.
- **Bidirectional Drag-and-Drop Web Upload**: Desktop computers can drag-and-drop photos and videos directly onto the browser page to transfer them straight into your phone's gallery (`Pictures/ImavaDrop`).
- **System Share Sheet Integration**: Send photos or videos directly to **Imava Drop** from WhatsApp, Telegram, Chrome, or any Android app's Share menu without unlocking or opening the full gallery.
- **In-Memory LAN Brute-Force Rate Limiting**: Embedded sliding-window firewall locks out unauthorized connection attempts ($\ge 5$ failed PIN tries enforces a 60-second IP quarantine with HTTP 429 and response throttling), hardened alongside DNS-rebinding verification and strict CORS isolation.

### 2. Cryptographic File Shredder, Native MediaStore Trash & Biometric Lock
- **Best-Effort Physical Sector Overwrite (`FileShredderUtil.kt`)**: Standard OS file deletion (`unlink`) only removes catalog pointers, leaving raw JPEG/MP4 blocks readable by recovery tools. On permanently deleting files or emptying Trash, Imava performs a full CSPRNG random-byte overwrite in 64KB buffers (`"rws"` mode), zeroes the initial 8KB header, flushes storage descriptors via `FileDescriptor.sync()`, truncates to 0 bytes, and scrambles the directory filename before unlinking.
- **Native MediaStore Scoped Storage Trash (API 30+)**: Full integration with Android's system-level `IS_TRASHED` lifecycle and `createTrashRequest`. Replaces wasteful internal file copying with in-place OS-level trash recycling that honors scoped storage permissions.
- **Biometric Trash Lock**: Specifically guard your Trash folder behind fingerprint, face unlock, or device PIN. Deleted item counts are completely masked until unlocked, preventing nosy friends or family from snooping through deleted photos. Auto-relocks on backgrounding.

### 3. Hardware-Backed AES-256-GCM Vault & Dynamic Decoy Credentials
- **AndroidKeyStore Hardware Isolation**: Media files inside the Hidden Vault are encrypted using AES-256-GCM with hardware-backed keys and PBKDF2WithHmacSHA256 (100,000 iterations for master credentials, 250,000 iterations for `.imava` encrypted backup archives). Decrypted blocks live strictly in transient memory and are zeroed upon locking.
- **Dynamic Plausible Deniability Decoy (Pattern, PIN, Password)**: Coercion-resistant secondary credential that dynamically mirrors your master lock type. If your master lock is a 3x3 Pattern, your decoy is a Decoy Pattern drawn on the identical pattern view. If locked with a numeric PIN or alphanumeric password, the decoy seamlessly prompts for PIN or password. Entering the decoy credential unlocks an isolated decoy vault with dedicated decoy storage (`decoy_vault/`), allowing plausible dummy media while keeping real vault files completely shielded.
- **Full-Screen Edge-to-Edge Unlock & Decoy Setup**: Native full-screen credential dialogs eliminate cramped alert pop-ups, rendering responsive top and bottom app bars, tactile pattern grids, and single-line auto-fitting controls across all screen form factors.
- **Biometric Vault Isolation**: Vault biometric unlocking enforces strict biometric verification (`allowDeviceCredential = false`), stopping lockscreen device PIN/pattern fallbacks from bypassing the vault's custom security boundaries.
- **Emergency Shake-to-Lock**: Directional peak-reversal accelerometer detector ($\ge 3.2\text{g}$, $\ge 2$ directional reversals within $500\text{ ms}$, $2\text{s}$ debounce) immediately locks the vault upon an intentional physical shake, while completely ignoring everyday pocket motion or walking vibrations.
- **Stealth Mode Access & Neutralized Decoy Presence**: Hide the vault tile entirely from the Albums screen. It can only be opened by typing your case-sensitive secret trigger directly into the search bar, with an inline Save button and unsaved changes confirmation dialog. Empty decoy vaults display identical, neutral empty states ("No items found") across all 13 supported languages to ensure zero forensic trace.
- **Independent Cryptographic Salting & Collision Guard**: Decoy credentials use an isolated, dedicated salt (`vault_decoy_salt`). Master credential changes or re-salting never invalidate your decoy setup. Built-in collision protection prevents setting matching master/decoy combinations and automatically guards against lock-type migration inconsistencies.
- **Direct In-Vault Import (FAB)**: Import photos and videos directly into the encrypted master vault or partitioned decoy vault from internal gallery storage or external file pickers using a dedicated floating `+` button.

### 4. Local EXIF Sanitizer & Automatic Background Scrubbing
- **On-the-Fly Metadata Stripping**: Strip embedded GPS coordinates, camera serial numbers, and device fingerprints before sharing photos to messaging apps or social networks.
- **Album-Wide In-Place Scrubbing**: Sanitize entire albums with a single tap while intelligently preserving `DateTimeOriginal` and orientation tags so gallery chronology and photo rotation remain intact.
- **Background Auto-Scrub Daemon**: Automatically sanitize newly captured photos in designated folders (e.g. Camera, Downloads) with a camera write-lock debounce.

### 5. Private WebDAV / Home NAS Zero-Cloud Auto-Sync (Atomic Staging)
- **100% Self-Hosted & Local**: Automatically back up your library to home NAS appliances (Synology, Nextcloud, TrueNAS, QNAP, ownCloud) or custom WebDAV endpoints over your local network.
- **Hardware Keystore Credential Encryption**: Server passwords and access tokens are encrypted with hardware-backed AES-256-GCM via AndroidKeyStore before being stored on disk, with automatic migration from legacy configurations.
- **Locked Album & Vault Zero-Leak Isolation**: Strict pre-flight privacy checks guarantee that media located in locked albums or private vaults is permanently excluded from cloud sync and background backup workers.
- **Atomic Two-Phase Upload Engine**: Staged upload to `.imava_tmp` followed by atomic RFC 4918 `MOVE` destination rename, reducing the risk of half-written destination files on your NAS if network drops or power is interrupted.
- **Redundant Upload Suppression & Room Ledger**: High-performance Room SQLite synced entity table (`webdav_synced_media`) with indexed lookups skips already backed-up files and saves mobile bandwidth and battery.
- **Zero Third-Party Cloud**: No external servers, no subscriptions, and zero telemetry. Media never touches commercial cloud providers.
- **Automated WorkManager Scheduling**: Incremental paginated background sync worker processes the entire gallery in chunked batches, adhering to strict **Wi-Fi Only** and **Device Charging** constraints.

### 6. Tablet & Foldable Responsive Dual-Pane Architecture
- **Adaptive Layout Engine**: Automatically transforms from single-column phone ergonomics to an edge-to-edge Navigation Rail and dual-pane layout on wide screens (tablets, unfolded foldables, and landscape devices).
- **Master-Detail Album Tree**: Browse the album list and hierarchical directory tree on the left while simultaneously viewing the live media grid on the right—eliminating jarring screen transitions.
- **Smooth State Persistence**: Seamlessly preserves scroll positions, active selections, and grid scaling when unfolding foldables or rotating tablets.

### 7. Zero-ML Blurry Photo Detector (Storage Doctor)
- **Pure Discrete Mathematics**: Analyzes images using a 3x3 discrete Laplacian edge operator ($\sigma^2$ variance) on sub-sampled luminance planes.
- **Zero Neural Network Bloat**: Operates at lightning speed with zero external ML/AI libraries, no 25MB+ weights bloat, and virtually zero battery drain compared to heavy vision models.
- **Actionable Cleanup**: Intelligently groups motion-blurred shots and accidental out-of-focus captures with customizable sensitivity thresholds for 1-tap review and batch deletion.

### 8. Smart Albums 2.0 (Deterministic Rule Engine)
- **Zero-AI High Precision**: Replaces slow, inaccurate AI photo tagging with deterministic, lightning-fast SQLite rule queries.
- **Instant Specialized Collections**: 1-tap access to **Huge Videos (>500MB)**, **Burst Sequences**, **Captured This Year**, **Screenshots**, and **Tagged Media**.
- **Real-Time Dynamic Chips**: Badged chips provide instant feedback on count and storage footprints without background indexing lag.

### 9. On-Device FOSS OCR & Text Search (Tesseract 5 C++)
- **Google-Free OCR Engine**: Powered by open-source Tesseract 5 C++ via Tesseract4Android (Apache 2.0). Zero dependencies on Google Play Services, Firebase, or proprietary ML blobs.
- **On-Demand Engine Loading**: The fast English recognition model (`eng.traineddata`) is loaded on-demand only when used—keeping the base APK ultra-lean.
- **Searchable Gallery Indexing**: Extracted text from receipts, documents, street signs, and serial numbers is indexed into your local SQLite Room database, making physical text searchable directly from the gallery search bar.
- **Actionable Smart Chips**: 1-tap detection and interaction for phone numbers (call/copy), URLs (browser/copy), and email addresses.

### 10. On-Demand Smart Deep Scan & Zero-IO Frame-1 Boot
- **Zero-IO Database Cold Boot**: Cold startup reads exclusively from indexed `MediaStore` and the Room SQLite `discovered_media` table (~1–2ms) with zero startup filesystem crawls, zero boot `File.exists()` loops, and lazy self-healing cleanup if files vanish externally.
- **Smart Directory Timestamp Gating (`dir.lastModified()`)**: Triggering a manual Deep Scan from **Albums** or **Settings** consults Room's `scanned_directories` ledger (schema v12) to skip unchanged folders in 0.01ms while still descending into nested child directories (`WhatsApp Images/Sent`, `Private`, `.Shared`, `.nomedia`, cloned app spaces, and privacy folders like `.hidden`, `.secret`, `.vault`) and strictly excluding system/cache `.thumbnails`.

### 11. Motion Photo Studio, Samsung Galaxy Support & HDR Video
- **Universal Motion Photo Engine**: Decodes both Google Camera `MicroVideo` and Samsung Galaxy `MotionPhoto_Data` embedded video streams with interactive precision frame scrubbers.
- **Hardware HDR Video Playback**: Automatically requests 10-bit wide-color gamut rendering (`ActivityInfo.COLOR_MODE_HDR`) on HDR-capable OLED and mini-LED displays, preventing tone-mapping clipping.
- **Best-Shot Extraction**: Extract full-sensor, uncompressed still images from motion photos at full resolution.
- **Pure-Kotlin GIF89a Export**: Export motion photos to looping GIFs using a built-in, zero-dependency Octree color quantizer.

### 12. Camera RAW Pipeline & High-Performance Preview Decoder
- **Zero-RAM EXIF Thumbnail Extraction**: Instantaneous preview decoding for professional camera RAW containers without loading multi-megabyte uncompressed sensor arrays into RAM.
- **Broad Format Coverage**: Full support for Sony (`.arw`, `.srf`, `.sr2`), Canon (`.cr2`, `.cr3`), Nikon (`.nef`, `.nrw`), Fujifilm (`.raf`), Olympus (`.orf`), Panasonic (`.rw2`), Pentax (`.pef`), Samsung (`.srw`), and Adobe DNG (`.dng`).

### 13. Spatial Descriptions, EXIF GPS Editor & External Maps Hand-Off
- **Offline Location Tagging & Search**: View EXIF GPS metadata, strip or edit coordinates, and assign free-form spatial place tags (e.g., *"delhi rohtak madina village"*) indexed into instant gallery search.
- **Opt-In Geocoding & External Maps**: Resolve addresses on demand using Android `Geocoder` / OpenStreetMap Nominatim (`ExifLocationUtil.kt`) or open geotagged photos in your preferred external maps app via `geo:` intents.

### 14. Multi-Language Engine & Android 13+ Per-App Locale
- **Complete Native Translations**: 100% offline translations across **13 Android resource folders** covering **12 languages** (plus `System Default`): English, Spanish, Portuguese (`pt` & `pt-BR`), German, Russian, French, Hindi, Bengali, Marathi, Telugu, Tamil, and Gujarati.
- **Android 13+ Per-App Locale Architecture**: Fully integrated with Android's system-level `LocaleManager` (`android:localeConfig`) as well as an in-app selector with native script typography.

### 15. Privacy Shield & Biometric App Lock
- **Recent Apps Masking**: Applies `FLAG_SECURE` to prevent Android's recent task switcher from snapshotting personal photos or vault contents.
- **Biometric App Guard**: Secure entire gallery launch behind fingerprint, face unlock, or PIN with rate-limited lockout protection.

### 16. Zero-Flicker Synchronous Auto-Fit Typography Engine
- **Single-Pass Text Measurement**: Powered by Jetpack Compose's native `rememberTextMeasurer`, typography automatically measures layout constraints in memory without multi-frame recomposition loops or UI flicker.
- **Adaptive Font Scaling**: Dynamically scales typography down to defined minimum limits (e.g. 8sp–10sp) before applying ellipsis. This prevents awkward text truncation on compact phone screens (320dp/360dp) and ensures full readability across long German compound words, French phrases, and complex Indic script action labels.
- **System-Wide UI Ergonomics**: Integrated across the selection action bar, vault setup cards, security unlock screens, and modal dialog buttons.

---

## Tech Stack

Imava is crafted with a pure, audited open-source foundation:

| Layer | Technology | License |
|:---|:---|:---:|
| **Language** | Kotlin 1.9.22 | Apache 2.0 |
| **UI Toolkit** | Jetpack Compose (Material 3) + TextMeasurer Auto-Fit | Apache 2.0 |
| **Architecture** | ViewModel + StateFlow + Kotlin Coroutines | Apache 2.0 |
| **Dependency Injection** | Dagger Hilt 2.51.1 | Apache 2.0 |
| **Database** | SQLite via Room 2.6.1 (KSP) | Apache 2.0 |
| **Image Loading** | Coil 2.6.0 (Custom MediaStore Fetcher & Sub-sampling) | Apache 2.0 |
| **Media Player** | AndroidX Media3 ExoPlayer 1.3.1 | Apache 2.0 |
| **Background Work** | AndroidX WorkManager 2.9.0 | Apache 2.0 |
| **Authentication** | AndroidX Biometric 1.1.0 | Apache 2.0 |
| **Cryptography** | AndroidKeyStore AES-256-GCM + PBKDF2 | Hardware-Backed |
| **Networking & NAS** | OkHttp & Okio (via Coil) | Apache 2.0 |
| **On-Device OCR** | Tesseract 5 & Leptonica (Tesseract4Android) | Apache 2.0 |
| **EXIF & Geolocation** | AndroidX ExifInterface + Geocoder / Nominatim | Apache 2.0 |

---

## Audited Permissions & Privacy Transparency

Imava operates on a strict **zero-telemetry, offline-first** security model. Every permission declared in [`AndroidManifest.xml`](file:///h:/Programming/Main%20Projects/Android/Gallery/app/src/main/AndroidManifest.xml) is tracked in the in-app **Permissions Transparency Screen** (`Settings > Permissions Transparency`):

| Permission | Introduced / Scoped | Technical Purpose & Privacy Justification |
| :--- | :---: | :--- |
| `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` | API 33+ (Android 13) | Standard OS media access to display, query, and index photo and video libraries. |
| `READ_MEDIA_VISUAL_USER_SELECTED` | API 34+ (Android 14) | Supports Android 14 granular user selection when full library access is not granted. |
| `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE` | API 1–32 (Legacy) | Scoped to Android 12 and below (`maxSdkVersion=32` / `29`) for legacy storage compatibility. |
| `MANAGE_EXTERNAL_STORAGE` | API 30+ (Android 11) | Direct filesystem traversal for Deep Media Scan (`.nomedia`, dual/cloned spaces, chat media), lossless in-place EXIF rotation, and physical sector file shredding. |
| `ACCESS_MEDIA_LOCATION` | API 29+ (Android 10) | Accesses embedded GPS coordinates in EXIF headers to populate the photo map and detail sheets. |
| `USE_BIOMETRIC` / `USE_FINGERPRINT` | API 23+ (Android 6) | Hardware-backed biometric prompts for Hidden Vault, locked albums, and Trash lock. |
| `INTERNET` / `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE` | API 1+ | Used strictly for user-initiated local Wi-Fi P2P Drop (`http://192.168.x.x`), opt-in WebDAV/NAS backup (with TLS TOFU cert verification and LAN-scoped cleartext guard), optional on-tap OCR model download, tap-only OpenStreetMap fallback, and in-app GitHub updates (`github` flavor only). |
| `REQUEST_INSTALL_PACKAGES` | API 26+ (Android 8) | Enables in-app APK installation for direct GitHub updates (`github` flavor only; omitted from `fdroid` builds). |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` | API 28+ (Android 9) | Maintains active Wi-Fi Drop and WebDAV sync transfers when the screen is locked or app minimized. |
| `POST_NOTIFICATIONS` | API 33+ (Android 13) | Displays progress notifications during background WebDAV backups and active Wi-Fi Drop file transfers. |
| `VIBRATE` | API 1+ | Tactile haptic feedback on grid interactions, fast-scroller jumps, drag selections, and lock errors. |
| `SET_WALLPAPER` / `SET_WALLPAPER_HINTS` | API 1+ | Sets home and lock screen wallpapers directly from the photo viewer. |

> [!NOTE]
> **Zero Invasive Tracking**: Imava contains **no advertising IDs**, **no Google Analytics / Firebase**, **no Crashlytics**, **no contacts or microphone permissions**, and **no third-party cloud SDKs**.

---

## Supported Languages

Imava ships **100% offline UI & notification translations** across **12 languages** (`locales_config.xml` + `System Default`) backed by **13 `strings.xml` locale folders**, all verified for key and format-placeholder parity in unit tests:

| Language | Native Name | Locale Code | Resource Folder(s) |
| :--- | :--- | :--- | :--- |
| **English** *(Default)* | English | `en` | `values` |
| **Spanish** | Español | `es` | `values-es` |
| **Portuguese (Brazil / Fallback)** | Português (Brasil) | `pt-BR` | `values-pt-rBR`, `values-pt` |
| **German** | Deutsch | `de` | `values-de` |
| **Russian** | Русский | `ru` | `values-ru` |
| **French** | Français | `fr` | `values-fr` |
| **Hindi** | हिन्दी | `hi` | `values-hi` |
| **Bengali** | বাংলা | `bn` | `values-bn` |
| **Marathi** | मराठी | `mr` | `values-mr` |
| **Telugu** | తెలుగు | `te` | `values-te` |
| **Tamil** | தமிழ் | `ta` | `values-ta` |
| **Gujarati** | ગુજરાતી | `gu` | `values-gu` |

---

## Contribution Guidelines

Contributions from the open-source community are welcome! To maintain Imava's standards, all contributions must adhere to the following rules:

### Core Principles
1. **100% Offline & Zero Telemetry**: Never introduce analytics SDKs, ads, proprietary tracking blobs, or network calls to commercial servers.
2. **Zero-Bloat Architecture**: Avoid adding heavy libraries. If an algorithm (like GIF encoding, hashing, or math) can be implemented cleanly in Kotlin, do not pull in massive third-party dependencies.
3. **Privacy First**: Sensitive data, vault contents, and deleted trash items must remain strictly protected and encrypted.

### Development Workflow
1. **Fork & Branch**:
   ```bash
   git checkout -b feat/your-feature-name
   ```
2. **Mandatory Updates on Changes**:
   - **New Permissions**: Update `AndroidManifest.xml` comments and the in-app `PermissionsTransparencyScreen.kt`.
   - **New Dependencies**: Document in `AboutLegalScreen.kt`, `OpenSourceLicensesScreen.kt`, and this `README.md`.
   - **New Features**: Add UI exposure with tactile haptic feedback, and ensure all user-facing strings are localized across all 13 `strings.xml` locale folders (`app/src/main/res/values*/strings.xml`).
3. **Verify Tests & Build**:
   ```bash
   ./gradlew compileGithubDebugKotlin compileFdroidDebugKotlin
   ./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest
   ./gradlew assembleGithubDebug assembleFdroidDebug
   ```
   All tests must pass with zero compilation errors and zero broken benchmarks.
4. **Submit a Pull Request**: Provide a clear description of the feature or fix, referencing any relevant issues.

---

## Building from Source

```bash
# Clone the repository
git clone https://github.com/HrshD1eux/Imava.git
cd Imava

# Run debug unit test suite (both distribution flavors)
./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest

# Build debug APKs (github flavor or fdroid flavor)
./gradlew assembleGithubDebug
./gradlew assembleFdroidDebug

# Build optimized release APKs (requires keystore.properties; use assembleFdroidRelease for F-Droid variant)
./gradlew assembleFdroidRelease
```

---

## Disclaimer & Limitation of Liability

> [!IMPORTANT]
> **Always Keep Backups:** Imava Gallery directly manages, moves, encrypts, and deletes files on your device storage. Before bulk moving, editing, encrypting, or shredding irreplaceable photos and videos, maintain independent backups on another device or drive.

Imava Gallery is free, open-source software licensed under the **GNU General Public License v3.0 (GPL-3.0-or-later)** and is provided **"AS IS"** and **"AS AVAILABLE"**, without warranty of any kind, expressed or implied (see [LICENSE](LICENSE) Sections 15–17). To the maximum extent permitted by applicable law, the author and contributors are **not responsible or liable** for any loss, deletion, corruption, or unavailability of images, videos, metadata, vault contents, or other data resulting from software bugs, file moves, Android OS / Scoped Storage behavior, hardware failure, or user actions.

---

## License

Copyright (c) 2026 Harsh Pahal (HrshD1eux).

Licensed under the **GNU General Public License v3.0 (GPL-3.0-or-later)**. See [LICENSE](LICENSE) for the full text.

---

## Author & Community

- **Lead Developer**: Harsh Pahal ([@HrshD1eux](https://github.com/HrshD1eux))
- **Email**: `HrshD1eux@proton.me`
- **Issue Tracker**: [GitHub Issues](https://github.com/HrshD1eux/Imava/issues)
- **Source Code**: [github.com/HrshD1eux/Imava](https://github.com/HrshD1eux/Imava)
