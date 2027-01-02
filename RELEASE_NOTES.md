## 🚀 What's New in Imava v1.1.153

* **Vault Broken Image Fix (`VaultFetcher`, `ImavaApplication`, `PhotoViewerScreen`)**: Fixed the root cause reproduced on Android 15 where Coil 2.6.0's built-in `FileUriMapper` converted `file://` vault URIs into `java.io.File` before fetchers ran—bypassing `VaultFetcher.Factory<Uri>` and feeding raw AES-GCM ciphertext to `BitmapFactory`. Added `VaultFetcher.FileFactory : Fetcher.Factory<File>` (sharing `isInternalVaultFile()` and disabled cache policies), registered it in `ImavaApplication`, and switched `PhotoViewerScreen` frame saving to the shared `Coil.imageLoader(context)` with zero plaintext written to cache.
* **Responsive Floating Delete Progress Bar (`MainActivity`, `MainViewModel`)**: Extended `BatchProgress` with `subtitle` and `fraction`, added 100 ms progress throttling across all Trash delete paths, and redesigned the floating progress card with `widthIn(min = 200.dp, max = 440.dp)`, `weight(1f)` ellipsized title, compact `current / total` badge, and a second-row `LinearProgressIndicator` + `MB / MB` counter.
* **Path-Aware Locked Album Filtering (`AppLockManager`, `MainViewModel`, `AlbumsScreen`)**: Extended `LockedBucketSnapshot` with `lockedPaths` and trailing-slash-bounded prefix matching plus trimmed name matching and exact path cleanup in `unlockAlbum()`. Unlocked custom albums remain visible in both `Photos` and the album, while locked albums stay hidden from `Photos`, `Videos`, `Favorites`, `Search`, `Memories`, `Smart Albums`, and `#tags` even if `.nomedia` re-indexing changes `bucketId` or `bucketName`—with zero files deleted.
* **End-to-End Verification (`VaultCryptoIntegrationTest`, `Post150BugfixesTest`, `AppLockManagerTest`)**: Added real `AndroidKeyStore` → `VaultFetcher.FileFactory` → `Coil.imageLoader()` JPEG/PNG decode verification on `Pixel_6_Pro` plus unit tests for `FileFactory` filtering and locked folder prefix isolation (`724/724` unit tests in `86` suites on both `github` and `fdroid`, `14/14` `Pixel_6_Pro` instrumented tests, `lintGithubDebug` `0` errors / `885` warnings).

---

## 🚀 What's New in Imava v1.1.152

* **Fast Large-Movie Trash Deletion (`FileShredderUtil`)**: Switched files larger than `250 MB` (such as `3–6 GB` movies) from full multi-GB byte-by-byte overwriting to fast edge-region shredding (first `16 MB` + last `16 MB` container headers/`moov` atoms/seek tables, header zeroing, truncate to `0`, sync, filename scramble, and unlink) with live `onProgress` callbacks and upfront `canWrite()` checks.
* **Accurate Scoped Storage Purge & Error Reporting (`MediaFileOperationHelper`)**: Added `deleteFromMediaStoreAndRescanDetailed()` and `purgePhysicalAndStoreDetailed()` so MediaStore deletion runs before deciding pass/fail (fixing false failures when direct `File.delete()` is blocked under FUSE/Scoped Storage), preserves `SecurityException` details, and reports `needsSystemDelete = true` when OS confirmation is required.
* **Visible Delete Progress & Toast Fixes (`MainViewModel`)**: Enabled the progress pill immediately even for single-item permanent deletes (with live `written / total` size text), moved `isItemMissingFromStorage` checks to `Dispatchers.IO`, deduplicated `createDeleteRequest()` URIs, cleared `pendingBatchActionItems` on exceptions, escalated `needsSystemDelete` items to `createDeleteRequest(1001)`, fixed `safeToast()` to dispatch onto `Looper.getMainLooper()`, and surfaced real failure messages in `emptyTrash()`, `deletePermanently()`, and `deleteSelectedMediaPermanently()`.
* **Regression Tests (`Post150BugfixesTest`)**: Added 3 regression tests covering `300 MB` edge-region shredding with progress reporting, MediaStore-backed deletion when direct `File.delete()` is blocked, and `SecurityException` escalation (`84/84` targeted tests passing on both `github` and `fdroid` flavors; `lintGithubDebug` `0` errors, `885` warnings).

---

## 🚀 What's New in Imava v1.1.151

* **Photo Editor Save Confirmation & Panorama Crash Fix (`PhotoEditorScreen`, `PhotoEditorUtils`)**: Added a save confirmation dialog before creating an edited copy, fixed `calculateInSampleSize()` (`&&` → `||`, capped at `64`) to prevent OOM crashes on ultra-wide `15000×4700` images, added post-decode dimension capping and 4× OOM retry, avoided redundant preview copies, and recycled disposed bitmaps.
* **Imava Drop UI, Session Logs, Day Grouping & Retention (`ImavaDropDialog`, `ImavaDropHistoryDialog`, `ImavaDropServer`, `ImavaDropHistoryEntity`, `ImavaDropHistoryDao`)**: Added an **Add media** picker inside the in-app Drop dialog, aligned URL action buttons, redesigned Pairing PIN into 6 individual monospace digit boxes (`3 + 3`) with Copy PIN, made the History button responsive, recorded session start/stop events grouped by day (`Today`, `Yesterday`, date), added an `Activity` filter chip, and added configurable retention (`1 week`, `1 month` default, `3 months`, `6 months`, `1 year`, `Never`).
* **Vault Integrity & Source Removal (`VaultFetcher`, `MediaRepositoryImpl`, `TimelineScreen`, `PhotoViewerScreen`, `MainViewModel`)**: Isolated `VaultFetcher` fallback buffers against partial failed-decrypt contamination, disabled Coil caching and hardware bitmaps for hidden items, verified AES-GCM ciphertext integrity before committing or removing originals, separated `SecurityException` vs. encryption failures, routed `createDeleteRequest(1004)` via `getMediaProviderUri`, and surfaced an honest notice for read-only Android Photo Picker URIs.
* **Trash Sort, Large Video Purge, Album Counts & Date Dialog Polish (`MainActivity`, `FileShredderUtil`, `MediaFileOperationHelper`, `MediaStoreDataSource`, `AlbumsScreen`, `ExifTimeShiftDialog`)**: Added persisted Trash sorting (Date/Size), hid Imava Drop inside Trash, switched `FileShredderUtil` to 1 MB `"rw"` with a single `sync()` and `file.delete()` fallback, fixed album count double-subtraction via live `mediaIds` tracking with 4 fallback cover URIs and responsive `AutoFitText` titles, and kept **Set Exact Date** / **Backward (-)** single-line across compact screens (`719` JVM unit tests in `86` suites, `13/13` Pixel 6 Pro instrumented tests).

---

## 🚀 What's New in Imava v1.1.150

* **Tag-to-All Paging Parity & Duplicate Fix (`MediaRepositoryImpl`, `MainViewModel`)**: Promoted cold `offset == 0` queries to the canonical snapshot when third-party media or custom Room `dateTaken` overrides are present, deduplicated overlapping MediaStore vs. `discovered_media` paths (preferring positive MediaStore IDs), added deterministic `(dateTaken DESC, id DESC)` tiebreakers, extended `FULL_SNAPSHOT_TTL_MS` to 60s, and cleared active `#tag` selection when tapping standard filters like `All`.
* **Global Tag Delete & Rename (`TimelineScreen`, `BulkTagDialog`, `MediaRepositoryImpl`, `MainViewModel`)**: Added a confirmed **Delete Tag** action (alongside Hide) in `Manage Filters` that removes or renames tags case-insensitively across all media metadata (normal, Vault, and Trash) without deleting files, prevents stacked `AlertDialog` windows, and updates chip order/hidden preferences cleanly.
* **Non-Destructive Operation & Leak Hardening (`MainViewModel`, `MediaRepositoryImpl`, `CollageMakerUtil`, `StorageDoctorUtils`, `WebDavConfig`, `SharingUtils`)**: Verified vault restore/move/MediaStore `IS_PENDING = 0` writes, removed blind `dir.deleteRecursively()` calls, added rollback & orphan cleanup across image/video/PDF/drop utilities, switched `CollageMakerUtil` to the singleton Coil `ImageLoader`, clamped negative bytes in `StorageDoctorUtils.formatBytes()`, moved WebDAV synced-ID reads off the main thread, and hardened `sanitizeShareFileName`.
* **Expanded Automated Verification (`test/`, `androidTest/`)**: Expanded JVM unit suites from `79` (`667` tests) to `85` (`706` tests) across both `github` and `fdroid` flavors (137/138 production files referenced, 97.4% button & 96.7% popup audit coverage), adding non-destructive invariant, storage fault injection, malformed-input fuzz, concurrency, WebDAV sync/worker, P2P service/share activity, device utility, and `ScopedStorageInvariantTest` suites.

