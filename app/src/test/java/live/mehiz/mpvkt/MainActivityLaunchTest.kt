package live.mehiz.mpvkt

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityLaunchTest {
  private fun countViews(view: View): Int =
    if (view is ViewGroup) (0 until view.childCount).sumOf { countViews(view.getChildAt(it)) } + 1 else 1

  @Test
  fun mainActivityAlwaysDrawsANonEmptyViewTree() {
    val app = RuntimeEnvironment.getApplication()
    val intent = Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_FORCE_FALLBACK, true)
    val activity = Robolectric.buildActivity(MainActivity::class.java, intent).create().get()
    val root = activity.window.decorView
    assertTrue("activity view tree must never be empty", countViews(root) > 0)
  }
}
