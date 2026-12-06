package com.example.tvlauncher.ui.main

import com.example.tvlauncher.data.ScreensaverMediaLoader
import org.junit.Assert.assertEquals
import org.junit.Test

class MainScreenViewModelTest {
  @Test
  fun formatFolderLabel_handlesNullAndPaths() {
    assertEquals("Seçilmedi (Siyah OLED Saat)", ScreensaverMediaLoader.formatFolderLabel(null))
    assertEquals("Pictures", ScreensaverMediaLoader.formatFolderLabel("/storage/emulated/0/Pictures"))
  }
}
