package com.hrshd1eux.imava.core.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AppLockManager {

    private const val PREFS_NAME = "imava_app_lock_prefs"
    private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
    private const val KEY_TRASH_LOCK_ENABLED = "trash_lock_enabled"
    private const val KEY_LOCKED_BUCKETS = "locked_bucket_ids"
    private const val KEY_LOCKED_NAMES = "locked_bucket_names"
    private const val KEY_LOCKED_PATHS = "locked_folder_paths"

    private val _lockStateVersion = MutableStateFlow(0)
    val lockStateVersion: StateFlow<Int> = _lockStateVersion.asStateFlow()

    private fun notifyLockStateChanged() {
        _lockStateVersion.value += 1
    }

    // Session cache (resets when app is closed / killed)
    private var isAppUnlockedInSession = false
    private var isTrashUnlockedInSession = false
    private val sessionUnlockedBuckets = mutableSetOf<Long>()
    private var lastBackgroundTimestamp = 0L
    @Volatile private var expectedExternalFlowUntilMs = 0L
    private const val DEFAULT_EXTERNAL_FLOW_GRACE_MS = 180_000L

    private val prefsCacheLock = Any()
    @Volatile private var cachedPrefsRef: SharedPreferences? = null
    @Volatile private var cachedLockedBucketIds: Set<Long>? = null
    @Volatile private var cachedLockedBucketNames: Set<String>? = null
    @Volatile private var cachedLockedFolderPaths: Set<String>? = null

    data class LockedBucketSnapshot(
        val lockedIds: Set<Long>,
        val lockedNames: Set<String>,
        val sessionUnlocked: Set<Long>,
        val lockedPaths: Set<String> = emptySet()
    ) {
        fun isConfiguredLocked(bucketId: Long, bucketName: String? = null, path: String? = null): Boolean {
            if (bucketId in lockedIds) return true
            val normalizedName = bucketName?.trim()?.lowercase(java.util.Locale.ROOT)
            if (!normalizedName.isNullOrEmpty() && normalizedName in lockedNames) return true
            if (!path.isNullOrBlank() && lockedPaths.isNotEmpty()) {
                val normalizedPath = path.trimEnd('/').lowercase(java.util.Locale.ROOT)
                if (lockedPaths.any { locked ->
                        val normLocked = locked.trimEnd('/').lowercase(java.util.Locale.ROOT)
                        normLocked.isNotEmpty() && (normalizedPath == normLocked || normalizedPath.startsWith("$normLocked/"))
                    }
                ) {
                    return true
                }
            }
            return false
        }

        fun isLockedForSession(bucketId: Long, bucketName: String? = null, path: String? = null): Boolean {
            return isConfiguredLocked(bucketId, bucketName, path) && bucketId !in sessionUnlocked
        }
    }

    internal fun clearCacheForTesting() {
        synchronized(prefsCacheLock) {
            cachedPrefsRef = null
            cachedLockedBucketIds = null
            cachedLockedBucketNames = null
            cachedLockedFolderPaths = null
        }
        expectedExternalFlowUntilMs = 0L
        lastBackgroundTimestamp = 0L
    }

    /**
     * Marks an intentional in-app handoff to a system picker or share chooser so transient
     * ON_STOP lifecycle transitions do not immediately lock the vault or discard shared URIs.
     */
    fun beginExpectedExternalFlow(durationMs: Long = DEFAULT_EXTERNAL_FLOW_GRACE_MS) {
        expectedExternalFlowUntilMs = System.currentTimeMillis() + durationMs.coerceAtLeast(0L)
    }

    fun isExpectedExternalFlowActive(nowMs: Long = System.currentTimeMillis()): Boolean {
        val until = expectedExternalFlowUntilMs
        return until > 0L && nowMs <= until
    }

    fun consumeExpectedExternalFlow(nowMs: Long = System.currentTimeMillis()): Boolean {
        val active = isExpectedExternalFlowActive(nowMs)
        expectedExternalFlowUntilMs = 0L
        return active
    }

    private fun ensureCacheMatchesPrefs(prefs: SharedPreferences) {
        if (cachedPrefsRef !== prefs) {
            synchronized(prefsCacheLock) {
                if (cachedPrefsRef !== prefs) {
                    cachedPrefsRef = prefs
                    cachedLockedBucketIds = null
                    cachedLockedBucketNames = null
                    cachedLockedFolderPaths = null
                }
            }
        }
    }

    private fun getPrefs(context: Context): SharedPreferences {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ensureCacheMatchesPrefs(prefs)
        return prefs
    }

    fun isAppLockEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_APP_LOCK_ENABLED, false)
    }

    fun setAppLockEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_APP_LOCK_ENABLED, enabled).apply()
        if (!enabled) {
            isAppUnlockedInSession = true
        }
        notifyLockStateChanged()
    }

    fun isAppUnlockedForSession(): Boolean {
        return isAppUnlockedInSession
    }

    fun markAppUnlocked() {
        isAppUnlockedInSession = true
        notifyLockStateChanged()
    }

    fun isTrashLockEnabled(context: Context): Boolean {
        return try {
            getPrefs(context).getBoolean(KEY_TRASH_LOCK_ENABLED, true)
        } catch (_: Exception) {
            true
        }
    }

    fun isTrashLockActive(context: Context): Boolean {
        return try {
            isTrashLockEnabled(context) && BiometricAuthHelper.canAuthenticate(context)
        } catch (_: Exception) {
            false
        }
    }

    fun isTrashLocked(context: Context): Boolean {
        return try {
            isTrashLockActive(context) && !isTrashUnlockedInSession
        } catch (_: Exception) {
            false
        }
    }

    fun isTrashUnlockedForSession(): Boolean {
        return isTrashUnlockedInSession
    }

    fun markTrashUnlockedForSession() {
        isTrashUnlockedInSession = true
        notifyLockStateChanged()
    }

    fun lockTrashSession() {
        isTrashUnlockedInSession = false
        notifyLockStateChanged()
    }

    fun setTrashLockEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_TRASH_LOCK_ENABLED, enabled).apply()
        if (!enabled) {
            isTrashUnlockedInSession = true
        } else {
            isTrashUnlockedInSession = false
        }
        notifyLockStateChanged()
    }

    fun onAppResume(bypassLock: Boolean = false) {
        if (bypassLock || isExpectedExternalFlowActive()) {
            lastBackgroundTimestamp = 0L
            return
        }
        if (lastBackgroundTimestamp > 0L) {
            val elapsed = System.currentTimeMillis() - lastBackgroundTimestamp
            // Re-lock if backgrounded for more than 30 seconds
            if (elapsed > 30_000L) {
                isAppUnlockedInSession = false
                isTrashUnlockedInSession = false
                synchronized(prefsCacheLock) {
                    sessionUnlockedBuckets.clear()
                }
                notifyLockStateChanged()
            }
        }
    }

    fun onAppPause() {
        lastBackgroundTimestamp = System.currentTimeMillis()
    }

    fun isAlbumLocked(context: Context, bucketId: Long, bucketName: String? = null, folderPath: String? = null): Boolean {
        val snapshot = getLockedSnapshot(context)
        return snapshot.isLockedForSession(bucketId, bucketName, folderPath)
    }

    fun isAlbumConfiguredLocked(context: Context, bucketId: Long, bucketName: String? = null, folderPath: String? = null): Boolean {
        val snapshot = getLockedSnapshot(context)
        return snapshot.isConfiguredLocked(bucketId, bucketName, folderPath)
    }

    fun isMediaItemLocked(context: Context, bucketId: Long, bucketName: String? = null, path: String? = null): Boolean {
        return isAlbumConfiguredLocked(context, bucketId, bucketName, path)
    }

    fun lockAlbum(context: Context, bucketId: Long, bucketName: String? = null, folderPath: String? = null) {
        val currentIds = getLockedBucketIds(context).toMutableSet().apply { add(bucketId) }
        saveLockedBucketIds(context, currentIds)

        if (!bucketName.isNullOrBlank()) {
            val currentNames = getLockedBucketNames(context).toMutableSet().apply { add(bucketName.trim().lowercase()) }
            saveLockedBucketNames(context, currentNames)
        }

        if (!folderPath.isNullOrBlank()) {
            val currentPaths = getLockedFolderPaths(context).toMutableSet().apply { add(folderPath) }
            saveLockedFolderPaths(context, currentPaths)

            // Create .nomedia in folder so Android system and other apps remove it from system media
            try {
                val dir = java.io.File(folderPath)
                if (dir.exists() && dir.isDirectory) {
                    val noMedia = java.io.File(dir, ".nomedia")
                    if (!noMedia.exists()) {
                        noMedia.createNewFile()
                        android.media.MediaScannerConnection.scanFile(
                            context,
                            arrayOf(noMedia.absolutePath, dir.absolutePath),
                            null,
                            null
                        )
                    }
                }
            } catch (_: Exception) {}
        }

        synchronized(prefsCacheLock) {
            sessionUnlockedBuckets.remove(bucketId)
        }
        notifyLockStateChanged()
    }

    fun unlockAlbum(context: Context, bucketId: Long, bucketName: String? = null, folderPath: String? = null) {
        val currentIds = getLockedBucketIds(context).toMutableSet().apply { remove(bucketId) }
        saveLockedBucketIds(context, currentIds)

        val currentPathsSnapshot = getLockedFolderPaths(context)
        val normalizedTargetName = bucketName?.trim()?.lowercase(java.util.Locale.ROOT)
        val resolvedPath = folderPath ?: currentPathsSnapshot.find { path ->
            normalizedTargetName != null && path.trimEnd('/').substringAfterLast('/').equals(normalizedTargetName, ignoreCase = true)
        }
        val remainingPaths = if (!resolvedPath.isNullOrBlank()) {
            val normResolved = resolvedPath.trimEnd('/')
            currentPathsSnapshot.filterNot { it.trimEnd('/').equals(normResolved, ignoreCase = true) }.toSet().also {
                saveLockedFolderPaths(context, it)
            }
        } else {
            currentPathsSnapshot
        }

        if (!normalizedTargetName.isNullOrBlank()) {
            val otherFolderSharesName = remainingPaths.any { path ->
                path.trimEnd('/').substringAfterLast('/').equals(normalizedTargetName, ignoreCase = true)
            }
            if (!otherFolderSharesName) {
                val currentNames = getLockedBucketNames(context).toMutableSet().apply { remove(normalizedTargetName) }
                saveLockedBucketNames(context, currentNames)
            }
        }

        if (!resolvedPath.isNullOrBlank()) {

            // Remove .nomedia so system restores it
            try {
                val dir = java.io.File(resolvedPath)
                if (dir.exists() && dir.isDirectory) {
                    val noMedia = java.io.File(dir, ".nomedia")
                    if (noMedia.exists()) {
                        noMedia.delete()
                        android.media.MediaScannerConnection.scanFile(
                            context,
                            arrayOf(noMedia.absolutePath, dir.absolutePath),
                            null,
                            null
                        )
                    }
                }
            } catch (_: Exception) {}
        }

        synchronized(prefsCacheLock) {
            sessionUnlockedBuckets.remove(bucketId)
        }
        notifyLockStateChanged()
    }

    fun markAlbumUnlockedForSession(bucketId: Long) {
        synchronized(prefsCacheLock) {
            sessionUnlockedBuckets.add(bucketId)
        }
        notifyLockStateChanged()
    }

    fun getLockedSnapshot(context: Context): LockedBucketSnapshot {
        val ids = getLockedBucketIds(context)
        val names = getLockedBucketNames(context)
        val paths = getLockedFolderPaths(context)
        val unlocked = synchronized(prefsCacheLock) { sessionUnlockedBuckets.toSet() }
        return LockedBucketSnapshot(ids, names, unlocked, paths)
    }

    fun getActiveLockedBucketIds(context: Context): Set<Long> {
        val locked = getLockedBucketIds(context)
        val unlocked = synchronized(prefsCacheLock) { sessionUnlockedBuckets.toSet() }
        return locked.filter { it !in unlocked }.toSet()
    }

    fun getLockedBucketIds(context: Context): Set<Long> {
        val prefs = getPrefs(context)
        cachedLockedBucketIds?.let { return it }
        return synchronized(prefsCacheLock) {
            cachedLockedBucketIds?.let { return it }
            val rawSet = prefs.getStringSet(KEY_LOCKED_BUCKETS, emptySet()) ?: emptySet()
            val parsed = rawSet.mapNotNull { it.toLongOrNull() }.toSet()
            cachedLockedBucketIds = parsed
            parsed
        }
    }

    fun getLockedBucketNames(context: Context): Set<String> {
        val prefs = getPrefs(context)
        cachedLockedBucketNames?.let { return it }
        return synchronized(prefsCacheLock) {
            cachedLockedBucketNames?.let { return it }
            val copied = (prefs.getStringSet(KEY_LOCKED_NAMES, emptySet()) ?: emptySet()).toSet()
            cachedLockedBucketNames = copied
            copied
        }
    }

    fun getLockedFolderPaths(context: Context): Set<String> {
        val prefs = getPrefs(context)
        cachedLockedFolderPaths?.let { return it }
        return synchronized(prefsCacheLock) {
            cachedLockedFolderPaths?.let { return it }
            val copied = (prefs.getStringSet(KEY_LOCKED_PATHS, emptySet()) ?: emptySet()).toSet()
            cachedLockedFolderPaths = copied
            copied
        }
    }

    private fun saveLockedBucketIds(context: Context, ids: Set<Long>) {
        val snapshot = ids.toSet()
        synchronized(prefsCacheLock) {
            val prefs = getPrefs(context)
            prefs.edit()
                .putStringSet(KEY_LOCKED_BUCKETS, snapshot.map { it.toString() }.toSet())
                .apply()
            cachedLockedBucketIds = snapshot
        }
    }

    private fun saveLockedBucketNames(context: Context, names: Set<String>) {
        val snapshot = names.toSet()
        synchronized(prefsCacheLock) {
            val prefs = getPrefs(context)
            prefs.edit()
                .putStringSet(KEY_LOCKED_NAMES, snapshot)
                .apply()
            cachedLockedBucketNames = snapshot
        }
    }

    private fun saveLockedFolderPaths(context: Context, paths: Set<String>) {
        val snapshot = paths.toSet()
        synchronized(prefsCacheLock) {
            val prefs = getPrefs(context)
            prefs.edit()
                .putStringSet(KEY_LOCKED_PATHS, snapshot)
                .apply()
            cachedLockedFolderPaths = snapshot
        }
    }
}
