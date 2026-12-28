package com.rinox.videoplayer.data

import android.content.Context
import android.content.SharedPreferences

class SettingsManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("rinox_offline_prefs", Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        return AppSettings(
            isDarkTheme = prefs.getBoolean("isDarkTheme", true),
            accentIndex = prefs.getInt("accentIndex", 0),
            showFolderDuration = prefs.getBoolean("showFolderDuration", false),
            showNewBadge = prefs.getBoolean("showNewBadge", true),
            showSubtitleBadge = prefs.getBoolean("showSubtitleBadge", true),
            showVideoSize = prefs.getBoolean("showVideoSize", false),
            showVideoFps = prefs.getBoolean("showVideoFps", false),
            isGridView = prefs.getBoolean("isGridView", false),
            seekStepSeconds = prefs.getInt("seekStepSeconds", 10),
            swipeSeekSensitivity = prefs.getFloat("swipeSeekSensitivity", 1.0f),
            enableEdgeSwipes = prefs.getBoolean("enableEdgeSwipes", true),
            resumePlayback = prefs.getBoolean("resumePlayback", true),
            defaultDecoder = prefs.getString("defaultDecoder", "HW") ?: "HW",
            smoothPerformanceMode = prefs.getBoolean("smoothPerformanceMode", false),
            autoHeadphonePlay = prefs.getBoolean("autoHeadphonePlay", true),
            pauseOnUnplug = prefs.getBoolean("pauseOnUnplug", true),
            defaultAudioLang = prefs.getString("defaultAudioLang", "Auto") ?: "Auto",
            defaultSubLang = prefs.getString("defaultSubLang", "Auto") ?: "Auto",
            subFontSize = prefs.getInt("subFontSize", 18),
            autoLoadSubtitles = prefs.getBoolean("autoLoadSubtitles", true),
            privacyPin = prefs.getString("privacyPin", "") ?: "",
            useBiometric = prefs.getBoolean("useBiometric", false)
        )
    }

    fun saveSettings(s: AppSettings) {
        prefs.edit().apply {
            putBoolean("isDarkTheme", s.isDarkTheme)
            putInt("accentIndex", s.accentIndex)
            putBoolean("showFolderDuration", s.showFolderDuration)
            putBoolean("showNewBadge", s.showNewBadge)
            putBoolean("showSubtitleBadge", s.showSubtitleBadge)
            putBoolean("showVideoSize", s.showVideoSize)
            putBoolean("showVideoFps", s.showVideoFps)
            putBoolean("isGridView", s.isGridView)
            putInt("seekStepSeconds", s.seekStepSeconds)
            putFloat("swipeSeekSensitivity", s.swipeSeekSensitivity)
            putBoolean("enableEdgeSwipes", s.enableEdgeSwipes)
            putBoolean("resumePlayback", s.resumePlayback)
            putString("defaultDecoder", s.defaultDecoder)
            putBoolean("smoothPerformanceMode", s.smoothPerformanceMode)
            putBoolean("autoHeadphonePlay", s.autoHeadphonePlay)
            putBoolean("pauseOnUnplug", s.pauseOnUnplug)
            putString("defaultAudioLang", s.defaultAudioLang)
            putString("defaultSubLang", s.defaultSubLang)
            putInt("subFontSize", s.subFontSize)
            putBoolean("autoLoadSubtitles", s.autoLoadSubtitles)
            putString("privacyPin", s.privacyPin)
            putBoolean("useBiometric", s.useBiometric)
            apply()
        }
    }

    fun isValidPrivacyPin(pin: String): Boolean {
        return pin.length == 4 && pin.all { it.isDigit() }
    }

    fun savePrivacyPin(pin: String): Boolean {
        if (!isValidPrivacyPin(pin)) return false
        prefs.edit().putString("privacyPin", pin).apply()
        return true
    }

    fun getSavedPlayerBrightness(): Float {
        return prefs.getFloat("player_brightness_pct", -1f)
    }

    fun savePlayerBrightness(percent: Float) {
        prefs.edit().putFloat("player_brightness_pct", percent.coerceIn(1f, 100f)).apply()
    }
    fun saveBrowserViewAndSort(viewModeName: String, sortOptionName: String, sortDirName: String) {
        prefs.edit().apply {
            putString("browser_view_mode", viewModeName)
            putString("browser_sort_option", sortOptionName)
            putString("browser_sort_direction", sortDirName)
            apply()
        }
    }

    fun getSavedViewModeName(): String {
        return prefs.getString("browser_view_mode", BrowserViewMode.ALL_FOLDERS.name) ?: BrowserViewMode.ALL_FOLDERS.name
    }

    fun getSavedSortOptionName(): String {
        return prefs.getString("browser_sort_option", SortOption.TITLE.name) ?: SortOption.TITLE.name
    }

    fun getSavedSortDirectionName(): String {
        return prefs.getString("browser_sort_direction", SortDirection.ASCENDING.name) ?: SortDirection.ASCENDING.name
    }

    fun getCachedFps(path: String): Int {
        return prefs.getInt("fps_$path", -1)
    }

    fun cacheFps(path: String, fps: Int) {
        prefs.edit().putInt("fps_$path", fps).apply()
    }

    fun isVideoWatched(path: String): Boolean {
        return prefs.getBoolean("watched_$path", false)
    }

    fun markVideoWatched(path: String) {
        prefs.edit().putBoolean("watched_$path", true).apply()
    }

    fun saveLastPlayedPath(path: String) {
        prefs.edit().putString("last_played_path", path).apply()
    }

    fun getLastPlayedPath(): String? {
        return prefs.getString("last_played_path", null)
    }

    fun getExcludedFolders(): Set<String> {
        return prefs.getStringSet("excluded_folders", emptySet()) ?: emptySet()
    }

    fun toggleExcludedFolder(folderPath: String) {
        val current = getExcludedFolders().toMutableSet()
        if (current.contains(folderPath)) current.remove(folderPath) else current.add(folderPath)
        prefs.edit().putStringSet("excluded_folders", current).apply()
    }

    fun hideFoldersBatch(folderPaths: Collection<String>): Int {
        if (folderPaths.isEmpty()) return 0
        val current = getExcludedFolders().toMutableSet()
        var added = 0
        folderPaths.forEach { path ->
            if (path.isNotBlank() && current.add(path)) {
                added++
            }
        }
        if (added > 0) {
            prefs.edit().putStringSet("excluded_folders", current).apply()
        }
        return added
    }

    fun clearExcludedFolders() {
        prefs.edit().remove("excluded_folders").apply()
    }
}
