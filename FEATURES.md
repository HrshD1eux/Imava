# Imava — Complete Feature Inventory & Technical Matrix

> **Status:** Current Production Architecture (`v1.1.77`)  
> **Philosophy:** Offline-First, Zero Telemetry, Zero Proprietary Bloat, Hardware-Accelerated Performance, Forensics-Grade Privacy.

---

## 1. Core Architecture & High-Performance Engine

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **Hardware OS Thumbnail Fetcher** | `MediaStoreThumbnailFetcher.kt` | Hooks directly into Android OS `ContentResolver.loadThumbnail()` (API 29+). Loads pre-rendered hardware thumbnails in **1–2 ms**, completely bypassing software CPU decoding of 50MP original files during grid flings. |
| **Zero-FUSE Ingestion** | `CursorExtensions.kt`, `MediaStoreDataSource.kt` | Ingests media attributes strictly via SQLite cursor columns (`DATE_MODIFIED`, `SIZE`, `DATE_TAKEN`). Completely eliminates blocking POSIX `stat()` calls across the Android user-space FUSE filesystem layer. |
| **Room Single-Source-of-Truth Cache** | `GalleryDatabase.kt`, `MetadataDao.kt` | Local Room database indexes custom user tags, favorite status, trashed timestamps, hidden flags, and OCR index. Synchronized in batched memory operations (`getAllMetadata()`). |
| **Paging 3 Virtualized Stream** | `MediaPagingSource.kt`, `MainViewModel.kt` | Dynamically streams thousands of items with `pageSize = 100` and `prefetchDistance = 120`. Session-caches total counts to prevent redundant `COUNT(*)` SQLite calls during 120Hz flings. |
| **Zero-Telemetry Sandbox** | `AndroidManifest.xml` | Completely stripped of Google Play Services, Firebase, crashlytics, trackers, advertising IDs, and external analytics. 100% network-isolated except for user-initiated WebDAV or P2P Wi-Fi transfers. |

---

## 2. Timeline & Media Grid Experience

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **Dynamic Multi-Span Grid** | `LazyVerticalStaggeredGrid`, `TimelineScreen.kt` | Supports custom column densities from **1 to 6 columns** with smooth pinch-to-resize gesture transitions. |
| **Square vs Natural Aspect Ratio** | `GridStyle.SQUARE` vs `GridStyle.NATURAL` | Toggle between a uniform square grid and dynamic masonry/staggered layout preserving original image proportions. |
| **Sticky Date Headers** | `TimelineItem.Header`, `TimelineScreen.kt` | Groups photos chronologically (`Today`, `Yesterday`, `Mon, 19 Oct`, or full date for prior years) with full-line span separator injection. |
| **Date-Range Multi-Select** | `TimelineHeader.kt` | Tap any date header's "Select" / "Deselect" button to instantaneously toggle all photos captured on that day. |
| **Drag-to-Select Gesture** | `detectDragGestures`, `dragSelectionModifier` | Long-press and drag your finger across the grid to fluidly select dozens of media items in a single uninterrupted swipe. |
| **Tactile Edge FastScroller & Floating Date Badge** | `TimelineFastScroller`, `TimelineFloatingDateBadge` | Draggable edge-anchored FastScroller with a tactile Month-Year pill, haptic feedback across month boundaries, and a top-center floating date capsule during scroll. Features a 3-tier lookup engine with neighbor window search and header-calibrated visibleItems mapping to eliminate date jumping. |
| **Responsive Navigation Rail** | `NavigationRail`, `MainActivity.kt` | Automatically transitions from a bottom NavigationBar to an ergonomic vertical Material 3 NavigationRail on tablets, foldables, and desktop window sizes (>= 600dp), preserving fullscreen immersion for media overlays while retaining bottom action bars during batch selection. |
| **Memories & Stories Carousel** | `MemoryStoryCalculator.kt`, `MemoriesStoriesHeader.kt` | Algorithmic retrospective stories: *"1 Year Ago Today"*, *"X Years Ago"*, and same-month memories. Includes an Instagram-style fullscreen Story Player with auto-advance and tap-to-pause. |
| **Quick Filter Chips** | `TimelineFilterChips.kt` | Instant horizontal chip row to filter timeline view: **All**, **Photos**, **Videos**, **Custom Hashtags (`#tag`)**, with a tag manager sheet. |

