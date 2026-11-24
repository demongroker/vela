package live.mehiz.mpvkt.presentation.crash

import android.content.Context
import android.content.Intent
import kotlin.system.exitProcess
import live.mehiz.mpvkt.presentation.startup.StartupLog

class GlobalExceptionHandler(
  private val context: Context,
  private val activity: Class<*>
) : Thread.UncaughtExceptionHandler {

  override fun uncaughtException(t: Thread, e: Throwable) {
    // The crash screen shows the stack, but the startup log is what survives for a report.
    StartupLog.fault("${e.javaClass.name}: ${e.message}")
    val intent = Intent(context, activity)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
    intent.putExtra("exception", e.stackTraceToString())
    context.startActivity(intent)
    exitProcess(0)
  }
}
