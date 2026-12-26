package com.example.tvlauncher.ui.main

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.tvlauncher.data.AppInfo
import com.example.tvlauncher.data.DataRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** UI tests for [com.example.tvlauncher.ui.main.MainScreen]. */
class MainScreenTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private lateinit var fakeApps: List<AppInfo>

  @Before
  fun setup() {
    fakeApps = listOf(
      AppInfo(
        label = "Sample Video",
        packageName = "com.example.sample.video",
        activityName = "com.example.sample.video.MainActivity",
        icon = ColorDrawable(Color.CYAN)
      ),
      AppInfo(
        label = "Speedtest",
        packageName = "org.zwanoo.android.speedtest",
        activityName = "org.zwanoo.android.speedtest.MainActivity",
        icon = ColorDrawable(Color.BLUE)
      )
    )
    val fakeRepo = object : DataRepository {
      override val data: Flow<List<AppInfo>> = flowOf(fakeApps)
    }
    val viewModel = MainScreenViewModel(fakeRepo, composeTestRule.activity.applicationContext)
    composeTestRule.setContent {
      MainScreen(
        data = fakeApps,
        viewModel = viewModel
      )
    }
  }

  @Test
  fun appGrid_displaysProvidedApps() {
    composeTestRule.onNodeWithText("Sample Video").assertExists()
    composeTestRule.onNodeWithText("Speedtest").assertExists()
  }
}
