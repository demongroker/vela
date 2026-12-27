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
import live.mehiz.mpvkt.preferences.AudioPreferences
import live.mehiz.mpvkt.preferences.preference.collectAsState
import live.mehiz.mpvkt.ui.theme.spacing
import org.koin.compose.koinInject
import kotlin.math.abs
import kotlin.math.roundToInt

/** Audio-delay shortcuts and the HDMI passthrough toggle, inside the audio sheet. */
@Composable
fun AudioQuickControls(modifier: Modifier = Modifier) {
  val preferences = koinInject<AudioPreferences>()
  val delay by MPVLib.propDouble["audio-delay"].collectAsState()
  val passthrough by preferences.audioPassthrough.collectAsState()
  val delayMs = ((delay ?: 0.0) * 1000).roundToInt()

  fun setDelay(ms: Int) {
    MPVLib.setPropertyDouble("audio-delay", ms / 1000.0)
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
    Text("Audio delay", style = MaterialTheme.typography.labelLarge)
    TextButton(onClick = { setDelay((delayMs - 100).coerceAtLeast(-60_000)) }, contentPadding = compact) {
      Text("−0.1s")
    }
    Text(
      "${if (delayMs >= 0) "+" else ""}${abs(delayMs) / 1000}.${abs(delayMs) % 1000 / 100}s",
      fontWeight = FontWeight.Bold,
      style = MaterialTheme.typography.bodyMedium,
    )
    TextButton(onClick = { setDelay((delayMs + 100).coerceAtMost(60_000)) }, contentPadding = compact) {
      Text("+0.1s")
    }
    if (delayMs != 0) {
      TextButton(onClick = { setDelay(0) }, contentPadding = compact) { Text("Reset") }
    }
    TextButton(
      onClick = {
        val next = !passthrough
        preferences.audioPassthrough.set(next)
        runCatching {
          MPVLib.setPropertyString(
            "audio-spdif",
            if (next) PASSTHROUGH_CODECS else "",
          )
        }
      },
      contentPadding = compact,
    ) {
      Text(
        if (passthrough) "Passthrough: On" else "Passthrough: Off",
        fontWeight = if (passthrough) FontWeight.ExtraBold else FontWeight.Normal,
      )
    }
  }
}

const val PASSTHROUGH_CODECS = "ac3,eac3,dts,dts-hd,truehd"
