package com.example.tvlauncher.ui.main

import android.graphics.drawable.ColorDrawable
import com.example.tvlauncher.browser.StreamSniffer
import com.example.tvlauncher.data.AppFolder
import com.example.tvlauncher.data.AppInfo
import com.example.tvlauncher.data.DefaultDataRepository
import com.example.tvlauncher.data.PrivateDnsManager
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.data.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class MainScreenViewModelTest {

  private fun dummyApp(pkg: String, label: String): AppInfo = AppInfo(
    label = label,
    packageName = pkg,
    activityName = "$pkg.MainActivity",
    icon = ColorDrawable()
  )

  @Test
  fun formatFolderLabel_handlesNullAndPaths() {
    assertEquals("Seçilmedi (Siyah OLED Saat)", ScreensaverMediaLoader.formatFolderLabel(null))
    assertEquals("Pictures", ScreensaverMediaLoader.formatFolderLabel("/storage/emulated/0/Pictures"))
  }

  @Test
  fun updateChecker_comparesSemverCorrectly() {
    assertTrue(UpdateChecker.compareVersions("2.5.2", "2.5.1") > 0)
    assertEquals(0, UpdateChecker.compareVersions("2.5.1", "2.5.1"))
    assertEquals("2.5.2", UpdateChecker.extractSemver("v2.5.2"))
  }

  @Test
  fun dataRepository_blacklistNeverHidesUserAppsAndRespectsLocaleRoot() {
    val prevLocale = Locale.getDefault()
    try {
      Locale.setDefault(Locale.forLanguageTag("tr-TR"))

      // User-installed apps with "test", "bluetooth", "factory", "sistem" must NEVER be hidden
      assertTrue(DefaultDataRepository.shouldIncludeApp("org.zwanoo.android.speedtest", "Speedtest", isTvApp = true, isSystemApp = false))
      assertTrue(DefaultDataRepository.shouldIncludeApp("com.example.bluetooth.audio", "Bluetooth Audio", isTvApp = false, isSystemApp = false))
      assertTrue(DefaultDataRepository.shouldIncludeApp("com.game.idlefactory", "Idle Factory", isTvApp = false, isSystemApp = false))
      assertTrue(DefaultDataRepository.shouldIncludeApp("com.tools.sysinfo", "Sistem Bilgisi", isTvApp = false, isSystemApp = false))

      // Core system bloatware must still be hidden even with uppercase I under Turkish locale
      assertFalse(DefaultDataRepository.shouldIncludeApp("com.android.INPUTMETHOD.latin", "Keyboard", isTvApp = false, isSystemApp = true))
      assertFalse(DefaultDataRepository.shouldIncludeApp("com.android.settings", "Settings", isTvApp = true, isSystemApp = true))
      assertFalse(DefaultDataRepository.shouldIncludeApp("com.google.android.tv.fallbacklauncher", "Fallback", isTvApp = true, isSystemApp = true))

      // Exact brand color matching avoids false positives
      assertEquals(0xFF1E88E5.toInt(), DefaultDataRepository.lookupBrandColor("com.google.android.tv"))
      assertNull(DefaultDataRepository.lookupBrandColor("com.google.android.tv.remote.service"))
      assertNull(DefaultDataRepository.lookupBrandColor("com.ted"))
    } finally {
      Locale.setDefault(prevLocale)
    }
  }

  @Test
  fun privateDnsManager_validatesDotHostnameAndRejectsIpLiterals() {
    assertTrue(PrivateDnsManager.isValidDotHostname("one.one.one.one"))
    assertTrue(PrivateDnsManager.isValidDotHostname("dns.adguard-dns.com"))
    assertTrue(PrivateDnsManager.isValidDotHostname("DNS.GOOGLE"))

    // Reject raw IPv4, IPv6, schemes, ports, spaces, malformed labels
    assertFalse(PrivateDnsManager.isValidDotHostname("1.1.1.1"))
    assertFalse(PrivateDnsManager.isValidDotHostname("8.8.8.8"))
    assertFalse(PrivateDnsManager.isValidDotHostname("2606:4700:4700::1111"))
    assertFalse(PrivateDnsManager.isValidDotHostname("https://dns.google"))
    assertFalse(PrivateDnsManager.isValidDotHostname("dns.google:853"))
    assertFalse(PrivateDnsManager.isValidDotHostname(".."))
    assertFalse(PrivateDnsManager.isValidDotHostname("localhost"))
    assertFalse(PrivateDnsManager.isValidDotHostname("-bad.example.com"))
  }

  @Test
  fun moveApp_reordersAcrossVisibleAppsSkippingHiddenApps() {
    val visible = listOf("pkg.a", "pkg.d", "pkg.e")
    val currentOrder = listOf("pkg.a", "pkg.b_hidden", "pkg.c_hidden", "pkg.d", "pkg.e")

    // Moving pkg.a right by +1 in visible list must place it directly after pkg.d
    val moved = MainScreenViewModel.computeMovedOrder(
      visiblePackages = visible,
      currentOrder = currentOrder,
      packageName = "pkg.a",
      step = 1
    )
    assertEquals(listOf("pkg.d", "pkg.a", "pkg.e", "pkg.b_hidden", "pkg.c_hidden"), moved)
  }

  @Test
  fun buildGoogleSearchUrl_handlesQueriesUrlsDomainsAndBlank() {
    assertEquals("", MainScreenViewModel.buildGoogleSearchUrl("   "))
    assertEquals("https://www.eroldizdar.tr/blog", MainScreenViewModel.buildGoogleSearchUrl("https://www.eroldizdar.tr/blog"))
    assertEquals("http://example.com", MainScreenViewModel.buildGoogleSearchUrl("  http://example.com  "))
    assertEquals("https://example.com", MainScreenViewModel.buildGoogleSearchUrl("example.com"))
    assertEquals("https://sub.example.org/tv", MainScreenViewModel.buildGoogleSearchUrl("sub.example.org/tv"))
    assertEquals(
      "https://www.google.com/search?q=android+tv+launcher",
      MainScreenViewModel.buildGoogleSearchUrl("android tv launcher")
    )
    assertEquals(
      "https://www.google.com/search?q=hava+durumu+istanbul+%C5%9F%C4%B1k",
      MainScreenViewModel.buildGoogleSearchUrl("hava durumu istanbul şık")
    )
  }

  @Test
  fun customFolders_crudAndJsonPersistence() {
    var folders = emptyList<AppFolder>()
    folders = MainScreenViewModel.applyCreateFolder(folders, "f1", "  Medya  ")
    folders = MainScreenViewModel.applyCreateFolder(folders, "f2", "   ") // blank ignored
    assertEquals(1, folders.size)
    assertEquals("Medya", folders[0].name)

    folders = MainScreenViewModel.applyToggleAppInFolder(folders, "f1", "com.netflix.ninja")
    folders = MainScreenViewModel.applyToggleAppInFolder(folders, "f1", "com.spotify.tv.android")
    assertEquals(listOf("com.netflix.ninja", "com.spotify.tv.android"), folders[0].packageNames)

    // Toggling again removes the package
    folders = MainScreenViewModel.applyToggleAppInFolder(folders, "f1", "com.netflix.ninja")
    assertEquals(listOf("com.spotify.tv.android"), folders[0].packageNames)

    // Rename folder
    folders = MainScreenViewModel.applyRenameFolder(folders, "f1", "Müzik & \"TV\"")
    assertEquals("Müzik & \"TV\"", folders[0].name)

    // JSON round-trip for folder list
    val json = MainScreenViewModel.serializeFoldersJson(folders)
    assertEquals(folders, MainScreenViewModel.parseFoldersJson(json))

    // Delete folder
    folders = MainScreenViewModel.applyDeleteFolder(folders, "f1")
    assertTrue(folders.isEmpty())
  }

  @Test
  fun folderFilter_restrictsVisibleAppsAndCombinesWithSearch() {
    val apps = listOf(
      dummyApp("com.netflix.ninja", "Netflix"),
      dummyApp("org.zwanoo.android.speedtest", "Speedtest"),
      dummyApp("com.spotify.tv.android", "Spotify")
    )

    val filtered = MainScreenViewModel.computeVisibleOrderedApps(
      apps = apps,
      order = emptyList(),
      sort = "alphabetical",
      hidden = emptySet(),
      browserRemoved = false,
      filesRemoved = false,
      query = "",
      folderPackages = setOf("com.netflix.ninja", "com.spotify.tv.android")
    )
    assertEquals(listOf("com.netflix.ninja", "com.spotify.tv.android"), filtered.map { it.packageName })

    val filteredAndSearched = MainScreenViewModel.computeVisibleOrderedApps(
      apps = apps,
      order = emptyList(),
      sort = "alphabetical",
      hidden = emptySet(),
      browserRemoved = false,
      filesRemoved = false,
      query = "spot",
      folderPackages = setOf("com.netflix.ninja", "com.spotify.tv.android")
    )
    assertEquals(listOf("com.spotify.tv.android"), filteredAndSearched.map { it.packageName })
  }

  @Test
  fun backupJson_roundTripsAllLauncherSettings() {
    val original = LauncherSettingsBackup(
      favorites = setOf("com.netflix.ninja", "com.spotify.tv.android"),
      hiddenApps = setOf("com.example.hidden"),
      customOrder = listOf("com.netflix.ninja", "org.zwanoo.android.speedtest"),
      gridColumns = 8,
      sortType = "custom",
      backgroundType = "custom_color",
      presetTheme = "emerald",
      customBgStart = "#112233",
      customBgEnd = "#010203",
      iconSizeSetting = "large",
      screensaverTimeoutMin = 10,
      screensaverFolder = "/storage/emulated/0/Pictures/My \"Photos\"",
      appLanguage = "en",
      customFolders = listOf(
        AppFolder("f_media", "Medya & \"Film\"", listOf("com.netflix.ninja", "com.spotify.tv.android")),
        AppFolder("f_tools", "Araçlar", listOf("org.zwanoo.android.speedtest"))
      )
    )

    val json = MainScreenViewModel.serializeBackupJson(original)
    val restored = MainScreenViewModel.parseBackupJson(json)
    assertEquals(original, restored)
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