---

## 3. Albums & Folder Management

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **Multi-Layout Album Switcher** | `AlbumLayoutMode`, `AlbumsScreen.kt` | View albums in 4 distinct layout modes: **List View**, **Large Grid (2 Cols)**, **Medium Grid (3 Cols)**, and **Small Grid (4 Cols)**. |
| **Multi-Criteria Album Sorting** | `AlbumSortOrder`, `AlbumsScreen.kt` | Sort folders by **Name (A to Z)**, **Item Count (Largest First)**, or **Recently Updated**. |
| **Pinned Albums** | `pinnedBucketIds`, `AlbumsScreen.kt` | Pin frequently accessed folders (e.g. Camera, Favorites, Work) to permanently stay at the top of the albums screen. |
| **Album Creation & File Relocation** | `MoveCopyAlbumDialog.kt` | Create brand new physical albums and move or copy single or batch media items across directories with automatic MediaScanner re-indexing. |
| **Excluded Folders Manager** | `_excludedBucketIds`, `SettingsScreen.kt` | Blacklist specific directories (e.g. cache folders, app assets, sticker packs) from appearing anywhere in the gallery. Restore them at any time. |
| **Album Auto-Scrubbing** | `AutoScrubManager.kt`, `AutoScrubWorker.kt` | Designate specific folders for continuous privacy sanitization. Strips all GPS coordinates, camera serial numbers, and EXIF metadata from incoming photos automatically. |
| **Individual Album Biometric Lock** | `AppLockManager.kt` | Lock sensitive albums behind biometrics or device PIN. Locked albums are completely removed from the timeline and require authentication to inspect. |
| **On-Demand Smart Deep Scan & Zero-IO Boot** | `MediaStoreDataSource.kt`, `ScannedDirectoryEntity.kt` | Strictly user-initiated Deep Scan accessible from **Albums** and **Settings** using `dir.lastModified()` timestamp gating (`scanned_directories`) to skip unchanged folders in ~0.01ms while descending into nested messaging/hidden folders (`.nomedia`, WhatsApp `Sent`/`.Shared`, Telegram, Dual Profiles). Cold boots load persisted items directly from Room SQLite (`discovered_media`) in ~1–2ms with zero startup filesystem traversal and lazy missing-file eviction. |
| **Dual-Pane Tablet & Foldable Album Layout** | `AlbumsScreen.kt`, `isWideScreen` | On tablets, unfolded foldables, and desktop displays (>= 600dp), albums split into a responsive two-pane interface: a 360dp navigation/folder master pane on the left with active album highlight ring, and a full interactive timeline grid pane on the right for instant in-place browsing without screen switching. |
| **Smart Albums 2.0 (Rule-Based)** | `MainViewModel.kt`, `AlbumsScreen.kt` | Deterministic, zero-ML intelligent albums dynamically generated via optimized in-memory & Room queries: **Huge Videos (> 500 MB)**, **Burst Sequences (≥ 3 shots within 2.5s)**, **Captured This Year**, **Screenshots**, and **Tagged Media**. Lightning-fast, zero battery drain, zero APK bloat, with live reactive item counts. |

---

