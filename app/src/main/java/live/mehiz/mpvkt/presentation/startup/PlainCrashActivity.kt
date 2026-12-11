package live.mehiz.mpvkt.presentation.startup

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Plain framework-View screen: no Compose, Koin, app theme or resource dependencies. */
class PlainCrashActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // The crash screen is a valid first frame; without this the startup watchdog
    // re-throws VELA_BLANK_SCREEN every 6 s while the log is on screen.
    StartupWatchdog.markFirstFrame()
    StartupLog.step("crash screen shown")
    val pad = (16 * resources.displayMetrics.density).toInt()
    // Read the crash log, then CLEAR it: the crash screen is a one-shot diagnostic. If we left
    // crash-last.txt on disk, VelaLaunchActivity would route every future launch straight back
    // here (hasCrash() == true forever) and the app could never start again until the user
    // manually taps Retry. The log itself is not lost — CrashWriter also writes a copy to
    // Downloads/mpvKt_logs.txt, and the text below is held in memory for this screen.
    val crashText = runCatching {
      CrashWriter.crashFile(this@PlainCrashActivity).readText()
    }.getOrDefault("no crash file")
    CrashWriter.clear(this)
    val body = TextView(this).apply {
      text = "--- crash-last.txt ---\n" + crashText +
        "\n\n--- startup-trace.txt ---\n" + StartupLog.text()
      textSize = 12f
      setTextColor(Color.parseColor("#E6EDF3"))
      typeface = Typeface.MONOSPACE
      setTextIsSelectable(true)
      gravity = Gravity.TOP
    }
    val scroll = ScrollView(this).apply { addView(body) }
    val row = actionsRow(body)

    setContentView(
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.parseColor("#0B1220"))
        setPadding(pad, pad, pad, pad)
        addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(
          row,
          LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
      }
    )
  }

  private fun actionsRow(body: TextView): LinearLayout {
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

    fun button(label: String, action: () -> Unit) = Button(this).apply {
      text = label
      setOnClickListener { action() }
    }

    row.addView(
      button("Copy") {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("vela-crash", body.text))
      }
    )
    row.addView(
      button("Share") {
        val send = Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, body.text)
        }
        startActivity(Intent.createChooser(send, "Share Vela crash log"))
      }
    )
    row.addView(
      button("Crash test") {
        throw IllegalStateException("VELA_CRASH_TEST")
      }
    )
    row.addView(
      button("Retry") {
        CrashWriter.clear(this)
        startActivity(
          Intent(this, VelaLaunchActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
          }
        )
        finish()
      }
    )
    return row
  }
}
