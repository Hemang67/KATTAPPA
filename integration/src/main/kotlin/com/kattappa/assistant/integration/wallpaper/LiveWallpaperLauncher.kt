package com.kattappa.assistant.integration.wallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** KATTAPPA's live wallpaper lives in :app, which this module cannot see, so it is addressed by name. */
const val LIVE_WALLPAPER_CLASS = "com.kattappa.assistant.wallpaper.KattappaLiveWallpaper"

/**
 * Opens Android's own preview of KATTAPPA's animated wallpaper. The owner confirms there, and chooses lock screen,
 * home screen or both; KATTAPPA cannot set a live wallpaper silently, and nothing changes until they confirm.
 */
fun liveWallpaperIntent(context: Context): Intent =
    Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context.packageName, LIVE_WALLPAPER_CLASS))