## 4. Fullscreen Photo & Video Viewer

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **120Hz Fullscreen Pager** | `HorizontalPager`, `PhotoViewerScreen.kt` | Hardware-accelerated image viewer with swipe navigation, high-resolution original rendering, and uncompressed zoom inspection. |
| **Sub-Pixel Pinch & Pan Engine** | `Zoomable.kt` | Smooth multi-touch zoom up to 8x magnification, double-tap zoom toggle, and bounded pan constraints. |
| **Guest Hand-Off (Pin Photo)** | `activity.startLockTask()`, `PhotoViewerScreen.kt` | Locks the phone screen to the current active photo. Friends or colleagues cannot swipe left/right, access other photos, exit to the gallery, or view other apps without biometric unlock. |
| **Forensic EXIF Info Sheet** | `InfoBottomSheet.kt` | Comprehensive metadata breakdown: Camera Manufacturer, Model, Aperture ($f$-stop), Exposure Time (shutter speed), ISO, Focal Length, File Path, File Size, Exact Resolution, and clickable GPS Map coordinates. |
| **Dual-Pane Media Inspector (Side Inspector)** | `PhotoViewerScreen.kt`, `MediaInfoContent` | On wide screens (>= 600dp), tapping Info opens a dedicated 360dp side inspector alongside the photo/video, providing real-time EXIF details, GPS location map previews, reverse geocoding, color palettes, and tag editors that update dynamically as you swipe between media. |
| **On-Device Offline OCR** | `TesseractOcrEngine.kt`, `OcrScanBottomSheet.kt` | Extracts printed and handwritten text directly from photos completely offline without sending any data to the cloud. Allows 1-tap text copy and clipboard export. |
| **Lossless EXIF Rotation** | `LosslessRotationUtil.kt` | Updates image orientation tags clockwise or counterclockwise directly in JPEG headers without decompressing or re-encoding pixels (0% quality loss, 0ms latency). |
| **Target File-Size Compressor** | `ImageCompressor.kt`, `PhotoViewerScreen.kt` | Re-compresses photos to exact target sizes (e.g. <200 KB for government portals, or custom percentage) with resolution preview. |
| **Fullscreen Slideshow Player** | `SlideshowPlayerScreen.kt` | Plays hands-free animated slideshow of albums or selected photos with configurable slide durations. |
| **Wallpaper & Lockscreen Setter** | `WallpaperUtil.kt` | Sets photo as Home Screen, Lock Screen, or Both with aspect-ratio crop presets. |
| **Custom Album Covers** | `PhotoViewerScreen.kt` | Assign any photo as the persistent representative thumbnail for its parent album. |
| **Direct Print Service** | `PrintUtil.kt` | Connects directly to local Wi-Fi and Bluetooth printers via Android `PrintHelper` without third-party printer drivers. |
| **ExoPlayer Video Engine** | `VideoPlayer.kt` | Hardware-accelerated video player with audio track switching, loop playback toggle, timeline scrubber, and aspect ratio modes (**Fit**, **Fill**, **Zoom**). |
| **Lossless Video Muter** | `VideoMuterUtil.kt` | Strips audio channels losslessly using `MediaExtractor` + `MediaMuxer` without re-encoding video frames, outputting a silent copy in seconds. |
| **Hardware Audio Extractor** | `AudioExtractor.kt` | Demuxes audio streams from videos and saves them as standalone `.m4a` music files in `Music/Imava_Audio`. |
| **Lossless Video Trimmer & GIF Maker** | `VideoTrimDialog.kt`, `VideoTrimmer.kt`, `GifEncoder.kt` | Keyframe-anchored lossless MP4 trimming (preserving orientation) with start/end slider controls, and 1-tap conversion of video clips into animated GIFs. |
| **In-Place Motion Photo Player** | `PhotoViewerScreen.kt` | Automatically identifies embedded Google/Samsung micro-videos in JPEGs. Renders an interactive floating `[ Motion 🎞️ ]` pill; tapping it instantly transitions the photo into a looping video playback (`Playing ⏸️`) directly inside the viewer. |
| **Motion Photo Toolset (Scrub/MP4/GIF)** | `MotionPhotoUtil.kt`, `MotionPhotoExportDialog.kt` | Frame-by-frame scrub slider over the embedded micro-video, with 1-tap exports as a standalone `.mp4` video or animated `.gif`. |

---