---

## 🚀 What's New in Imava v1.1.149

* **Viewer & Photo Editor Multi-Device Test Coverage (`MultiDeviceViewerAndEditorUiMatrixTest`, `PhotoViewerScreen`, `PhotoEditorScreen`)**: Wired `ImavaTestTags.OVERLAY_VIEWER` and `ImavaTestTags.OVERLAY_EDITOR` onto the root viewer/editor containers and added 30 multi-device Compose UI tests covering normal, trashed, hidden/vault, favorite, overflow menu, and unmodified Cancel flows across 6 screen profiles.
* **Deterministic UI Test Clock Fix (`RuthlessUiAssertions`)**: Added `pumpUi(...)` with `mainClock.autoAdvance = false` across `MultiDeviceOverlaysUiMatrixTest`, `MultiDeviceMainScreensUiMatrixTest`, `MultiDeviceScreensUiMatrixTest`, and `MultiDeviceDialogsUiMatrixTest`, eliminating the 24 `AppNotIdleException` timeouts seen on 2-vCPU GitHub Actions runners (`90/90` overlay tests now pass in ~7s).
* **Automated UI String & Control Coverage Audit (`UiButtonAndTextCoverageAuditTest`)**: Added a repository-wide auditor that verifies every `R.string.*` key referenced under `ui/` exists in `values/strings.xml` and reports exact button, dialog, bottom sheet, and menu test-mounting coverage.
* **Signed Release Build & Pre-Push Verification**: Verified updated test suites and produced a signed `github` release build (`v1.1.149`, code `149`) with Pixel 6 Pro pre-push enforcement.

---

## 🚀 What's New in Imava v1.1.148

* **Trash, Delete & Data-Loss Audit Fixes (`MediaStoreDataSource`, `MainViewModel`, `MainActivity`)**: Fixed inverted Trash filter, removed the 5,000-item `deleteAlbum` cap, deferred album directory cleanup until system trash approval, checked `contentResolver.update(...) > 0` before destructive fallbacks, prevented double physical deletes after `createTrashRequest`, filtered invalid `file://` URIs out of `createDeleteRequest`, and moved Empty Trash controls into the Trash view.
* **Paging, Room DB & Indexing Stability (`MediaPagingSource`, `GalleryDatabase`, `DiscoveredMediaDao`, `MediaRepositoryImpl`)**: Made `Prepend` ranges strictly non-overlapping, deduplicated page IDs, page-aligned `getRefreshKey`, removed destructive forward migrations, narrowed thumbnail exclusions to dot-prefixed caches only, switched discovered IDs to deterministic negative FNV-1a hashes, restored true 500-ID Room chunking, and fixed exact comma-separated tag search.
* **Vault, Cache, Imava Drop & Lint Hardening (`VaultFetcher`, `ImavaDropServer`, `SharingUtils`, `VaultCrypto`, `VideoFrameExtractor`, `AudioExtractor`, `VideoMuterUtil`, `PhotoViewerScreen`)**: Scoped vault detection strictly to `filesDir/vault` / `decoy_vault` / `vault://`, stopped eager plaintext `vault_cache` writes, fixed `ImavaDropServer` ephemeral port tracking, added missing media header signatures, evicted viewer Coil cache keys after edits, and cleared all 15 pre-existing Android Lint errors (`0` errors).
* **Multi-Layer Automated Test Suite & Pixel 6 Pro CI (`test/`, `androidTest/`, `.github/workflows/`)**: Expanded automated coverage from `222` tests (`45` files) to `588` JVM/Robolectric/E2E/multi-device UI tests (`71` files) across 6 device profiles and 8 languages × Light/Dark themes, added real SQLite DAO & schema `3→12` migration tests, `MockWebServer` WebDAV & loopback P2P tests, `String.format` validation across all 13 locales, Pixel 6 Pro pre-push hooks, and GitHub Actions Pixel 6 Pro API 35 instrumented CI.

---

## 🚀 What's New in Imava v1.1.147

* **Hour-Formatted Video Duration Labels (`FormatUtils`, `MediaItem`, `VideoPlayer`)**: Replaced total-minute formatting (`156:05`) with `H:MM:SS` formatting (`2:36:05`, `3:05:09`) whenever video duration is 1 hour or longer across Timeline grid badges, Search results, Vault picker grids, and player timers.
* **Long-Video Trimmer Timestamps (`VideoTrimDialog`)**: Reused `FormatUtils.formatDuration(..., padMinutes = true, includeTenths = true)` in the video trimmer so multi-hour start, length, and end readouts display `H:MM:SS.d`.
* **Single-Line Grid Badge Protection (`TimelineScreen`, `SearchScreen`, `VaultAddMediaDialog`)**: Enforced `maxLines = 1, softWrap = false` on video duration pills so `H:MM:SS` timestamps stay crisp on compact columns.
* **Duration Formatting Unit Tests (`FormatUtilsTest`)**: Added unit tests verifying sub-minute, sub-hour, and multi-hour formatting, tenth-second precision, negative clamping, and non-video handling (`222` JVM unit tests across `45` files in both `github` and `fdroid` flavors).

---

## 🚀 What's New in Imava v1.1.146

* **Grid vs. Viewer Parity & Canonical Paging Cache (`MediaRepositoryImpl`, `MediaStoreDataSource`, `MainViewModel`)**: Added deterministic `(DATE_TAKEN, DATE_ADDED, _ID)` MediaStore tiebreakers, merged `bucketIds` support in `getMediaFlowForBuckets`, and a shared canonical `fullListSnapshotCache` with single-pass `MediaPagingSource.invalidate()` reconciliation so photos seen while swiping in `PhotoViewerScreen` never disappear, duplicate, or get truncated while scrolling `TimelineScreen`.
* **Reliable Grid Thumbnails & Scroll Cancellation (`MediaStoreThumbnailFetcher`, `TimelineScreen`, `SearchScreen`, `AlbumsScreen`)**: Wired coroutine cancellation directly to `android.os.CancellationSignal` (rethrowing `CancellationException` so scrolled-past Binder work stops immediately without triggering full-resolution fallback decodes), added `surfaceVariant` placeholder backgrounds to eliminate transparent blank tiles, and removed `Bitmap.Config.RGB_565` / `Precision.EXACT` / shared disk-key conflicts.
* **Return-to-Grid Scroll Sync (`TimelineScreen`, `MainViewModel`)**: Added `pendingTimelineScrollMediaId` and `resolveTimelineScrollTarget` so pressing Back after swiping far inside `PhotoViewerScreen` smoothly scrolls `TimelineScreen` (and loads additional cached pages if needed) to keep the viewed image on screen without jumping when it is already visible.
* **Regression Tests & 13-Locale Coverage (`MediaRepositoryImplTest`, `MediaStoreThumbnailFetcherTest`, `TimelineScrubberTest`, `MainViewModelTest`)**: Added 7 JVM unit tests covering multi-page mixed MediaStore + `.nomedia` + hidden/trashed parity, merged bucket filtering, thumbnail signal cancellation, and viewer return scroll resolution (`219` JVM unit tests across `44` files in both `github` and `fdroid` flavors).

---

## 🚀 What's New in Imava v1.1.145

