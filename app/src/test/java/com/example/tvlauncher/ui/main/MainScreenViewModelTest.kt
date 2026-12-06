package com.example.tvlauncher.ui.main

import com.example.tvlauncher.browser.StreamSniffer
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.data.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MainScreenViewModelTest {
  @Test
  fun formatFolderLabel_handlesNullAndPaths() {
    assertEquals("Seçilmedi (Siyah OLED Saat)", ScreensaverMediaLoader.formatFolderLabel(null))
    assertEquals("Pictures", ScreensaverMediaLoader.formatFolderLabel("/storage/emulated/0/Pictures"))
  }

  @Test
  fun updateChecker_comparesSemverCorrectly() {
    assertTrue(UpdateChecker.compareVersions("2.2.0", "2.1.0") > 0)
    assertEquals(0, UpdateChecker.compareVersions("2.1.0", "2.1.0"))
  }

  @Test
  fun streamSniffer_detectsM3u8AndParsesM3u() {
    assertEquals("HLS (M3U8)", StreamSniffer.classifyStreamUrl("https://cdn.example.com/live/master.m3u8?token=abc"))
    assertEquals("MP4 Video", StreamSniffer.classifyStreamUrl("https://cdn.example.com/movie.mp4"))
    assertNull(StreamSniffer.classifyStreamUrl("https://cdn.example.com/logo.png"))

    assertEquals("https://example.com", StreamSniffer.normalizeInputToUrl("example.com"))
    assertTrue(StreamSniffer.normalizeInputToUrl("android tv launcher").startsWith("https://www.google.com/search?q="))

    val m3u = """
      #EXTM3U
      #EXTINF:-1 group-title="Haber",TRT Haber
      https://example.com/trthaber.m3u8
      #EXTINF:-1 group-title="Spor",Spor TV
      https://example.com/sportv.m3u8
    """.trimIndent()
    val channels = StreamSniffer.parseM3uContent(m3u)
    assertEquals(2, channels.size)
    assertEquals("TRT Haber", channels[0].name)
    assertEquals("Haber", channels[0].group)
  }
}
