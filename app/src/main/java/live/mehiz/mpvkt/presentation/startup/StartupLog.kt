package live.mehiz.mpvkt.presentation.startup

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A short startup trace in `filesDir/startup.log`, plus an in-memory ring so the fallback screen
 * can show what happened even before the file has been flushed.
 *
 * Exists because a blank first frame produces no crash, so nothing reached [CrashActivity] and
 * the phone gave us no evidence at all. Each step is one line: App onCreate, Activity onCreate,
 * setContent, first frame. If the first frame never arrives, [StartupWatchdog] posts a
 * notification and then swaps in a plain-View error screen carrying this text.
 */
object StartupLog {

  private const val FILE_NAME = "startup.log"
  private const val MAX_LINES = 60

  @Volatile
  private var appContext: Context? = null

  /** The last fault recorded; shown verbatim on the fallback screen. */
  @Volatile
  var lastError: String? = null
    private set

  private val ring = ArrayDeque<String>()
  private val stamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

  fun attach(context: Context) {
    appContext = context.applicationContext
  }

  fun step(step: String) = write(step)

  fun fault(message: String) {
    lastError = message
    write("ERROR $message")
  }

  /** The full log as text, preferring the file so earlier process starts are included. */
  fun text(): String = runCatching {
    appContext?.let { File(it.filesDir, FILE_NAME).readText() }
  }.getOrNull() ?: read()

  fun read(): String = ring.joinToString("\n").ifBlank { "no startup trace yet" }

  @Synchronized
  private fun write(line: String) {
    val entry = "${stamp.format(Date())}  $line"
    ring.addLast(entry)
    while (ring.size > MAX_LINES) ring.removeFirst()
    val ctx = appContext ?: return
    runCatching {
      File(ctx.filesDir, FILE_NAME).writeText(ring.joinToString("\n") + "\n")
    }
  }
}
