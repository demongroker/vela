package live.mehiz.mpvkt.presentation.startup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** VELA-036: the fallback line must name the failure, or say so when nothing was recorded. */
class StartupFallbackTest {

  @Test
  fun describeFormatsTheException() {
    val t = IllegalStateException("boom")
    assertEquals("java.lang.IllegalStateException: boom", StartupWatchdog.describe(t))
  }

  @Test
  fun describeNeverBlankWhenNothingWasRecorded() {
    assertTrue(StartupWatchdog.describe(null).isNotBlank())
  }
}