* **Timeline Lag, Recomposition & Memory Optimization (`MainViewModel`, `MainActivity`, `AlbumsScreen`, `MediaStoreDataSource`, `MemoryStoryCalculator`)**: Throttled redundant background `freshCutoffSecs` rescans (`15s` cooldown), moved selection ID checks and viewer filtering off browsing paths, tuned `Pager` (`pageSize = 60`, `initialLoadSize = 90`, `prefetchDistance = 90`), added `HorizontalPager(beyondBoundsPageCount = 1)`, switched album/memory/search cards to sized `RGB_565` hardware thumbnails, hoisted album lock snapshots, and replaced `O(N*M)` story matching with a `HashSet`.
* **Rebuilt Contiguous Drag-to-Select (`TimelineScreen`, `TimelineDragSelectionTest`)**: Moved drag-to-select onto an unconditional `PointerEventPass.Initial` gesture handler so one long-press and slide selects or deselects contiguous ranges across grid gaps, auto-scroll edges, and pinch-to-resize without gesture drops.
* **Temporary 7-Day Move Recovery & Deep `.thumbdata*` Salvage (`MediaRecoveryHelper`, `LostMediaRecoveryDialog`)**: Focused Lost Photo Recovery strictly on last-7-day Imava Move-to-Album image losses with a clear temporary-tool notice, removed the `500`-frame / `512 MB` cutoff in `streamCarveThumbdataJpegs` (`5,000` preview ceiling via `O(1)` streaming disk writes), and validated JPEG `SOF >= 64x64` dimensions.
* **Open-Source Warranty & Data Responsibility Notice (`README.md`, `AboutLegalScreen`, `docs/terms.html`, `full_description.txt`)**: Added plain-language GPL-3.0 `"AS IS"` warranty and data-loss responsibility notices across documentation, store metadata, and a passive About & Legal card localized in all 13 languages (`212` JVM unit tests across `43` files).

---

## 🚀 What's New in Imava v1.1.144

* **Full-Storage & Multi-Volume Unlimited-Depth Recovery (`MediaRecoveryHelper`, `MediaRepositoryImpl`)**: Removed the 4-folder and depth-4 cap for on-demand **Recover Lost Photos**, adding `collectFullRecoveryRoots()` and `scanFullStorageForUnindexed(..., maxDepth = Int.MAX_VALUE)` to scan all of `/storage/emulated/0/`, mounted SD cards/USB OTG volumes, `.nomedia` directories, hidden dot-folders, `Android/media`, and custom paths while still excluding Trash, vault, and cache folders.
* **Streaming `.thumbdata*` JPEG Carving (`MediaRecoveryHelper`, `LostMediaRecoveryDialog`)**: Added an O(1)-memory 64 KB buffered streaming JPEG parser (`streamCarveThumbdataJpegs`) across `.thumbnails/.thumbdata*` and `cacheDir/image_cache`, skipping nested EXIF APP1 thumbnails, handling progressive multi-scan JPEGs, deduplicating by SHA-256 + byte size, and saving carved previews to `Pictures/Recovered_Previews` with explicit low-resolution thumbnail caveats.
* **Image-Focused Recovery UI & All Files Access Prompt (`LostMediaRecoveryDialog`, `MainViewModel`, `SettingsScreen`)**: Removed the Trash restore card from Lost Photo Recovery to focus strictly on surviving media and cached previews, added a direct **All Files Access** warning banner + **Grant Access** action when missing on Android 11+, and surfaced combined standalone + `.thumbdata` preview counts.
* **Streaming Parser Tests & 13-Locale Parity (`MediaRecoveryHelperTest`, `strings.xml`)**: Rewrote `MediaRecoveryHelperTest` to verify unlimited-depth multi-volume walks, chunk-boundary zero padding, nested EXIF thumbnail skipping, progressive JPEG detection, and deduplication (`209` JVM unit tests across `42` files in both `github` and `fdroid` flavors), with full 13-language localization.

---

## 🚀 What's New in Imava v1.1.143

* **Expanded Lost-Media Recovery Engine (`MediaRecoveryHelper`, `MediaRepositoryImpl`, `MediaStoreDataSource`)**: Upgraded startup recovery (`moved_media_recovery_v2`) to walk all `Pictures/`, `DCIM/`, `Movies/`, and `Download/` subfolders (not just `created_albums`), publish stuck `IS_PENDING = 1` MediaStore rows, clear `isHidden = 1` on broken rows whose encrypted vault file is missing while the live original exists, and register `.nomedia` / unindexed files into `discovered_media`.
* **On-Demand Lost Photo Recovery UI (`LostMediaRecoveryDialog`, `SettingsScreen`)**: Added **Recover Lost Photos** under Settings -> Deep Media Scan & Storage to inspect restored flags/pending writes/unindexed files, restore `.trashed-*` or OEM `.Trash` files to `Pictures/Recovered`, and optionally salvage cached thumbnail previews from `.thumbnails` / `cacheDir/image_cache` to `Pictures/Recovered_Previews` with honest OS limitations clearly explained.
* **Direct Move Out of Albums & Quick Destinations (`MoveCopyAlbumDialog`, `MainActivity`, `AlbumsScreen`, `PhotoViewerScreen`)**: Surfaced a direct **Move** button on the multi-selection bottom bar (hiding inactive `Edit` on 2+ selections), excluded the active open album from move targets, added persistent **Quick Destinations** (`Pictures`, `Camera`, `Downloads`) even when empty, and added **Move All Media Out...** to open-album and long-press album menus plus **Move / Copy** in the viewer overflow menu.
* **Unit Tests & 13-Locale Parity (`MediaRecoveryHelperTest`, `MediaRepositoryImplTest`)**: Added unit tests for recovery scanning, preview magic-byte validation, and vault-safe hidden-flag cleanup (`208` JVM unit tests across `42` files in both `github` and `fdroid` flavors), with full 13-language localization.

---

## 🚀 What's New in Imava v1.1.142

* **Scoped-Storage & FUSE-Safe Album Move/Copy (`MediaRepositoryImpl`, `MediaStoreDataSource`)**: Rebuilt `moveOrCopyMedia` to insert targets cleanly through MediaStore (`RELATIVE_PATH` / `IS_PENDING`) under Scoped Storage, prevent Android FUSE `renameTo` from calling `contentResolver.delete(item.uri)` on the moved file (deleting old MediaStore rows only when a strictly distinct stale row remains at `oldPath`), persist `.nomedia` destinations via `upsertDiscoveredItem`, and validate target file size and EXIF tags before deleting sources.
* **Lost Move Recovery & Persistent User Albums (`MetadataDao`, `MainViewModel`, `MoveCopyAlbumDialog`)**: Removed the unsafe `isHidden = true` tombstone during album moves, added automatic `recoverLostMovedMedia()` on startup (`clearVaultlessHiddenFlags()` + background target path scan) to restore any orphaned hidden non-vault photos, persisted `+ Create New Album` and `materialized_albums` across refreshes, and added URI + file rollback if a `1007` delete confirmation is canceled.
* **Instant Favorites & Empty Filter States (`TimelineScreen`, `MainViewModel`, `MediaRepositoryImpl`)**: Propagated explicit terminal `LoadStates` (`NotLoading(endOfPaginationReached = true)`) across in-memory `PagingData.from`/`empty` flows, routed `MediaFilterType.FAVORITES` directly to cached favorites, added per-source readiness flags (`hasMediaLoaded`, `hasFavoritesLoaded`, `hasTrashedLoaded`, `hasHiddenLoaded`), and added `thirdPartyCacheChecked` so empty filters, empty Favorites, and empty albums appear immediately without infinite shimmer skeletons.
* **Expanded Regression Coverage (`MediaRepositoryImplTest`, `MainViewModelTest`, `GitLabFixesIntegrationTest`)**: Added 6 JVM unit tests (`205` total tests) and 2 Android 15 instrumented integration tests covering Scoped Storage moves, FUSE all-files moves, lost-media recovery, and instant empty filter states.

---

## 🚀 What's New in Imava v1.1.141

