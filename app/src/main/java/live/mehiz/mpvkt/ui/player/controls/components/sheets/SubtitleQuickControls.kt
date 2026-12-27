package live.mehiz.mpvkt.ui.player.controls.components.sheets

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `is`.xyz.mpv.MPVLib
import live.mehiz.mpvkt.preferences.SubtitlesPreferences
import live.mehiz.mpvkt.preferences.preference.collectAsState
import live.mehiz.mpvkt.ui.theme.spacing
import org.koin.compose.koinInject
import kotlin.math.roundToInt

/**
 * One-tap subtitle controls inside the subtitle sheet: the fix for an out-of-sync
 * subtitle without digging through the Settings panel. Primary subtitle track only.
 */
@Composable
fun SubtitleQuickControls(modifier: Modifier = Modifier) {
  val preferences = koinInject<SubtitlesPreferences>()
  val delay by MPVLib.propDouble["sub-delay"].collectAsState()
  val fontSize by MPVLib.propInt["sub-font-size"].collectAsState()
  val bold by MPVLib.propBoolean["sub-bold"].collectAsState()
  val italic by MPVLib.propBoolean["sub-italic"].collectAsState()

  val delayMs = ((delay ?: 0.0) * 1000).roundToInt()
  val size = fontSize ?: preferences.fontSize.get()

  fun setDelay(ms: Int) {
    MPVLib.setPropertyDouble("sub-delay", ms / 1000.0)
  }

  fun adjustDelay(deltaMs: Int) {
    setDelay((delayMs + deltaMs).coerceIn(-60_000, 60_000))
  }

  fun setSize(newSize: Int) {
    val clamped = newSize.coerceIn(16, 140)
    preferences.fontSize.set(clamped)
    MPVLib.setPropertyInt("sub-font-size", clamped)
  }

  val compact = PaddingValues(horizontal = 8.dp, vertical = 0.dp)

  Row(
    modifier = modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState())
      .padding(horizontal = MaterialTheme.spacing.smaller),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text("Delay", style = MaterialTheme.typography.labelLarge)
    TextButton(onClick = { adjustDelay(-500) }, contentPadding = compact) { Text("−0.5s") }
    TextButton(onClick = { adjustDelay(-100) }, contentPadding = compact) { Text("−0.1s") }
    Text(
      formatDelay(delayMs),
      fontWeight = FontWeight.Bold,
      style = MaterialTheme.typography.bodyMedium,
    )
    TextButton(onClick = { adjustDelay(100) }, contentPadding = compact) { Text("+0.1s") }
    TextButton(onClick = { adjustDelay(500) }, contentPadding = compact) { Text("+0.5s") }
    if (delayMs != 0) {
      TextButton(onClick = { setDelay(0) }, contentPadding = compact) { Text("Reset") }
    }
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .horizontalScroll(rememberScrollState())
      .padding(horizontal = MaterialTheme.spacing.smaller),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text("Size", style = MaterialTheme.typography.labelLarge)
    TextButton(onClick = { setSize(size - 4) }, contentPadding = compact) { Text("A−") }
    Text("$size", style = MaterialTheme.typography.bodyMedium)
    TextButton(onClick = { setSize(size + 4) }, contentPadding = compact) { Text("A+") }
    TextButton(
      onClick = {
        val next = !(bold ?: preferences.bold.get())
        preferences.bold.set(next)
        MPVLib.setPropertyBoolean("sub-bold", next)
      },
      contentPadding = compact,
    ) {
      Text("Bold", fontWeight = if (bold == true) FontWeight.ExtraBold else FontWeight.Normal)
    }
    TextButton(
      onClick = {
        val next = !(italic ?: preferences.italic.get())
        preferences.italic.set(next)
        MPVLib.setPropertyBoolean("sub-italic", next)
      },
      contentPadding = compact,
    ) {
      Text("Italic", fontWeight = if (italic == true) FontWeight.ExtraBold else FontWeight.Normal)
    }
  }
}

private fun formatDelay(ms: Int): String {
  val sign = if (ms >= 0) "+" else ""
  return "$sign${"%d.%02d".format(kotlin.math.abs(ms) / 1000, kotlin.math.abs(ms) % 1000 / 10)}s"
}
