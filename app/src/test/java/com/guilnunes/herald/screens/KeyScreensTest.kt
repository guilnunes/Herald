package com.guilnunes.herald.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.guilnunes.herald.HeraldApp
import com.guilnunes.herald.ui.HeraldTheme
import com.guilnunes.herald.ui.HomeScreen
import com.guilnunes.herald.ui.MainViewModel
import com.guilnunes.herald.ui.SettingsScreen
import com.guilnunes.herald.ui.SetupScreen
import org.junit.Rule
import org.junit.Test
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Key screens for Armature Design Appraisal (RUN-35 S2).
 * Every screen is shot at phone, large phone and tablet, light and dark, font 100% and 200%.
 * Files: app/build/screenshots/<screen>_<device>_<theme>_<font>.png. Run: ./gradlew recordRoborazziDebug
 * No Notion token is set, so nothing reaches the network: Setup is the first-run screen,
 * Home opens on Search with an empty library, Settings shows the connection as "Checking".
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = HeraldApp::class)
class KeyScreensTest {

    // A screen that never settles (an endless animation) fails after 4 minutes instead of hanging CI.
    @get:Rule val timeout: Timeout = Timeout.seconds(240)

    private val devices = listOf(
        "phone" to ("w411dp-h891dp" to "xxhdpi"),
        "largephone" to ("w480dp-h1040dp" to "xxhdpi"),
        "tablet" to ("w800dp-h1280dp" to "xhdpi"),
    )
    private val themes = listOf("light" to "notnight", "dark" to "night")
    private val fonts = listOf("font100" to 1f, "font200" to 2f)

    private fun shoot(screen: String, content: @Composable (MainViewModel) -> Unit) {
        for ((device, spec) in devices) for ((theme, mode) in themes) for ((font, scale) in fonts) {
            // Android qualifier order: size, then night mode, then density.
            val (size, dpi) = spec
            RuntimeEnvironment.setQualifiers("$size-$mode-$dpi")
            println("shoot $screen $device $theme $font")
            val vm = MainViewModel(ApplicationProvider.getApplicationContext())
            captureRoboImage("build/screenshots/${screen}_${device}_${theme}_$font.png") {
                val d = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(d.density, scale)) {
                    HeraldTheme { content(vm) }
                }
            }
        }
    }

    @Test fun setup() = shoot("setup") { SetupScreen(it) }

    @Test fun home() = shoot("home") { HomeScreen(it) }

    @Test fun settings() = shoot("settings") { SettingsScreen(it) }
}