## 5. Selection & Batch Operations

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **Balanced Action Bottom Bar with AutoFit Typography** | `MainActivity.kt`, `AutoFitText.kt` | Balanced 4-pillar selection bar: **Share**, **Edit**, **Delete**, and **More** (with quick Wi-Fi Drop action), backed by single-pass synchronous `AutoFitText` typography that prevents label clipping on compact displays. |
| **Instant Optimistic Deletion** | `MainViewModel.kt` | Removes selected items from UI state in **0 ms** with haptic feedback, while resolving Room metadata and MediaStore file trash/deletion in background coroutines. |
| **Bulk Image Compressor** | `BulkCompressDialog.kt` | Batch compresses dozens of selected photos to target file size thresholds simultaneously. |
| **Bulk Tagging System** | `BulkTagDialog.kt` | Adds or removes custom organizational tags (`#family`, `#receipt`, `#vacation`) across multiple selected items at once. |
| **Batch Move & Copy** | `MoveCopyAlbumDialog.kt` | Batch relocates or duplicates selected items across device directories. |
| **EXIF Timestamp Shifter** | `ExifTimeShiftDialog.kt` | Shifts capture dates forward or backward by custom hours, days, or months across selected items (corrects camera clock misalignments). |
| **Single & Batch Pattern Renamer** | `BatchRenameDialog.kt`, `SingleRenameDialog.kt` | Renames multiple files simultaneously using automated numbering sequences (e.g. `Vacation_01`, `Vacation_02`). |
| **Multi-Image PDF Converter** | `PdfConverter.kt` | Bundles 1 to 50+ selected photos into a single multi-page PDF document using native Android graphics (0 external libraries). |
| **Clean Copy Exporter** | `MainViewModel.exportCleanCopies()` | Generates copies of selected photos with all EXIF markers and GPS metadata stripped clean for safe sharing. |
| **Side-by-Side Photo Comparison** | `PhotoCompareScreen.kt` | Dual-view split comparison slider with synchronized pinch-to-zoom for comparing focus, sharpness, and color grading between two photos. |
| **Native Canvas Collage Maker** | `CollageMakerScreen.kt`, `CollageMakerUtil.kt` | Builds creative collages from 2 to 9 photos with customizable grid layouts, border widths, colors, and shape masks (Rectangle, Rounded, Circle, Heart, Star). |

---

## 6. Privacy, Security & Hidden Vault

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **Hardware AES-256 GCM Vault** | `VaultCrypto.kt`, `VaultSetupScreen.kt` | Private storage backed by Android Keystore. Encrypts files with AES/GCM/NoPadding (256-bit key), PBKDF2WithHmacSHA256 (100,000 iterations for PIN, 250,000 iterations for .imava backup archives) salt hashing. Encrypted files cannot be read by other apps or file managers. |
| **Direct In-Vault Import (FAB) & Decoy Storage Partitioning** | `VaultAddMediaDialog.kt`, `TimelineScreen.kt`, `MediaRepositoryImpl.kt` | Floating '+' action button inside the unlocked Vault view allowing direct multi-item media import from internal gallery storage or external file pickers. Decoy vault media is strictly partitioned into an isolated `decoy_vault/` directory with separate cryptographic sidecar sync, preventing master vault data leaks. |
| **Plausible Deniability Dynamic Decoy (Pattern/PIN/Password)** | `VaultSettingsScreen.kt`, `VaultUnlockDialog.kt`, `VaultSecurityDialog.kt` | Dynamically configures a secondary decoy credential matching the master lock type (Pattern, PIN, or Password). Entering the decoy credential unlocks an isolated decoy vault with dedicated cryptographic salt (`vault_decoy_salt`), collision guards, and lock-type migration resets. |
| **Full-Screen Credential & Decoy Dialogs** | `VaultUnlockDialog.kt`, `VaultSettingsScreen.kt` | Native edge-to-edge Dialogs replacing cramped alert pop-ups with responsive Scaffolds, top app bars, auto-fitting action buttons, and full-size tactile PatternLockViews across all screen densities. |
| **Unified Empty State Experience** | `TimelineScreen.kt`, `AlbumsScreen.kt`, `MoveCopyAlbumDialog.kt` | Consistent and localized "No pictures here" empty state messaging across all folders, albums, and vaults (master & decoy). |
| **Biometric Authentication & Vault Isolation** | `BiometricAuthHelper.kt` | Supports Fingerprint, Face Unlock, and Class 3 Biometrics. Specifically enforces `allowDeviceCredential = false` for vault unlocks to prevent device lockscreen PIN fallbacks from bypassing the vault boundary. |
| **Emergency Shake-to-Lock** | `MainActivity.kt` | Directional peak-reversal accelerometer detector ($\ge 3.2\text{g}$, $\ge 2$ reversals within 500ms, 2s debounce) that instantly re-locks the hidden vault during physical emergencies while filtering out everyday pocket motion. |
| **Stealth Mode & Neutral Decoy State** | `SearchScreen.kt`, `TimelineScreen.kt`, `VaultSettingsScreen.kt` | Case-sensitive secret trigger verification, inline Save button, and unsaved changes confirmation dialog. Empty decoy vaults display identical neutral empty states ("No items found") across 13 locales. |
| **Native MediaStore Scoped Trash (API 30+)** | `MainViewModel.kt` | Native Android scoped storage trash integration leveraging `MediaStore.MediaColumns.IS_TRASHED` and `createTrashRequest()`, eliminating duplicate disk copying into private app caches. |
| **Biometric Trash Protection** | `AppLockManager.isTrashLocked()` | Hides deleted media behind biometric authentication. Deleted photos cannot be previewed or restored without identity verification. |
| **Cryptographic File Shredder** | `FileShredderUtil.kt` | Overwrites writable files with a full CSPRNG pass (`"rws"` mode), zeroes the initial 8KB header, calls `FileDescriptor.sync()`, truncates to 0 bytes, scrambles the filename UUID, and unlinks permanently deleted media (best-effort within flash FTL constraints). |
| **Recents Screenshot Shield** | `FLAG_SECURE`, `MainActivity.kt` | Blurs or blanks the app in the Android Recent Apps switcher and blocks unauthorized OS screenshots while the gallery or vault is open. |
| **Multi-Tier Privacy Sharing** | `SharePrivacyMode`, `MainActivity.kt` | Choose privacy level whenever sharing: **Strip All Metadata** (No GPS/Camera info), **Fuzz Location (~2 km radius)** (keeps city/region, hides street/home address), or **Full Metadata**. |
| **Root & Jailbreak Detection** | `RootDetectionUtil.kt` | Offline heuristic check detecting root binaries (`su`), test-keys, and Magisk paths, warning users of potential OS security compromise. |