* **Cross-Device Vault Backups (`IMAVABK2`) & Picker Lock Guard (`VaultBackupManager`, `AppLockManager`)**: Vault export now prompts for the passphrase first, prevents `ON_STOP` from locking/bouncing the Vault out from under SAF `CreateDocument`/`OpenDocument` pickers, cleans failed empty files, and streams 64 KB AES-256-GCM chunks decrypting `AndroidKeyStore`-locked media on export and re-encrypting on import so backups restore cleanly across devices or reinstalls.
* **Reliable Private Sharing & Video Metadata Sanitization (`SharingUtils`, `ExifSanitizerUtil`)**: Isolated `shared_images` from `VaultCacheManager.clearCache()` so Android Sharesheet `ON_STOP` no longer deletes sanitized copies before Messaging/WhatsApp reads them, added lossless `MediaExtractor`/`MediaMuxer` metadata removal & coarse GPS fuzzing for MP4/MOV/3GP videos, and surfaced clear warnings for unsupported video containers.
* **Video Trim & GIF Export Fixes (`VideoTrimmer`, `GifEncoder`)**: Preserved video orientation hints and keyframe-anchored initial frames cleanly when trimming (`trimVideo`), and replaced the broken custom GIF writer with streaming LZW `GifEncoder` encoding.
* **Viewer Swipe/Zoom Overhaul, WebDAV TLS TOFU & Performance (`Zoomable`, `VideoPlayer`, `TimelineScreen`, `WebDavClient`, `PhotoEditorScreen`)**: Unified viewer gesture arbitration with focal-point pinch/fling zoom and 2048px decode upgrade, accumulated `28dp` video volume drag steps with center dismiss, switched timeline selection drag to long-press with always-live right-edge scrubber, cached `AppLockManager` lookups on background threads, moved editor markup rendering to GPU Compose `Canvas`, and added WebDAV SHA-256 certificate verification + scoped `network_security_config.xml`.

---

## 🚀 What's New in Imava v1.1.140

* **Reliable WhatsApp & App Media Sharing (`SharingUtils`, `ExifSanitizerUtil`)**: Normalized image/video MIME types (`image/jpg` -> `image/jpeg`, magic-byte header detection), sanitized `FileProvider` filenames/lowercase extensions (including `#` and spaces), preferred `content://` MediaStore URIs for unmodified zero-copy shares, added `ClipData` and `FLAG_GRANT_READ_URI_PERMISSION` to chooser intents, launched chooser intents on the main thread, and protected EXIF stripping with backup rollback (`isExifWritableMime` + `.imava_bak`).
* **Clear Singular/Plural Delete, Trash & Restore Messages (`MainViewModel`, `SelectionDialogs`)**: Removed misleading `"broken item(s)"` phrasing across all 13 locales, added Scoped Storage `openAssetFileDescriptor` checks in `isItemMissingFromStorage()`, and unified localized `"1 item"` / `"N items"` confirmation and toast feedback across all trash, permanent delete, empty trash, and restore flows.
* **Empty-State Icon Fixes & Rounded Material 3 Overhaul**: Fixed the empty gallery (`"No pictures here"`) padlock fallback in `TimelineScreen` with state-accurate icons (`PhotoLibrary`, `PhotoAlbum`, `FavoriteBorder`, `VideoLibrary`, `FilterListOff`, `DeleteOutline`, uniform `Lock`), upgraded 43 UI screens/dialogs to `Icons.Rounded` / `Icons.AutoMirrored.Rounded` (plus `Icons.Outlined` unselected nav states), and corrected mismatched icons (`PhotoAlbum`, `Diamond`, `CalendarToday`, `Public`, `Terminal`, `CleaningServices`, `ManageSearch`, `Slideshow`, `VerticalSplit`/`HorizontalSplit`, `VisibilityOff`, `PrivacyTip`).
* **Clean Material Typography & Expanded Unit Tests**: Removed redundant trailing emojis across 100 UI strings per locale (replacing `"📌"`/`"🔒"`/`"✓ "`/`"➔ "` with crisp vector icons) and expanded unit test coverage (`166` JVM tests across `36` suites for both `github` and `fdroid` flavors).

---

## 🚀 What's New in Imava v1.1.139

* **Opt-In Address Lookup in Info Sheet**: Removed automatic OpenStreetMap Nominatim reverse-geocoding when opening photo Info on devices without a system `Geocoder`; coordinates stay strictly on-device unless you tap **Look up address (OpenStreetMap)**.
* **Zero First-Launch Notification Prompts**: Removed `POST_NOTIFICATIONS` from startup permissions so the gallery opens directly to your media; notifications are now requested lazily only when starting local Imava Drop sharing (or optional GitHub updates).
* **Same-Album Photo Editor Saving & Confirmation**: Edited photos now save back to the original photo's `DCIM`/`Pictures` album folder (with `"Pictures/Edited"` fallback for non-public folders), refresh the library immediately, and display a confirmation toast naming the saved file and folder.
* **Manifest & Viewer Top-Bar Cleanup**: Removed the unused `CHANGE_WIFI_MULTICAST_STATE` permission from `AndroidManifest.xml` and `PermissionsTransparencyScreen`, and removed the redundant top-right Guest Hand-Off pin button in `PhotoViewerScreen` (accessible via the 3-dot overflow menu).

---

## 🚀 What's New in Imava v1.1.138

* **Reproducible F-Droid Release Builds**: Updated `.github/workflows/android.yml` to build and publish signed `Imava-v1.1.138_fdroid.apk` alongside `Imava-v1.1.138.apk` on GitHub Releases so F-Droid can cryptographically verify upstream-signed reproducible builds (`Binaries` + `AllowedAPKSigningKeys`).
* **Smart GitHub Updater APK Filtering**: Hardened `AppUpdateManager.selectGithubApkAsset()` (with new unit tests in `AppUpdateManagerTest`) to prioritize non-`fdroid` release APKs, ensuring GitHub in-app updater users never accidentally download the `fdroid` variant.
* **F-Droid Recipe Schema Sync**: Updated `fdroid/com.hrshd1eux.imava.yml` with `AutoUpdateMode: Version`, `Binaries`, `AllowedAPKSigningKeys`, and `v1.1.138` release metadata.
* **Unit Tests & 13-Locale Parity**: Added `AppUpdateManagerTest` and synchronized `v1.1.138` changelogs and What's New strings across all 13 supported languages.

---

## 🚀 What's New in Imava v1.1.137

* **Store Branding Alignment (`Imava Gallery`)**: Updated `fastlane/metadata/android/en-US/title.txt` and store description to `Imava Gallery` so the F-Droid listing title matches the Android launcher name identically.
* **F-Droid Recipe & Flavor Readiness**: Prepared clean `v1.1.137` release tag metadata with the `fdroid` product flavor (`BuildConfig.ENABLE_IN_APP_UPDATER = false`, `REQUEST_INSTALL_PACKAGES` omitted, `dependenciesInfo` disabled).
* **Flavor-Explicit CI & Contributor Workflows**: Updated GitHub Actions build/lint workflows and `README.md` commands to run explicit `github` and `fdroid` flavor test/build targets (`testGithubDebugUnitTest`, `testFdroidDebugUnitTest`, `assembleFdroidRelease`).
* **Localized Release Parity**: Added `changelogs/137.txt` and translated `v1.1.137` What's New release notes across all 13 locale resource folders.

---

## 🚀 What's New in Imava v1.1.136

* **F-Droid Compliance Build Flavor (`fdroid`)**: Added dedicated `distribution` product flavors (`github` default + `fdroid`). The `fdroid` variant strips `REQUEST_INSTALL_PACKAGES` and disables background/launch GitHub APK update checks cleanly.
* **Disabled Google Dependency Metadata Blobs**: Configured `dependenciesInfo { includeInApk = false; includeInBundle = false }` in `app/build.gradle.kts` so release APKs contain zero encrypted Play dependency blocks (`0x504B4453`).
* **Official Gradle Wrapper & Repository Hygiene**: Restored `services.gradle.org` (with SHA-256 verification) in `gradle-wrapper.properties`, scoped `jitpack.io` strictly to `cz.adaptech.tesseract4android`, and updated GitHub Actions release packaging & unit tests for explicit `github`/`fdroid` flavors.
* **Fastlane & Documentation Synchronization**: Updated `fastlane/metadata/android/en-US/` descriptions, screenshots, and `136.txt` changelog, updated `fdroid/com.hrshd1eux.imava.yml`, and corrected `README.md` / `FEATURES.md` claims (`minSdk 29`, 1-pass CSPRNG shredder, and geolocation/external maps behavior).

