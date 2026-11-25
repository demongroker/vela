package live.mehiz.mpvkt

import android.os.Bundle
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import live.mehiz.mpvkt.preferences.AppearancePreferences
import live.mehiz.mpvkt.presentation.startup.StartupLog
import live.mehiz.mpvkt.presentation.startup.StartupWatchdog
import live.mehiz.mpvkt.preferences.preference.collectAsState
import live.mehiz.mpvkt.presentation.Screen
import live.mehiz.mpvkt.ui.home.HomeScreen
import live.mehiz.mpvkt.ui.theme.DarkMode
import live.mehiz.mpvkt.ui.theme.MpvKtTheme
import live.mehiz.mpvkt.ui.utils.LocalBackStack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
  private val appearancePreferences by inject<AppearancePreferences>()

  private var firstFrameLogged = false

  override fun onCreate(savedInstanceState: Bundle?) {
    try {
      super.onCreate(savedInstanceState)
      StartupLog.step("MainActivity onCreate")
      setContent {
      val dark by appearancePreferences.darkMode.collectAsState()
      val isSystemInDarkTheme = isSystemInDarkTheme()
      enableEdgeToEdge(
        SystemBarStyle.auto(
          lightScrim = Color.White.toArgb(),
          darkScrim = Color.White.toArgb(),
        ) { dark == DarkMode.Dark || (dark == DarkMode.System && isSystemInDarkTheme) },
      )
      MpvKtTheme { Surface { Navigator() } }
    }
      StartupLog.step("Compose setContent returned")
      logFirstFrame()
      watchStartup()
    } catch (t: Throwable) {
      // The launcher itself shows the plain-View fallback, so a failure in Application or in
      // Compose setup still leaves a visible, copyable error instead of a blank screen.
      StartupLog.fault("MainActivity startup threw: ${StartupWatchdog.describe(t)}")
      runCatching { setContentView(StartupWatchdog.fallbackView(this)) }
    }
  }

  /** A pre-draw pass on the decor view is the closest available signal that a frame really drew. */
  private fun logFirstFrame() {
    window.decorView.viewTreeObserver.addOnPreDrawListener(
      object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
          if (!firstFrameLogged) {
            firstFrameLogged = true
            StartupLog.step("first frame drawn")
          }
          return true
        }
      },
    )
  }

  /**
   * 5 s without a first frame posts the "Vela" notification; 8 s swaps in the plain-View
   * fallback screen with the log and a Copy button. No Compose involved in either path, so it
   * still works when composition itself is what failed.
   */
  private fun watchStartup() {
    CoroutineScope(Dispatchers.Main).launch {
      delay(StartupWatchdog.SLOW_AFTER_MS)
      if (!firstFrameLogged) {
        StartupLog.fault("no first frame within ${StartupWatchdog.SLOW_AFTER_MS / 1000}s")
        StartupWatchdog.notifySlow(this@MainActivity)
      }
      delay(StartupWatchdog.FALLBACK_AFTER_MS - StartupWatchdog.SLOW_AFTER_MS)
      if (!firstFrameLogged) {
        StartupLog.fault("no first frame within ${StartupWatchdog.FALLBACK_AFTER_MS / 1000}s")
        setContentView(StartupWatchdog.fallbackView(this@MainActivity))
      }
    }
  }

  @Composable
  fun Navigator() {
    val backstack = rememberNavBackStack<Screen>(HomeScreen)
    CompositionLocalProvider(LocalBackStack provides backstack) {
      NavDisplay(
        backStack = backstack,
        onBack = { backstack.removeLastOrNull() },
        entryProvider = { route -> NavEntry(route) { (it as Screen).Content() } },
        popTransitionSpec = {
          fadeIn(animationSpec = tween(220)) +
            slideIn(animationSpec = tween(220)) { IntOffset(-it.width / 2, 0) } togetherWith
            fadeOut(animationSpec = tween(220)) +
            slideOut(animationSpec = tween(220)) { IntOffset(it.width / 2, 0) }
        },
        transitionSpec = {
          fadeIn(animationSpec = tween(220)) +
            slideIn(animationSpec = tween(220)) { IntOffset(it.width / 2, 0) } togetherWith
            fadeOut(animationSpec = tween(220)) +
            slideOut(animationSpec = tween(220)) { IntOffset(-it.width / 2, 0) }
        },
        predictivePopTransitionSpec = {
          (
            fadeIn(animationSpec = tween(220)) +
              scaleIn(
                animationSpec = tween(220, delayMillis = 30),
                initialScale = .9f,
                TransformOrigin(-1f, .5f),
              )
            ).togetherWith(
            fadeOut(animationSpec = tween(220)) +
              scaleOut(animationSpec = tween(220, delayMillis = 30), targetScale = .9f, TransformOrigin(-1f, .5f)),
          )
        },
      )
    }
  }
}