---

## 7. P2P Zero-Cloud Sharing ("Imava Drop")

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **Direct Wi-Fi HTTP Server** | `ImavaDropServer.kt` | Embedded lightweight HTTP server. Shares uncompressed photos/videos directly to any PC, Mac, iPhone, or Android device on the local network at 50–100 MB/s without cloud uploads. |
| **Pure Kotlin QR Code Generator** | `PureQrCodeEncoder.kt` | Generates standard QR codes natively using pure Kotlin Reed-Solomon math (zero ZXing or external dependencies). |
| **Glassmorphism Web Client** | `ImavaDropServer.serveHtmlClient()` | Serves a responsive web application to connecting browsers, complete with album thumbnails and live activity logs. |
| **Fullscreen In-Browser Lightbox** | Embedded Web Script | Connecting browsers can preview full-resolution images and videos directly in a modal lightbox before downloading. |
| **Bidirectional File Drag & Drop** | HTTP Multipart Upload Handler | Drag and drop photos or documents in the PC/Mac browser to upload them directly back into the phone's gallery. |
| **Batch ZIP Archive Download** | `serveZipArchive()` | Compresses all shared media on-the-fly into a single `.zip` file for 1-click download on PC. |
| **Pairing PIN Auth, CORS Hardening & Rate Limiting** | `ImavaDropServer.kt`, `isAuthorized()` | Cryptographically secure 6-digit pairing PIN, in-memory sliding-window brute-force rate limiter (5 failed attempts locks IP for 60 seconds with HTTP 429), automatic session cookies, DNS rebinding Host verification, strict CORS isolation, and 15-minute idle shutdown timer. |
| **Background Service & Wi-Fi Lock** | `ImavaDropService.kt`, `WifiManager.WifiLock` | Runs as a foreground service with high-performance Wi-Fi lock. Minimizing the app or turning off the screen does **not** terminate transfers. |
| **Offline Hotspot Fallback Guidance** | `ImavaDropDialog.kt` | Automatically detects when no Wi-Fi router is present and displays a 1-tap responsive guidance banner routing the user to Android Hotspot settings, enabling offline 80–100 MB/s transfers anywhere without internet or permissions. |
| **System Share Sheet Entry ("Imava Drop")** | `ImavaDropShareActivity.kt`, `ImavaDropShareHelper.kt` | Appears directly in Android's System Share Sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE` for `image/*` and `video/*`). Stages external `content://` FileProvider URIs cleanly so you can drop photos or videos straight from WhatsApp, Chrome, or Telegram onto your PC without unlocking the main gallery. |
| **Persistent Transfer History & Audit Trail** | `ImavaDropHistoryDao.kt`, `ImavaDropHistoryDialog.kt` | Room-backed audit log (`imava_drop_history`) recording sent and received files, exact byte sizes, client IP address, timestamps, direction filter chips (All/Sent/Received), and 1-tap direct opening of received media. |

