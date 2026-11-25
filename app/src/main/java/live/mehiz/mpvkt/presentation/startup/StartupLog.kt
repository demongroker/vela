package live.mehiz.mpvkt.presentation.startup

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Timestamped breadcrumbs in files/startup-trace.txt plus an in-memory ring. */
object StartupLog {
  private const val FILE_NAME = "startup-trace.txt"
  private const val MAX_LINES = 120

  @Volatile
  private var appContext: Context? = null

  @Volatile
  var lastError: String? = null
    private set

  private val ring = ArrayDeque<String>()
  private val steps = ArrayDeque<String>()
  private val stamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

  fun attach(context: Context) {
    appContext = context.applicationContext
  }

  fun step(step: String) = write(step)

  fun fault(message: String) {
    lastError = message
    write("ERROR $message")
  }

  fun lastStep(): String = synchronized(this) { steps.lastOrNull() ?: "no stage recorded" }

  fun text(): String = runCatching {
    appContext?.let { File(it.filesDir, FILE_NAME).readText() }
  }.getOrNull()?.takeIf { it.isNotBlank() } ?: read()

  fun read(): String = synchronized(this) { ring.joinToString("\n") }.ifBlank { "no startup trace yet" }

  @Synchronized
  private fun write(line: String) {
    val entry = "${stamp.format(Date())}  $line"
    ring.addLast(entry)
    steps.addLast(line)
    while (ring.size > MAX_LINES) ring.removeFirst()
    while (steps.size > MAX_LINES) steps.removeFirst()
    val ctx = appContext ?: return
    runCatching { File(ctx.filesDir, FILE_NAME).writeText(ring.joinToString("\n") + "\n") }
  }
}