---

## 🚀 What's New in Imava v1.1.135

* **Keep Android Open Web Awareness Banner**: Added a dismissible Keep Android Open awareness banner across the project web documentation pages (`docs/index.html`, `docs/privacy.html`, `docs/terms.html`, `docs/contact.html`, and `docs/deletion.html`).
* **Repository Hygiene & Local Workspace Rules**: Untracked internal developer/agent workspace notes via `.gitignore` while preserving complete Git history and releases.
* **Release Pipeline & Unit Test Synchronization**: Updated `v1.1.135` build version metadata, `WhatsNewRepository` (`patch >= 135`), `RELEASE_NOTES.md`, and all 13 language `strings.xml` files so `WhatsNewRepositoryTest` and CI release checks pass cleanly.
* **Core Engine Continuity**: Carries forward Zero-IO frame-1 Room timeline boot, lazy missing-file eviction, and on-demand timestamp-gated deep media discovery from v1.1.134.

---

## 🚀 What's New in Imava v1.1.134

* **100% On-Demand Deep Media Scan**: Eliminated delayed cold-boot background crawls and the automatic startup scan loop for zero boot battery drain and zero thermal throttling. Trigger hidden & messaging media discovery manually whenever you want from Albums or Settings.
* **Smart Directory Timestamp Gating (`dir.lastModified()`)**: Added Room schema v12 (`scanned_directories`) storing per-directory modification timestamps and known child directories. Manual rescans skip unchanged folders in ~0.01ms while descending into nested subfolders (e.g. WhatsApp Images `Sent/`) to catch new media and preserve existing indexed records.
* **Zero-IO Frame-1 Cold Boot**: App launches trust `MediaStore` and the Room `discovered_media` index directly (~1–2ms SQLite read) with zero startup `File.exists()` loops and zero background MediaStore crawls, paired with lazy self-healing eviction if external file managers delete an image.
* **Albums Quick-Scan Banner & Force Full Rescan**: Added a dedicated quick-discovery card (with All Files Access hint on Android 11+) and header scan shortcut in Albums, plus **Smart Folder Skipping** toggle, scan recency timestamp, and **Force Full Rescan** override in Settings.

---

## 🚀 What's New in Imava v1.1.133

* **Persistent Room Database for Discovered Media**: Discovered hidden and deep-scan media files are now elevated to first-class persistent Room SQLite entities (`discovered_media`), ensuring discovered photos and videos persist permanently across app restarts until physically deleted.
* **Zero-Rescan Cold Boot Architecture**: Eliminated aggressive and redundant filesystem re-crawling on app reopen. Previously discovered media items load directly from indexed SQLite storage in under 2ms on frame 1 without battery drain or storage thrashing.
* **Room Schema Migration v11**: Integrated atomic Room database migration (v10 -> v11) with unique path indexes, bucket sorting, and seamless one-time migration from legacy flat-file JSON caches.
* **Real-Time Deletion & Trash Sync**: Trashed, purged, or shredded hidden files are instantly evicted from both in-memory caches and persistent database storage without rescanning the entire filesystem.

---

## 🚀 What's New in Imava v1.1.132

* **Ghost Thumbnail Auto-Purger & Shredder**: Fixed ghost thumbnail purge pipeline to completely shred disk artifacts, permanently delete corresponding MediaStore records, evict stale cache entries, and trigger an immediate UI refresh.
* **Strict Target-App Media Discovery**: Hardened deep scanning to focus strictly on genuine user social, messaging, and privacy apps (WhatsApp, Telegram, Instagram, Snapchat, Messenger, Discord, Signal, Twitter/X, Reddit, TikTok, and user vaults), permanently excluding OS/system thumbnail caches (`.thumbnails`, `.cache`, `.thumbs`).
* **Elimination of Deleted Item Resurrection**: Resolved the loop where deleted or trashed items reappeared upon refresh by verifying physical file existence before query resolution and ensuring trashed items are never untrashed unless re-downloaded.
* **High-Performance In-Memory Cache Initialization**: Re-ordered data source initialization so in-memory secondary disk caches are immediately ready upon startup, guaranteeing zero null references, instant rendering, and zero UI stalls.

---

## 🚀 What's New in Imava v1.1.131

* **100% Accurate Hidden & .nomedia Discovery**: Completely resolved the MediaStore `media_type = 0` black-hole trap and 22-path hardcoded pattern limits. Secondary filesystem scan and MediaStore queries now operate in total synergy, accurately discovering and indexing all hidden media across user directories.
* **Instant Frame-1 Hidden Media Rendering**: Cached secondary and `.nomedia` media items are now fully preserved in the initial timeline batch rather than truncated by camera photo limits. Discovered hidden files appear on frame 1 without delay or 2.5-second background lags.
* **Expanded Media Format & Dual Profile Support**: Added comprehensive detection and decoding support for SVG, AVIF, RAW formats (CR2, NEF, ARW, etc.), WMV, and secondary user/Dual Messenger profile storage paths (`/storage/emulated/999`).
* **Single-Pass Progressive Flow Architecture**: Replaced the 10-chunk serial while-loop query in progressive library flow with an atomic single-pass unpaged query, eliminating UI pop-in and CPU spikes during cold launch.

---

## 🚀 What's New in Imava v1.1.130

* **Automated Release Notes Hub & Rule Enforcement**: Strictly enforced development policy and pre-commit audit ensuring release notes and What's New dialogs are permanently synchronized with active versions across all 13 supported languages.
* **Pre-Commit Integrity Shield**: Integrated automated git hook blocking any commits if release documentation, version branches, or translations are missing or incomplete.
* **Full 13-Language What's New Parity**: Comprehensive multilingual localization across all release highlights for modern updates (v1.1.124 through v1.1.130).
* **Automated Version Regression Unit Tests**: Hardened unit test suite guaranteeing that active versions have distinct, verified release items with valid Android resource identifiers.

---

## 🚀 What's New in Imava v1.1.129

* **Persistent Deep Media Scan Cache**: Scanned media items are now persisted in local cache and instantly exposed upon cold boot, completely eliminating disappearing items, blank states, and redundant re-scans.
* **Thermal & Battery Protection Shield**: Eliminated continuous 45-second background scan loops and heavy `onResume()` filesystem traversals, safeguarding low-end devices from thermal throttling, battery drain, and UI stutter.
* **B-Tree Single-Column Indexed Queries**: Optimized MediaStore cursor sorting by replacing compound multi-column ordering with single-column B-Tree indexed queries, slashing cursor latency.
* **Zero-Latency Albums Navigation**: Streamlined album grouping directly from cached items without blocking synchronous file stats or recursive directory crawls when switching tabs.

---

## 🚀 What's New in Imava v1.1.128

* **Cold Boot Reload Loop Elimination**: Removed artificial 800ms delays and serial count queries, ensuring the media timeline appears instantly on cold startup.
* **Indexed SQL Query Engine**: Stripped unindexed 30-LIKE wildcard queries that bypassed SQLite B-tree indexes and caused CPU spikes during library scan.
* **In-Memory Tag & Favorite Cache**: In-memory caching for tags and favorites eliminates per-item database lookups during timeline render.
* **Single-Pass Album Grouping**: Optimized album aggregation algorithm from $O(N \times M)$ down to $O(N)$, resolving UI stalls when opening Albums.

---

## 🚀 What's New in Imava v1.1.125