---

## 8. Storage Doctor & Deduplication

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **Storage Health Audit** | `StorageDoctorScreen.kt`, `StorageDoctorUtils.kt` | Analyzes device storage and calculates total potential reclaimable disk space across multiple cleanup categories. |
| **Large Video Hunter** | `StorageReport.largeVideos` | Identifies and sorts videos larger than 50 MB to quickly free up gigabytes of storage. |
| **Stale Screenshot Cleaner** | `StorageReport.staleScreenshots` | Discovers screenshots older than 30 days that are cluttering device memory. |
| **Rapid Burst Take Grouping** | `StorageReport.burstGroups` | Groups photos taken within 2.5 seconds of each other in the same bucket, allowing 1-tap pruning of duplicate takes. |
| **Exact Byte-for-Byte Duplicate Finder** | `DuplicateFinder.kt` | Scans files matching exact size, file length, and content hashes to eliminate identical duplicate files. |
| **Perceptual Image Hash (Visual Duplicates)**| `DuplicateFinder.kt` | True coroutine multi-core parallelism (`coroutineScope` on `Dispatchers.Default`) with 16-bit sub-chunk candidate multi-indexing. Computes 64-bit difference hashes (`dHash`) and average hashes (`aHash`) to catch visually identical photos even if re-compressed, re-saved, or slightly resized (Hamming distance $\le 4$). |
| **Blurry Photo Detector** | `BlurDetector.kt`, `StorageDoctorScreen.kt` | Pure-math discrete Laplacian edge variance analysis on downsampled 160px thumbnails (~2ms per photo). Detects out-of-focus, shaken, or blurred shots without heavy ML Kit/TensorFlow models, zero external dependencies, 100% offline, with live progress and batch move-to-trash. |

---

## 9. Search & Discovery Engine

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **Multi-Index Instant Search** | `SearchScreen.kt` | Search across filenames, album names, custom tags, and OCR-extracted text with instantaneous filtering. |
| **Hardware Attribute Filter Dialog** | `AdvancedFilterDialog.kt` | Filter gallery by hardware parameters: **Media Type** (Photos, Videos, GIFs, RAW, Panoramas, Motion Photos), **File Size** (>100MB, >500MB, >1GB, <1MB), **Resolution** (4K UHD, 1080p FHD, Panorama, Portrait, Landscape, Square), **Date Presets** (Past 7/30 days, year), and **Camera Model** (e.g. Sony, Pixel, Galaxy). |

---

