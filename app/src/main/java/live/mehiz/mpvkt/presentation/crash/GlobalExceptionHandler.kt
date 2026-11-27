package live.mehiz.mpvkt.presentation.crash

import live.mehiz.mpvkt.presentation.startup.CrashWriter
import kotlin.system.exitProcess

class GlobalExceptionHandler(private val context: android.content.Context) : Thread.UncaughtExceptionHandler {
  override fun uncaughtException(t: Thread, e: Throwable) {
    runCatching { CrashWriter.write(context, e, "crash on thread ${t.name}") }
    runCatching {
      context.startActivity(
        android.content.Intent(context, live.mehiz.mpvkt.presentation.startup.PlainCrashActivity::class.java).apply {
          addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
      )
    }
    exitProcess(0)
  }
}