* **Public Storage Auto-Backup**: Silently and securely backs up tags and favorites to public Documents storage (`/sdcard/Documents/Imava/imava_metadata_backup.json`), surviving app uninstalls and reinstalls.
* **Reinstall Metadata Restore**: Automatically detects existing tag and favorite backups on cold reinstall and offers a one-tap restore prompt, with user toggle in Settings.
* **Zero-Copy Video Sharing Pipeline**: Direct streaming content provider eliminates out-of-memory crashes and disk exhaustion when sharing large 4K videos.
* **Sub-40ms Instant Timeline**: Snapshot memory cache brings first-frame photo rendering down from 2,500ms to under 40ms.

---

## 🚀 What's New in Imava v1.1.123

* **Adaptive Single-Line Version Architecture**: Responsive layout ensuring version badges, updater controls, download progress, and dialog buttons stay on a single line across all screen widths and font scales.
* **Dynamic 3-Version In-App Release Notes**: Release showcase in Settings and About & Legal with version history chips scoped to current and recent releases.
* **Zero-Latency App Updater**: Instant UI download transition with direct GitHub package size extraction and browser download fallback.
* **High-Tactile Permission Controls**: Accessible 50dp high segmented toggle with haptic feedback, eliminating missed touches across diverse OEM screens.

---

## 🚀 What's New in Imava v1.1.120

* **Hardware Keystore WebDAV Credential Encryption**: WebDAV server passwords and authentication secrets are now encrypted via hardware-backed AndroidKeyStore AES-256-GCM (`VaultCrypto`) prior to disk persistence, with seamless background migration from legacy configurations.
* **Locked Album Cloud Sync & Backup Isolation**: Enforced strict pre-flight privacy checks across both `WebDavSyncManager` and `WebDavBackupWorker`. Photos and videos located in biometric-locked or PIN-locked albums are permanently excluded from cloud synchronization and auto-backups.
* **Vault Biometric Isolation**: Enforced strict biometric requirements (`allowDeviceCredential = false`) for hidden vault access, preventing device lockscreen PINs or patterns from bypassing vault security.
* **In-Memory LAN Brute-Force Rate Limiting (Imava Drop)**: Protected local Wi-Fi sharing against unauthorized pairing attempts using an in-memory sliding-window firewall. Receiving 5 failed PIN attempts locks the offending client IP for 60 seconds with HTTP 429 and artificial response throttling.
* **Native Scoped Storage MediaStore Trash (API 30+)**: Eliminated redundant disk copies into private app caches on Android 11+. Directly updates `MediaStore.MediaColumns.IS_TRASHED` or requests `MediaStore.createTrashRequest()`, preserving native filesystem recycling and scoped storage compliance.
* **Forensic File Shredder Integrity**: Removed deceptive un-shredded file deletion fallbacks. If DoD 5220.22-M sector zeroing fails, the shredder fails safely and honestly rather than reporting a false-positive secure wipe.
* **Paginated Cloud Backup Engine**: `WebDavBackupWorker` now processes the entire media library using paginated chunked queries (`pageSize = 500`), backing up large libraries without memory pressure or truncated scans.
* **Room-Backed Synced Media Ledger**: Upgraded `GalleryDatabase` to Version 9 with `MIGRATION_8_9`. Synced media records are now maintained in a dedicated, indexed SQLite entity (`webdav_synced_media`), replacing unindexed XML SharedPreferences.
* **Stealth Code Search Verification & Draft Protection**: Fixed case-sensitivity bug in stealth code search activation (`#Harsh` vs `#harsh`). Added an inline "Save Code" button with haptic feedback, plus an "Unsaved Changes" confirmation dialog on back press or dismiss.
* **Neutral Decoy Empty State**: Replaced "No decoy items found" with neutral "No items found" across all 13 supported languages, preventing forensic discovery of decoy vault mode.
* **Directional Peak-Reversal Emergency Shake-to-Lock**: Replaced single-sample accelerometer triggers with a calibrated directional peak-reversal detector ($\ge 3.2\text{g}$, $\ge 2$ reversals within 500ms, 2s debounce) to ensure instant emergency locking without accidental pocket triggers.
* **Multi-Core Coroutine Duplicate Detection**: Parallelized `DuplicateFinder` across available CPU cores on `Dispatchers.Default` using 16-bit hash sub-chunk candidate multi-indexing, pruning comparison time on large libraries.
* **High-Precision Photo Viewer Deep Zoom**: Configured Coil viewer requests with `Precision.EXACT` and hoisted GPU texture dimensions up to 8192px, eliminating downsampling blur when inspecting 20MP+ photos.
* **Reactive Library Search Flow**: Search queries now dynamically combine with the active media list, instantly reflecting changes when photos are deleted, trashed, or added.

---

## 🚀 What's New in Imava v1.1.112

* **Dynamic Decoy Credential Parity (Pattern, PIN, Password)**: Decoy duress authentication now dynamically mirrors your master credential lock type. If your master lock is a 3x3 Pattern, your decoy is a Decoy Pattern drawn on an identical grid. If master is a PIN or Password, decoy setup and verification prompts for matching PIN/Password credentials.
* **Isolated Cryptographic Decoy Salt**: Generated and persisted an independent cryptographic salt (`vault_decoy_salt`). Master password changes, re-salting, or migrations will never inadvertently invalidate or break decoy vault authentication.
* **Master Collision & Type Migration Guards**: Built-in safeguards prevent configuring identical master and decoy credentials, and automatically reset obsolete decoy credentials with user notification if master lock type changes (e.g. PIN to Pattern).
* **Synchronous Auto-Fit Typography Engine (`AutoFitText`)**: High-performance, zero-flicker text scaling engine leveraging Jetpack Compose `rememberTextMeasurer`. Dynamically scales typography down to device-specific minimum limits (8sp–10sp) before truncating, preventing button label ellipses across compact screens (320dp/360dp) and all 13 supported languages (including long German/French words and Indic scripts).
* **Full 13-Language Parity**: All 26 new decoy pattern, collision alert, and reset strings fully localized across English, Spanish, Portuguese, German, Russian, French, Hindi, Bengali, Marathi, Telugu, Tamil, and Gujarati.

---

## 🚀 What's New in Imava v1.1.42

* **Cryptographic File Shredder (Anti-Recovery)**: Permanently deleting photos or emptying trash now physically overwrites storage blocks with multi-pass CSPRNG random bytes and zeroes, forces hardware write cache sync, truncates to 0 bytes, and scrambles directory entry filenames so data recovery software (DiskDigger, Recuva, PhotoRec) cannot recover deleted files.
* **Security & Privacy Update Warning**: Added an informative, one-time update notice explaining the difference between standard label unlinking and physical shredding, with switchable non-technical and technical deep-dive views and a mandatory 6-second reading timer.
* **Advanced Instant Deep Media Scan**: Expanded deep scan with instant multi-pattern SQLite queries (<100ms) and comprehensive directory discovery covering messaging app media, dual app spaces, documents, audio, and hidden dot-vaults (`.hidden`, `.secret`, `.vault`, `.calculator`, `.thumbnails`).
* **Settings Control**: Easily toggle Cryptographic File Shredding on or off under *Settings > Privacy & Folders*.

---

## 🚀 What's New in Imava v1.1.41

* **Album & Folder EXIF Scrubbing**: Added in-place album-level metadata cleaning with dedicated safety guards to preserve photo capture date and orientation while wiping GPS coordinates, device serials, and camera fingerprints.
* **Automatic Background Folder Scrubbing**: Designate specific albums/folders (e.g. Camera, Downloads) to automatically strip sensitive metadata in the background upon app launch and deep scan completion with a 3.5s camera write-lock debounce.
* **Safe vs Nuclear Scrub Modes**: Default safe scrub protects timeline chronology (`DateTimeOriginal`) and keeps photos upright (`Orientation`); optional full wipe removes all timestamps.
* **Album Actions & Settings Management**: Manage auto-scrub albums via album long-press options, within album header menu, or in Settings under *Privacy & Folders*.

---

## 🚀 What's New in Imava v1.1.40