## 10. Built-in Photo Editor

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **Non-Destructive Transform Pipeline** | `PhotoEditorScreen.kt`, `PhotoEditPipeline.kt` | Full editing suite operating on high-resolution sub-sampled memory bitmaps with non-destructive state tracking. |
| **Precision Rotation & Flipping** | `EditorTab.ROTATE`, `EditorTab.FLIP` | 90° clockwise/counterclockwise stepping, arbitrary angle rotation slider, and horizontal/vertical mirroring. |
| **Aspect Ratio & Free Crop** | `EditorTab.CROP`, `CropGridOverlay` | Interactive 8-handle touch crop box with rule-of-thirds grid. Presets: **Freeform**, **Original**, **1:1 Square**, **4:3**, **16:9**, **3:2**. |
| **Color & Light Tuning** | `EditorTab.TUNING` | Real-time adjustment sliders for **Brightness**, **Contrast**, **Saturation**, and **Warmth** (color temperature). |
| **Creative Color Presets** | `PhotoEditPipeline.kt` | Instant tone grading presets: **Vivid**, **Dramatic**, **Warm**, **Cool**, **Vintage**, and **Monochrome (B&W)**. |
| **Privacy Redaction: Pixelate Mosaic** | `PhotoMarkupUtils.MarkupTool.PIXELATE_MOSAIC` | Redaction brush that renders a pixelated mosaic over sensitive regions (credit card numbers, faces, license plates, home addresses). |
| **Solid Redaction Mask** | `PhotoMarkupUtils.MarkupTool.SOLID_MASK` | Blackout marker for completely obscuring confidential text. |
| **Markup & Annotation Tools** | `PhotoMarkupUtils.MarkupTool` | Freehand drawing pen, directional arrow tool, and rectangle bounding-box highlighter with customizable stroke widths and color picker. Includes undo/redo history. |

---

## 11. Sync, Backup & Integrity

| Feature | Technical Implementation | Practical Capability |
| :--- | :--- | :--- |
| **Atomic WebDAV / Local NAS Sync & Hardware Encryption** | `WebDavSyncManager.kt`, `WebDavClient.kt`, `WebDavConfig.kt` | Private synchronization with Synology NAS, TrueNAS, Nextcloud, QNAP, or personal WebDAV instances. Passwords encrypted with hardware-backed Keystore AES-256-GCM. Features atomic `.imava_tmp` staging with RFC 4918 `MOVE` rename, strict pre-flight exclusion of locked albums, indexed Room SQLite synced entity table (`webdav_synced_media`), and paginated background WorkManager auto-backup. |
| **Tablet & Foldable Dual-Pane Engine** | `AlbumsScreen.kt`, `NavigationRail` | Master-detail dual-pane architecture for tablets, foldables, and landscape mode. Keeps hierarchical album directory list on the left and live media grid on the right. |
| **Camera RAW Processing Pipeline** | `RawPreviewDecoder.kt`, `MainViewModel.kt` | Zero-RAM embedded preview decoder for pro RAW files (.arw, .cr2, .cr3, .nef, .nrw, .raf, .orf, .rw2, .pef, .srw, .dng) with full DNG decoding. |
| **Hardware-Accelerated HDR Video** | `VideoPlayer.kt` | Dynamic 10-bit wide-color gamut mode switching (`ActivityInfo.COLOR_MODE_HDR`) for HDR videos on supported displays, avoiding tonemapping clipping. |
| **Direct GitHub Release Updater** | `AppUpdateManager.kt`, `AppUpdateCheckWorker.kt` | Checks the official GitHub repository releases API for version updates and allows direct APK downloads without relying on the Google Play Store. |
| **Permissions Transparency & Licenses** | `PermissionsTransparencyScreen.kt`, `OpenSourceLicensesScreen.kt` | Explicit breakdown of every Android permission requested, why it is needed, and full open-source license attribution. |

---

## 12. Micro-Features with Massive Impact ("The Secret Weapons")

Subtle, high-leverage features built natively into Imava that solve daily mobile headaches:

