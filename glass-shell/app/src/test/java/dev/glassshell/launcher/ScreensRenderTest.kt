package dev.glassshell.launcher

import android.content.ComponentName
import android.os.Process
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.glassshell.launcher.data.AppEntry
import dev.glassshell.launcher.data.NotifAction
import dev.glassshell.launcher.data.NotifItem
import dev.glassshell.launcher.data.ShellSettings
import dev.glassshell.launcher.system.PermissionState
import dev.glassshell.launcher.system.QsState
import dev.glassshell.launcher.ui.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi") // Galaxy A56 logical size (1080x2340 @ ~2.625)
class ScreensRenderTest {
    @get:Rule val rule = createComposeRule()

    private val names = listOf("Calculator", "Calendar", "Camera", "Chrome", "Clock", "Contacts", "Drive", "Files",
        "Gallery", "Gmail", "Maps", "Messages", "Music", "Notes", "Phone", "Photos", "Play Store", "Settings",
        "Spotify", "Termux", "Weather", "YouTube", "Samsung Health", "Wallet")
    private val apps = names.map {
        AppEntry("k_$it", it, "pkg.${it.lowercase().replace(" ", "")}", ComponentName("p", "c"), Process.myUserHandle(), false)
    }
    private val settings = ShellSettings(dock = listOf("k_Phone", "k_Messages", "k_Chrome", "k_Camera"))
    private val noMenu = AppMenuActions(false, {}, {}, {}, {})
    private val qs = QsState(wifi = true, bluetooth = true, battery = 78, charging = true, brightness = 0.6f, autoRotate = true)

    @Composable
    private fun Wallpaper(content: @Composable () -> Unit) {
        MaterialTheme(colorScheme = darkColorScheme()) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF243B6B), Color(0xFF6B3F8E), Color(0xFFD7816A))))) {
                content()
            }
        }
    }

    @Test fun searchRanking() {
        val r = searchApps(apps, "ca")
        assertEquals(listOf("Calculator", "Calendar", "Camera"), r.take(3).map { it.label })
        assertEquals("Samsung Health", searchApps(apps, "sh").first().label) // initials
        assertEquals("Play Store", searchApps(apps, "store").first().label) // word prefix
    }

    @Test fun home() {
        rule.setContent {
            Wallpaper {
                Column(Modifier.fillMaxSize()) {
                    Spacer(Modifier.height(60.dp))
                    ClockHeader(settings, qs, System.currentTimeMillis() + 8 * 3600_000, {}, {})
                    Spacer(Modifier.height(16.dp))
                    SetupCard(listOf("notifications", "gestures"), {}, {})
                    val pager = rememberPagerState { 2 }
                    AppPager(apps.filter { it.key !in settings.dock }, settings, pager, { null }, 0,
                        mapOf("pkg.gmail" to 2), { _, _ -> }, { noMenu }, Modifier.weight(1f).fillMaxWidth().background(Color.Transparent)) {}
                    PageDots(2, 0, Modifier.height(20.dp))
                    Dock(apps.filter { it.key in settings.dock }, settings, { null }, 0, emptyMap(), { _, _ -> }, { noMenu })
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
        rule.onRoot().captureRoboImage("build/shots/home.png")
    }

    @Test fun shade() {
        val now = System.currentTimeMillis()
        val notifs = listOf(
            NotifItem("1", "pkg.messages", "Sam", "Running 10 min late, grab a coffee?", now - 60_000, true, null,
                listOf(NotifAction("Reply", null, emptyList()), NotifAction("Mark read", null, emptyList())), false),
            NotifItem("2", "pkg.messages", "Alex", "Photos from the weekend", now - 600_000, true, null, emptyList(), false),
            NotifItem("3", "pkg.messages", "Jo", "ok", now - 900_000, true, null, emptyList(), false),
            NotifItem("4", "pkg.gmail", "Invoice #4821", "Your payment was received.", now - 3600_000, true, null, emptyList(), false),
        )
        rule.setContent {
            Wallpaper {
                val scope = rememberCoroutineScope()
                val panel = PanelState(scope, 1)
                NotificationShade(qs, true, true, notifs, panel, { null }, { it.removePrefix("pkg.").replaceFirstChar(Char::uppercase) },
                    ShadeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}))
            }
        }
        rule.onRoot().captureRoboImage("build/shots/shade.png")
    }

    @Test fun drawer() {
        rule.setContent {
            Wallpaper {
                val scope = rememberCoroutineScope()
                AppDrawer(apps, apps.take(4), settings, "", {}, rememberLazyGridState(), PanelState(scope, -1), FocusRequester(),
                    { null }, 0, emptyMap(), { _, _ -> }, {}, { noMenu })
            }
        }
        rule.onRoot().captureRoboImage("build/shots/drawer.png")
    }

    @Test fun settings() {
        rule.setContent {
            Wallpaper {
                SettingsScreen(settings, PermissionState(isDefaultHome = true, notifications = true), apps.take(1), { null },
                    SettingsActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}))
            }
        }
        rule.onRoot().captureRoboImage("build/shots/settings.png")
    }
}