* **Top Bar Selection Header**: Moved the selected count (`"1 selected"`, `"2 selected"`) to the top bar alongside a dedicated Close button to exit selection mode and a Select All / Deselect All action.
* **Fixed 4-Action Bottom Menu**: Replaced the horizontally scrolling bottom menu with a clean, fixed bar featuring **Share**, **Edit**, **Delete**, and **More** (or **Restore** & **Delete Forever** in Trash).
* **Direct Photo Editor Launch**: Tapping **Edit** with a photo selected directly opens Imava's built-in photo editor.
* **Streamlined "More" Options Sheet**: Tapping **More** opens a sleek bottom sheet containing all extended gallery actions (Favorite, Move/Copy, Vault/Unhide, Rename, PDF Export, Clean Copy, Lossless Rotate, Collage, Compare, Slideshow, Print, Shift Time).

---

## 🚀 What's New in Imava v1.1.39

* **Automatic Deep Scan Mode**: Converted Deep Scan into a background auto-scanner that runs on app launch, app resume, and media changes with a dedicated Settings toggle and live discovery badge.
* **Discovered Album Fix**: Resolved an issue where tapping deep-scanned albums (e.g. messaging sent folders) loaded zero photos; album views now reliably display all discovered media.
* **Timeline Deduplication & Filter Support**: Deep-scanned media is now strictly deduplicated by file path and ID, respects Photos/Videos filter chips, and properly excludes Vault/Trash items.
* **Expanded Scan Coverage**: Deep scan now traverses media roots across messaging apps, dual spaces, documents, and sent folders up to 4 directory levels.

---

## 🚀 What's New in Imava v1.1.38

* **Genuine Startup Screen Navigation**: Fixed startup screen initialization so Imava reliably opens to your selected tab (Timeline, Albums, or Last Active Screen) without race-condition resets.
* **Leak-Proof EXIF Metadata Stripping**: Extended the privacy cleaner across all EXIF timestamps, GPS coordinates, camera serial numbers, Adobe/Google XMP blocks, and MakerNotes.
* **Shared Media Privacy**: Private sharing now leverages the unified, exhaustive metadata sanitizer before handing files to third-party apps.

---

## 🚀 What's New in Imava v1.1.35

* **1-Tap Orientation Override**: Toggle viewer between landscape and portrait instantly with auto-reset on exit.
* **Lossless EXIF Rotation**: Rotate JPEGs 90° clockwise or counter-clockwise in ~15ms without recompressing bitmap quality.
* **Video Repeat & Frame Stepper**: Toggle single-video repeat loops and step frame-by-frame (±33ms) when paused.
* **Viewer Brightness Boost**: Optional setting to automatically maximize screen brightness when opening media.
* **Timeline Filter Chips**: Quick-filter timeline by All, Photos, Videos, Screenshots, Favorites, GIFs, or RAW.
* **Recycle Bin Auto-Purge Setting**: Configure automatic trash retention (7, 14, 30, 60 days, or Never).
* **Default Startup Screen**: Choose whether Imava launches to Photos, Albums, or remembers your last active tab.
* **Export Clean Copy**: Strip all GPS coordinates, camera serials, and EXIF metadata to `Pictures/Cleaned`.
* **Dominant Color Palette**: View dominant photo swatches in Info sheet; tap to copy HEX codes with haptics.
* **Emergency Shake-to-Lock**: Instantly lock and close the Hidden Vault if your device is shaken.

---

## 🚀 What's New in Imava v1.1.34

* **Delete Confirmations**: Added explicit confirmation dialogs with item counts before moving selected items to Trash or deleting permanently from Trash.
* **Trash Dated / Flat View Toggle**: Fixed the date grouping toggle in Trash, accurately grouping deleted items by deletion date.
* **Viewer Swipe Glitch Fix**: Fixed photo viewer swiping stutter by guarding page transitions, resetting zoom on page settlement, and trimming memory bounds.
* **Performance Boost & Bloat Removal**: Switched from heavy ImageDecoder to native BitmapFactory, stabilized grid keys to prevent recompositions, and stopped idle tab retention in RAM.

---

## 🚀 What's New in Imava v1.1.32

### 🔍 Messaging Sent, Third-Party & Hidden Media Deep Discovery
* **Generic Files Content URI (`content://media/external/file/{id}`)**: Fixed a critical MediaStore URI mismatch where media in `.nomedia` directories (indexed with `media_type = 0`) was assigned invalid `images/media/` or `videos/media/` URIs that failed to load in Coil. `MediaStore.Files` URI resolves any media type seamlessly.
* **Hybrid Discovery Engine**: Third-party sent folders, private directories, animated GIFs, and `.nomedia` media are now retrieved both via direct MediaStore database path queries (`DATA LIKE`) and direct filesystem scanning fallback with `Uri.fromFile()`.
* **Accurate Media Classification**: Videos indexed with `media_type = 0` are now accurately identified as `MediaItem.Video` using file extension inspection and MIME type resolution instead of erroneously falling back to `image/jpeg`.
* **Automatic Album Grouping**: Folders containing `.nomedia` files (e.g. `Sent`, `Private`, `Telegram Images`) are automatically registered as distinct albums in the Albums tab, dynamically deriving names and bucket IDs from directory structures.
* **All Files Access Setting**: Added a dedicated "Deep Media Scan & Storage" card in Settings with manual "Deep Scan Now" trigger and "Grant Access" shortcut on Android 11+ (`MANAGE_EXTERNAL_STORAGE`).
* **Auto-Refreshed UI**: Deep scan automatically notifies the gallery and refreshes all views upon background completion.

---

## 🚀 What's New in Imava v1.1.30

### 📅 Strictly Monotonic Adaptive Timeline Scrubber
* **Strictly Ordered Dates**: Computed directly from sorted gallery items, eliminating SQLite null-date scrambles. Scrubber labels progress strictly chronologically (Today ➔ Yesterday ➔ Month ➔ Year) without out-of-order date jumps.
* **Auto-Scaling Intervals**:
  * **Year Mode** (`> 2 years`): Renders concise 2-digit years (`'24`, `'23`, `'22`) for expansive libraries.
  * **Month Mode** (`> 60 days`): Displays uppercase month abbreviations (`AUG`, `JUL`, or `AUG '23` across multi-year intervals).
  * **Day Mode** (`<= 60 days`): Shows calendar markers (`Today`, `Yesterday`, `d MMM`) for granular navigation.
* **Refined Aesthetics**: Widened scrubber touch target (44dp) with semi-bold typography for effortless, pinpoint scrubbing across thousands of photos.

---

### ➡️ Smooth Auto-Advance on Confirmed Delete
* **Zero Interruption Pagination**: Deleting or trashing a photo/video in full-screen preview smoothly advances to the next image to the right (or the previous one if deleting the last item).
* **Confirmed-Only Advance**: Preview stays on the current photo while system or confirmation dialogs are open. Auto-advance strictly triggers when the action is confirmed—never prematurely on button tap.
* **Instant Transitions**: Deleted items vanish from the pager immediately without flicker or navigation desync.

---

### 🛡️ Crash Elimination: Trash, Album Deletion & Scrolling
* **Guaranteed Unique Compose Keys**: Resolved fatal `IllegalArgumentException` crashes in `LazyVerticalStaggeredGrid` by generating globally unique composite keys for all headers, items, and placeholders.
* **Trash Key Collision Fix**: Eliminated duplicate capture date headers in Trash (which is sorted by deletion time).
* **MediaStore & DB Trashed Deduplication**: Enforced strict ID deduplication across MediaStore and Room database trashed queries, preventing duplicate item crashes when opening Trash.
* **Safe Scoped Storage Album Deletion**: Deleting an album no longer triggers synchronous recursive file wipes while MediaStore trash requests are pending. Reset active album if deleted.

---

### 🔍 Third-Party Sent & Hidden Media Deep Scan
* **Zero-Type MediaStore Fix**: Added full file extension pattern matching (`DISPLAY_NAME LIKE '%.jpg' ...`) so media in `.nomedia` directories (sent folders, private directories) with `MEDIA_TYPE == 0` is recognized and displayed.
* **Explicit MIME Type Registration**: Media scanning now resolves and registers explicit MIME types (`image/jpeg`, `video/mp4`) during scans, preventing `.nomedia` media from being marked as unreadable binary octet-streams.
* **Deep Directory Paths**: Explicitly scans third-party sent folders, private directories, animated GIFs, and standard media paths up to depth 6.