1. **In-Viewer Motion Photo Live Playback**: Automatically identifies Google & Samsung embedded micro-videos in JPEGs. Tapping the `[ Motion 🎞️ ]` badge transforms the still photo into a live looping video directly inside the viewer.
2. **Guest Hand-Off (Screen Pinning)**: Uses Android's native `startLockTask()` to pin the screen to the currently viewed photo. When handing your phone to a friend or coworker, they cannot swipe left or right to snoop through other photos, nor can they exit to your home screen without biometric unlock.
3. **Lossless Video Muter (Instant Container Remux)**: Strips audio tracks directly at the MP4 container level using `MediaExtractor` + `MediaMuxer` in <1 second with 0% video re-compression loss.
4. **Hardware Audio Extractor**: Extracts audio tracks from video files and saves them as standalone `.m4a` music files in `Music/Imava_Audio`.
5. **Lossless EXIF Rotation**: Rotates photos 90° clockwise in <5 milliseconds by rewriting the 2-byte EXIF orientation flag without decoding or re-compressing pixels (zero quality degradation).
6. **Location Fuzzing (~2 km Radius) on Share**: Don't want to share your exact home coordinates? The sharing privacy dialog can apply a ~2 km Gaussian offset to GPS coordinates so recipients see the general city or district while keeping your exact house address secret.
7. **Perceptual Image Hash Deduplication (`dHash` + `aHash`)**: 64-bit difference hashing with Hamming distance matching catches visually identical photos even if they were re-saved, resized on WhatsApp/Telegram, or re-compressed.
8. **Cryptographic File Shredder**: Overwrites deleted files with a full CSPRNG random pass, zeroes magic headers, syncs descriptors, scrambles filenames, and truncates before unlinking (subject to underlying flash FTL wear-leveling).
9. **Dual Zoom-Synced Photo Compare Slider**: Split-screen comparison slider where zooming and panning one photo synchronously moves the other photo for pixel-peeping sharpness comparison.
10. **Native Multi-Image PDF Converter**: Converts 1 to 50+ photos into a single PDF document in seconds with zero third-party PDF SDKs.
11. **Recents Screenshot Shield (`FLAG_SECURE`)**: Blurs app previews in the Android app switcher and blocks unauthorized screenshots while viewing private media.
12. **Dynamic Decoy Credential (Pattern, PIN, Password)**: Plausible deniability credential dynamically matching your master lock type with independent cryptographic salt (`vault_decoy_salt`) and master collision guards.
13. **Pure Kotlin QR Code Generator**: Reed-Solomon QR encoder running in pure Kotlin without ZXing or external dependencies.
14. **Auto-Purge Expired Trash Worker**: Background WorkManager cleans up trashed files older than 30 days automatically.
15. **Database Integrity & Orphan Cleaner Worker**: Cleans up Room database records for files deleted externally by third-party file managers.
16. **Discrete Laplacian Blurry Photo Detector**: Pure-math edge variance analysis on downscaled thumbnails to flag out-of-focus or motion-blurred shots in milliseconds with zero ML bloat.
17. **Deterministic Smart Albums**: Instant rule-based classification for giant videos (>500MB), burst sequences, screenshots, current-year captures, and user-tagged media without heavy AI models.
18. **Zero-Flicker Synchronous Auto-Fit Typography Engine**: Single-pass `rememberTextMeasurer` layout engine that dynamically scales action button typography down to fit compact viewports (320dp/360dp) across all 13 supported languages.
19. **In-App What's New Interactive Hub**: In-app categorized release highlights with version history chips (`v1.1.120`, `v1.1.112`, `v1.1.42`) directly reachable from Settings and About & Legal.
20. **Responsive Zero-Latency App Updater**: Instantaneous download transition with direct GitHub asset byte sizing and automated fallback to browser downloads when standalone APK assets are absent.
21. **Automatic Silent Metadata Backup & Cold-Boot Restore**: Silently writes custom tags and favorites to `imava_metadata_backup.json` in public storage (`Documents/Imava/`) using a resilient zero-dependency JSON serialization engine. Because public Documents survive app uninstallation, Imava detects existing backups upon reinstall and prompts the user with a 1-tap confirmation dialog to restore all tags and favorites deterministically without altering physical media files.
22. **Sub-40ms Instant Startup & SQLite B-Tree Index Optimization**: Stripped unindexed wildcard `NOT LIKE` clauses and deferred deep background scans to eliminate SQLite thread lock contention, dropping cold boot timeline delivery down to ~30-40ms.

---

## Disclaimer & Warranty Notice

Imava Gallery is free, open-source software distributed under **GPL-3.0** (`"AS IS"`, without warranty). The author and contributors assume no responsibility or liability for any lost, deleted, or corrupted photos, videos, or metadata due to software bugs, OS storage behavior, or user actions. Always maintain independent backups of important media.
