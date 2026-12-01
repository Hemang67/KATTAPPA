package com.kattappa.assistant.integration.wallpaper

import android.app.Application
import android.app.WallpaperManager
import android.content.ComponentName
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveWallpaperLauncherTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun opensAndroidsOwnPreview_forKattappasLiveWallpaper() {
        val intent = liveWallpaperIntent(context)
        assertThat(intent.action).isEqualTo(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
        val component = intent.getParcelableExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName::class.java)
        assertThat(component).isEqualTo(ComponentName(context.packageName, LIVE_WALLPAPER_CLASS))
    }

    @Test fun theServiceNameMatchesTheClassInTheAppManifest() {
        assertThat(LIVE_WALLPAPER_CLASS).isEqualTo("com.kattappa.assistant.wallpaper.KattappaLiveWallpaper")
    }
}
