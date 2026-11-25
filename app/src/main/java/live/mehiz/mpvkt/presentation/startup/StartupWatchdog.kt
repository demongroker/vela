package live.mehiz.mpvkt.presentation.startup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.app.Activity
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import live.mehiz.mpvkt.MainActivity

/**
 * The two safety nets around a startup that produces no crash and no picture:
 *
 *  - after 5 s without a first frame, a **Vela** notification ("Still starting…") so the owner
 *    knows the app is alive but stuck, with the log one tap away;
 *  - after 8 s, a plain Android [View] screen replaces the Compose tree: last exception, the
 *    startup log tail, and a **Copy log** button. No Compose involved, so it renders even if
 *    composition itself is what broke.
 */
object StartupWatchdog {

  const val CHANNEL_ID = "vela_startup"
  const val CHANNEL_NAME = "Vela"
  private const val NOTIFICATION_ID = 4711
  private val timer = Executors.newSingleThreadScheduledExecutor { r ->
    Thread(r, "vela-startup-watch").apply { isDaemon = true }
  }

  /** A first frame later than this posts the "still starting" notification. */
  const val SLOW_AFTER_MS = 5_000L

  /** A first frame later than this swaps in the fallback screen. */
  const val FALLBACK_AFTER_MS = 8_000L

  /** Pure text for the fallback screen; kept free of Android types so it is unit-testable. */
  fun describe(t: Throwable?): String =
    t?.let { "${it.javaClass.name}: ${it.message}" } ?: "no exception recorded"

  fun notifySlow(context: Context) {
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
          .setContentText("First frame has not drawn yet — tap to open and see the log.")
          .setAutoCancel(true)
          .setContentIntent(tap)
          .build(),
      )
    }
  }

  /**
   * The timer must NOT live on the main dispatcher: if composition blocks that thread, the
   * coroutine delay never fires and the blank screen survives. Schedule off-main, then post
   * the fallback onto the UI thread so it can actually draw.
   */
  fun scheduleFallback(context: Context, onFallback: () -> Unit) {
    val app = context.applicationContext
    timer.schedule({
      Handler(Looper.getMainLooper()).post {
        StartupLog.fault("no first frame within ${FALLBACK_AFTER_MS / 1000}s")
        runCatching { notifySlow(app) }
      }
    }, SLOW_AFTER_MS, TimeUnit.MILLISECONDS)
    timer.schedule({
      Handler(Looper.getMainLooper()).post { runCatching(onFallback) }
    }, FALLBACK_AFTER_MS, TimeUnit.MILLISECONDS)
  }

  /**
   * Built entirely with framework widgets on purpose: if the Compose runtime is what failed,
   * this still shows the evidence.
   */
  fun fallbackView(context: Context): View {
    val density = context.resources.displayMetrics.density
    val pad = (16 * density).toInt()

    val root = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      setBackgroundColor(Color.parseColor("#0B1220"))
      setPadding(pad, pad, pad, pad)
    }

    val title = TextView(context).apply {
      text = "Vela did not start"
      textSize = 20f
      setTextColor(Color.WHITE)
      gravity = Gravity.START
    }
    val reason = TextView(context).apply {
      text = StartupLog.lastError ?: "The first frame never drew within ${FALLBACK_AFTER_MS / 1000} seconds."
      textSize = 14f
      setTextColor(Color.parseColor("#E6EDF3"))
      setPadding(0, pad, 0, pad)
    }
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

    root.addView(title)
    root.addView(reason)
    root.addView(ScrollView(context).apply { addView(log) }, LinearLayout.LayoutParams(
      LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f,
    ))
    val retry = Button(context).apply {
      text = "Retry"
      setOnClickListener {
        val intent = Intent(context, MainActivity::class.java).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(intent)
        if (context is Activity) runCatching<Unit> { context.finish() }
      }
    }

    root.addView(retry)
    root.addView(copy)
    return root
  }
}
