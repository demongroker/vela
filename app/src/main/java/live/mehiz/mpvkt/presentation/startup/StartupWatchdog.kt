package live.mehiz.mpvkt.presentation.startup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import live.mehiz.mpvkt.MainActivity
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

object StartupWatchdog {
  const val CHANNEL_ID = "vela_startup"
  const val CHANNEL_NAME = "Vela"
  const val SLOW_AFTER_MS = 5_000L
  const val MAIN_FROZEN_AFTER_MS = 5_000L
  // Raised from 6s: a cold start right after an app update (dexopt/JIT, Room open, first
  // Compose frame) can legitimately exceed 6s on a large library, which false-fired the
  // blank-screen crash and (before the one-shot fix) bricked the app. 15s still catches a
  // genuine hang but stops punishing a merely-slow first launch. markFirstFrame() cancels it.
  const val BLANK_CRASH_AFTER_MS = 15_000L
  private const val NOTIFICATION_ID = 4711
  private val timer = Executors.newSingleThreadScheduledExecutor { r ->
    Thread(r, "vela-startup-watch").apply { isDaemon = true }
  }
  private val firstFrame = AtomicBoolean(false)
  private val armed = AtomicBoolean(false)
  private val appContext = AtomicReference<Context?>(null)

  fun markFirstFrame() {
    if (firstFrame.compareAndSet(false, true)) {
      StartupLog.step("first frame drawn")
      appContext.get()?.let { ctx ->
        runCatching {
          (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .cancel(NOTIFICATION_ID)
        }
      }
    }
  }

  fun hasFirstFrame(): Boolean = firstFrame.get()

  fun describe(t: Throwable?): String = t?.let { "${it.javaClass.name}: ${it.message}" } ?: "no exception recorded"

  /** Pure text so the exact crash message is assertable in a JVM test. */
  fun blankScreenMessage(lastStage: String): String = "VELA_BLANK_SCREEN: last stage = $lastStage"

  /** Arm once per process, from Application.onCreate, before any Activity or Compose work. */
  fun arm(context: Context) {
    if (!armed.compareAndSet(false, true)) return
    val app = context.applicationContext
    appContext.set(app)
    val mainResponded = AtomicBoolean(false)
    Handler(Looper.getMainLooper()).post { mainResponded.set(true) }

    timer.schedule({
      if (!mainResponded.get()) {
        runCatching { CrashWriter.appendMainThreadDump(app) }
        StartupLog.fault("main thread did not respond within ${MAIN_FROZEN_AFTER_MS / 1000}s")
      }
    }, MAIN_FROZEN_AFTER_MS, TimeUnit.MILLISECONDS)

    timer.schedule({
      if (!hasFirstFrame()) runCatching { notifySlow(app) }
    }, SLOW_AFTER_MS, TimeUnit.MILLISECONDS)

    timer.schedule({
      if (!hasFirstFrame()) {
        val message = blankScreenMessage(StartupLog.lastStep())
        StartupLog.fault(message)
        // A fresh thread: exceptions thrown inside a ScheduledExecutor are swallowed.
        Thread({ throw IllegalStateException(message) }, "vela-blank-crash").start()
      }
    }, BLANK_CRASH_AFTER_MS, TimeUnit.MILLISECONDS)
  }

  fun notifySlow(context: Context) {
    if (hasFirstFrame()) return
    val ctx = context.applicationContext
    val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      nm.createNotificationChannel(
        NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
          description = "Startup problems"
        },
      )
    }
    val tap = runCatching {
      PendingIntent.getActivity(
        ctx,
        0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }.getOrNull()
    runCatching {
      nm.notify(
        NOTIFICATION_ID,
        NotificationCompat.Builder(ctx, CHANNEL_ID)
          .setSmallIcon(android.R.drawable.stat_sys_warning)
          .setContentTitle("Vela is still starting")
          .setContentText("First frame has not drawn yet.")
          .setAutoCancel(true)
          .setContentIntent(tap)
          .build(),
      )
    }
  }

  /** Kept for the forced-fallback test hook; the blank-screen path now crashes on purpose. */
  fun fallbackView(context: Context): View {
    val pad = (16 * context.resources.displayMetrics.density).toInt()
    val log = TextView(context).apply {
      text = StartupLog.text()
      textSize = 11f
      setTextColor(Color.parseColor("#8B949E"))
    }
    val copy = Button(context).apply {
      text = "Copy log"
      setOnClickListener {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("vela-startup-log", StartupLog.text()))
        text = "Copied"
      }
    }
    return LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      setBackgroundColor(Color.parseColor("#0B1220"))
      setPadding(pad, pad, pad, pad)
      addView(
        TextView(context).apply {
          text = "Vela did not start"
          textSize = 20f
          setTextColor(Color.WHITE)
          gravity = Gravity.START
        }
      )
      addView(
        ScrollView(context).apply {
          addView(log)
        },
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
      )
      addView(copy)
    }
  }
}
