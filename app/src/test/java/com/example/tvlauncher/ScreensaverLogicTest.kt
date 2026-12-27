package com.example.tvlauncher

import com.example.tvlauncher.screensaver.GooglePhotosAlbumSync
import com.example.tvlauncher.screensaver.ScreensaverEngine
import com.example.tvlauncher.screensaver.ScreensaverSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreensaverLogicTest {

    @Test
    fun isValidGooglePhotosUrl_acceptsSharedUrlsAndRejectsOthers() {
        assertTrue(GooglePhotosAlbumSync.isValidGooglePhotosUrl("https://photos.app.goo.gl/AbCdEf123456"))
        assertTrue(GooglePhotosAlbumSync.isValidGooglePhotosUrl("https://photos.google.com/share/AF1QipN_test_token"))
        assertTrue(GooglePhotosAlbumSync.isValidGooglePhotosUrl("  https://photos.app.goo.gl/xyz  "))

        assertFalse(GooglePhotosAlbumSync.isValidGooglePhotosUrl(""))
        assertFalse(GooglePhotosAlbumSync.isValidGooglePhotosUrl("http://photos.app.goo.gl/AbCdEf"))
        assertFalse(GooglePhotosAlbumSync.isValidGooglePhotosUrl("https://example.com/share/abc"))
        assertFalse(GooglePhotosAlbumSync.isValidGooglePhotosUrl("https://photos.google.com/album/abc"))
        assertFalse(GooglePhotosAlbumSync.isValidGooglePhotosUrl("https://photos.app.goo.gl/"))
    }

    @Test
    fun extractPhotoBaseUrlsFromHtml_deduplicatesAndNormalizesResolution() {
        val sampleHtml = """
            <script>
              var a = "https:\/\/lh3.googleusercontent.com\/pw\/AP1GczM1234567890abcdef=w200-h200";
              var b = "https://lh3.googleusercontent.com/pw/AP1GczM1234567890abcdef";
              var c = "https://lh3.googleusercontent.com/pw/AP1GczM9876543210fedcba\u003dw640-h480";
              var avatar = "https://lh3.googleusercontent.com/a/default-user=s64";
            </script>
        """.trimIndent()

        val result = GooglePhotosAlbumSync.extractPhotoBaseUrlsFromHtml(sampleHtml)
        assertEquals(2, result.size)
        assertEquals("https://lh3.googleusercontent.com/pw/AP1GczM1234567890abcdef=w1920-h1080-no", result[0])
        assertEquals("https://lh3.googleusercontent.com/pw/AP1GczM9876543210fedcba=w1920-h1080-no", result[1])
    }

    @Test
    fun selectImagesForSource_enforcesStrictSingleSourceIsolation() {
        var localCalled = 0
        var googleCalled = 0

        val localResult = ScreensaverEngine.selectImagesForSource(
            source = ScreensaverSource.LOCAL,
            localImagesProvider = { localCalled++; listOf("/sdcard/a.jpg") },
            googleImagesProvider = { googleCalled++; listOf("/cache/g1.jpg") }
        )
        assertEquals(listOf("/sdcard/a.jpg"), localResult)
        assertEquals(1, localCalled)
        assertEquals(0, googleCalled)

        localCalled = 0
        googleCalled = 0
        val googleResult = ScreensaverEngine.selectImagesForSource(
            source = ScreensaverSource.GOOGLE_PHOTOS,
            localImagesProvider = { localCalled++; listOf("/sdcard/a.jpg") },
            googleImagesProvider = { googleCalled++; emptyList() }
        )
        assertTrue(googleResult.isEmpty())
        assertEquals(0, localCalled)
        assertEquals(1, googleCalled)

        localCalled = 0
        googleCalled = 0
        val oledResult = ScreensaverEngine.selectImagesForSource(
            source = ScreensaverSource.OLED_CLOCK,
            localImagesProvider = { localCalled++; listOf("/sdcard/a.jpg") },
            googleImagesProvider = { googleCalled++; listOf("/cache/g1.jpg") }
        )
        assertTrue(oledResult.isEmpty())
        assertEquals(0, localCalled)
        assertEquals(0, googleCalled)
    }
}
