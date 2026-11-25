package live.mehiz.mpvkt

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import live.mehiz.mpvkt.presentation.startup.CrashWriter
import live.mehiz.mpvkt.presentation.startup.PlainCrashActivity
import live.mehiz.mpvkt.presentation.startup.StartupLog
import live.mehiz.mpvkt.presentation.startup.StartupWatchdog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Vela039Test {
  private val ctx: Context get() = RuntimeEnvironment.getApplication()

  @Test
  fun crashWriterPersistsFullReportAndBreadcrumbs() {
    StartupLog.attach(ctx)
    CrashWriter.write(ctx, IllegalStateException("VELA_TEST_CRASH"))
    assertTrue(CrashWriter.hasCrash(ctx))
    val report = CrashWriter.crashFile(ctx).readText()
    assertTrue(report.contains("VELA_TEST_CRASH"))
    assertTrue(report.contains("App version:"))
    assertTrue(report.contains("Device model:"))
    assertTrue(report.contains("Android version:"))
    StartupLog.step("DI init")
    assertEquals("DI init", StartupLog.lastStep())
    assertEquals("VELA_BLANK_SCREEN: last stage = DI init", StartupWatchdog.blankScreenMessage("DI init"))
  }

  @Test
  fun plainCrashActivityShowsCrashAndTrace() {
    CrashWriter.write(ctx, IllegalStateException("PLAIN_SCREEN_CRASH"))
    StartupLog.attach(ctx)
    StartupLog.step("MainActivity onCreate")
    val activity = Robolectric.buildActivity(PlainCrashActivity::class.java).setup().get()
    val texts = StringBuilder()
    fun collect(v: View) {
      if (v is TextView) texts.append(v.text).append('\n')
      if (v is ViewGroup) for (i in 0 until v.childCount) collect(v.getChildAt(i))
    }
    collect(activity.window.decorView)
    assertTrue(texts.toString().contains("PLAIN_SCREEN_CRASH"))
    assertTrue(texts.toString().contains("MainActivity onCreate"))
    assertTrue(texts.toString().contains("Crash test"))
  }
}
