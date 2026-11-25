package live.mehiz.mpvkt.presentation.startup

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Looper
import android.provider.MediaStore
import live.mehiz.mpvkt.BuildConfig
import java.io.File

object CrashWriter {
  const val CRASH_FILE = "crash-last.txt"
  private const val DOWNLOADS_NAME = "vela-crash.txt"

  fun crashFile(context: Context): File = File(context.filesDir, CRASH_FILE)

  fun hasCrash(context: Context): Boolean = runCatching { crashFile(context).exists() }.getOrDefault(false)

  fun write(context: Context, throwable: Throwable, note: String? = null) {
    val ctx = context.applicationContext
    val text = buildString {
      appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.GIT_SHA})")
      appendLine("Device model: ${Build.MODEL} (${Build.DEVICE}, ${Build.BRAND})")
      appendLine("Android version: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
      appendLine("Thread: ${Thread.currentThread().name}")
      if (!note.isNullOrBlank()) {
        appendLine("Note: $note")
        appendLine()
      }
      appendLine(throwable.stackTraceToString())
    }
    runCatching { crashFile(ctx).writeText(text) }
    StartupLog.fault("${throwable.javaClass.name}: ${throwable.message}")
    writeDownloads(ctx, text)
  }

  fun appendMainThreadDump(context: Context) {
    val ctx = context.applicationContext
    val dump = "\n\n--- MAIN THREAD STACK (no response within 5s) ---\n" +
      Looper.getMainLooper().thread.stackTrace.joinToString("\n") { "  at $it" }
    runCatching { crashFile(ctx).appendText(dump) }
    runCatching { writeDownloads(ctx, crashFile(ctx).readText()) }
  }

  fun clear(context: Context) {
    runCatching { crashFile(context).delete() }
  }

  private fun writeDownloads(context: Context, text: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      runCatching {
        val values = ContentValues().apply {
          put(MediaStore.Downloads.DISPLAY_NAME, DOWNLOADS_NAME)
          put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
          put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
        try {
          context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        } finally {
          values.clear()
          values.put(MediaStore.MediaColumns.IS_PENDING, 0)
          context.contentResolver.update(uri, values, null, null)
        }
      }
    } else {
      runCatching {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!dir.exists()) dir.mkdirs()
        File(dir, DOWNLOADS_NAME).writeText(text)
      }
    }
  }
}
