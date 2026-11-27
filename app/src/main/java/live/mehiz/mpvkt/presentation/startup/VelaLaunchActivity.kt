package live.mehiz.mpvkt.presentation.startup

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import live.mehiz.mpvkt.MainActivity

/** Launcher gate: a saved crash log wins over the normal Compose entry point. */
class VelaLaunchActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val target = if (CrashWriter.hasCrash(this)) PlainCrashActivity::class.java else MainActivity::class.java
    startActivity(
      Intent(this, target).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
      }
    )
    finish()
  }
}
