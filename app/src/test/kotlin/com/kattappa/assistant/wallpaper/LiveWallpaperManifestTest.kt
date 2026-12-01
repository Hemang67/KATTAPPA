package com.kattappa.assistant.wallpaper

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/** Android only offers the wallpaper when the manifest declares it exactly like this. */
class LiveWallpaperManifestTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val service = manifest.substringAfter("android:name=\".wallpaper.KattappaLiveWallpaper\"", missingDelimiterValue = "")
        .substringBefore("</service>")

    @Test fun isDeclaredAsAWallpaperService() {
        assertThat(service).contains("android:permission=\"android.permission.BIND_WALLPAPER\"")
        assertThat(service).contains("android:exported=\"true\"")
        assertThat(service).contains("android.service.wallpaper.WallpaperService")
        assertThat(service).contains("android:resource=\"@xml/kattappa_wallpaper\"")
    }

    @Test fun aPhoneWithoutLiveWallpapersCanStillInstallKattappa() {
        assertThat(manifest).contains("android.software.live_wallpaper")
        assertThat(manifest.substringAfter("android.software.live_wallpaper").substringBefore("/>")).contains("android:required=\"false\"")
    }

    @Test fun theDescriptionResourcesExist() {
        assertThat(File("src/main/res/xml/kattappa_wallpaper.xml").readText()).contains("@string/live_wallpaper_description")
        assertThat(File("src/main/res/values/strings.xml").readText()).contains("live_wallpaper_description")
    }
}