---

### ✏️ Dedicated Single-Item Rename Dialog
* **Solo vs Batch Distinction**: Selecting exactly 1 media item and tapping "Rename" now opens a clean, focused `SingleRenameDialog` instead of the multi-file batch template dialog.
* **Smart File Protection**: Pre-fills current filename, preserves file extensions (`.jpg`, `.mp4`, `.png`) automatically, filters invalid filesystem characters (`/ \ : * ? " < > |`), and shows live dimensions and file size.

---

### 🗑️ Recency-First Trash Sorting
* **True Deletion Order**: Items in Trash are now sorted strictly by deletion timestamp (`trashTime DESC`). Photos deleted seconds ago appear immediately at the very top of Trash, regardless of when the picture was originally captured.

---

### 🛡️ Android 10 Deletion & Trash Isolation
* **Zero Ghost Files**: Fixed scoped storage deletion glitches on Android 10 (API 29). Trashed media is isolated into internal private app storage while purging MediaStore rows, preventing deleted items from lingering or reappearing in third-party gallery apps.
* **Direct File Erasure**: Permanent deletions execute physical filesystem unlinking and trigger immediate `MediaScannerConnection` broadcasts.

---

### 📁 Delete Album Dual Choice ("Album Only" vs "Album & Media")
* **Granular Folder Management**: Long-pressing or opening options on custom albums now includes "Delete Album 🗑️".
* **Dual Choice Prompt**:
  * **Delete Album Only**: Safely preserves all photos and videos by moving them to the parent directory and removes the empty folder.
  * **Delete Album & Media**: Trashes all media inside the album and cleans up the folder.
* **Root System Folder Guard**: Core system folders (`Camera`, `DCIM`, `Pictures`, `Download`, `Downloads`, `Movies`, `Screenshots`) are strictly protected against accidental deletion.

---

### 🏷️ Album Name & Path in Info Sheet
* **Direct Album Attribution**: The info bottom sheet now features an Album row with a bookmark icon showing the album name (`bucketName`) and full directory path.

---

### 🚚 Lossless Move Destination & Row Deduplication
* **Accurate Target Buckets**: Moving items to another album now targets the exact physical directory of the destination album rather than defaulting to `Pictures/`.
* **Zero Phantom Rows**: Moved source items are hidden in Room metadata immediately, eliminating ghost duplicate rows before MediaStore completes its background rescan.

---

### 🎬 Video Player & ExoPlayer Enhancements
* **Instant Video Replay**: Fixed an ExoPlayer freeze where tapping Play at `Player.STATE_ENDED` failed to seek back to 0. Both the centered 72dp button and transport bar replay immediately.
* **Audio Focus Integration**: Configured `AudioAttributes` with `handleAudioFocus = true` to properly duck or pause background music (Spotify, podcasts) and handle phone calls during playback.
* **Decoupled Tap Gestures**: Tapping the video surface strictly toggles chrome bars; playback is controlled via dedicated buttons and double-tap gestures.
* **Lifecycle Audio Pause**: Automatically pauses video playback on `ON_PAUSE` when switching apps or locking the device.
* **Screen Brightness Restoration**: Restores system default brightness upon exiting the video player instead of keeping the entire gallery at manual brightness.

---

### 📦 Downloads & Verification
* Download the signed APK below.
* Zero cloud dependencies, fully offline, zero analytics.

---

## 🚀 What's New in Imava v1.1.29

### ⚡ Butter-Smooth 120Hz Swiping & Video Player Controls
* **Zero-Stutter Photo Swiping**: Overhauled horizontal gesture physics in the photo viewer. Completely removed conflicting swipe-down gesture interceptors and fling-killing snapping for natural, fluid 120Hz pagination.
* **Instant Transitions**: Eliminated Coil crossfade flicker mid-swipe so adjacent photos render immediately from cache with zero visual stutter.
* **Smooth Double-Tap Zoom**: Replaced 1-frame scale jumps with a smooth 220ms animated zoom transition targeting tap coordinates.
* **No Video Autoplay**: Videos now open paused at frame 0 with clean thumbnails and zero unwanted audio playback.
* **Unimpeded Video Swiping**: Replaced generic drag listeners with vertical-only gesture detection (for brightness and volume). Swiping horizontally over videos now moves seamlessly to adjacent photos or videos.
* **Dedicated Play Controls & Auto-Pause**: Added a prominent 72dp centered play button, transport bar toggle, and automatic playback pause as soon as you swipe away.

---

### 🔒 Absolute Privacy for Biometric-Locked Albums
* **Photos Tab & Feed Isolation**: Media from biometric-locked albums is now completely hidden from the main Photos timeline, Videos tab, and general gallery searches. Even if an album was opened in a session, its contents never leak into general feeds.
* **System-Wide `.nomedia` Protection**: Locking an album automatically creates a `.nomedia` file inside its physical folder and triggers a media rescan. This hides locked photos from the Android system MediaStore and all other apps on your phone. Unlocking safely removes `.nomedia` and restores access.

---

### 📅 Lossless Move & Copy Date Preservation
* **No More "Today" Timestamp Resets**: When moving or copying photos/videos to other albums, their original capture dates are completely preserved.
* **Full EXIF & Filesystem Synchronization**: Original EXIF datetime tags (`TAG_DATETIME_ORIGINAL`, `TAG_DATETIME`, `TAG_DATETIME_DIGITIZED`), physical filesystem last-modified timestamps, and MediaStore database rows are accurately updated.
* **Metadata Migration**: Favorites, custom tags, and custom locations migrate seamlessly to the new album.

---

### 📍 Free-Form Custom Location Descriptions & Geotagging
* **Arbitrary Place Names**: You can now attach any descriptive place name (e.g. *"delhi rohtak madina village raju printing press meham"*) directly to your photos without requiring GPS coordinates.
* **Dual Search (Names & Coordinates)**: The Map Explorer and EXIF Location Editor now support searching both place names and raw coordinates (e.g. `28.6139, 77.2090` or `28.6139° N, 77.2090° E`).
* **Gallery Search Integration**: Search your gallery using words from custom place descriptions.
* **Open in Maps**: Launch Google Maps / default maps app directly by coordinates or custom place name.

---

### 🎞️ Motion Photo Frame Extraction & GIF / MP4 Export
* **Micro-Video Frame Scrubber**: Play and scrub embedded live/motion photos frame-by-frame.
* **Best-Shot Extraction**: Pick any moment from a motion photo and save it as a pristine full-resolution still.
* **Looping GIF & MP4 Export**: Convert 2–3s motion photos into smooth looping GIFs or standalone video clips with 0 KB external bloat.

---

### 🔇 1-Second Lossless Video Muter (Audio Stripper)
* **Instant Background Noise Removal**: Strip audio tracks from videos in under 1 second.
* **Zero Re-Encoding**: Copies video streams losslessly via hardware-accelerated MediaMuxer and MediaExtractor, preserving 4K/60fps quality without battery drain.

---

### 🔍 On-Device OCR with Selective Copying
* **Streamlined Scanner**: Clean single-tap document scanner action in the photo viewer.
* **Selective Highlighting**: Double-tap words or drag selection handles to copy only the exact text snippet you want.
* **Smart Quick-Copy Chips**: Tap detected lines or phrases (phone numbers, addresses, totals) to copy them instantly.
* **Searchable Text**: Search for text visible inside photos directly in the main gallery search bar.

---

### 📸 Automated Documentation & Screenshot Sync
* **Continuous Sync**: Adding or updating pictures in `screenshots/` automatically synchronizes to `docs/screenshots/`, the GitHub Pages website, and `README.md` via pre-commit hooks, Gradle tasks, and CI.

---

### 📦 Downloads & Verification
* Download the signed APK below.
* Zero cloud dependencies, fully offline, zero analytics.
