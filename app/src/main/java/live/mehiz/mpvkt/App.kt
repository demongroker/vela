package live.mehiz.mpvkt

import android.app.Application
import live.mehiz.mpvkt.di.AppModule
import live.mehiz.mpvkt.di.DatabaseModule
import live.mehiz.mpvkt.di.FileManagerModule
import live.mehiz.mpvkt.di.LibraryModule
import live.mehiz.mpvkt.di.PreferencesModule
import live.mehiz.mpvkt.di.ViewModelModule
import live.mehiz.mpvkt.presentation.crash.CrashActivity
import live.mehiz.mpvkt.presentation.crash.GlobalExceptionHandler
import live.mehiz.mpvkt.presentation.startup.StartupLog
import live.mehiz.mpvkt.presentation.startup.StartupWatchdog
import org.koin.android.ext.koin.androidContext
import org.koin.androix.startup.KoinStartup
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinConfiguration

@OptIn(KoinExperimentalAPI::class)
class App : Application(), KoinStartup {
  override fun onCreate() {
    super.onCreate()
    try {
      StartupLog.attach(applicationContext)
      StartupLog.step("App onCreate start")
      Thread.setDefaultUncaughtExceptionHandler(GlobalExceptionHandler(applicationContext, CrashActivity::class.java))
      StartupLog.step("App onCreate end")
    } catch (t: Throwable) {
      // Application init must never kill the process silently; the activity's fallback reads this.
      StartupLog.fault("App onCreate threw: ${StartupWatchdog.describe(t)}")
    }
  }

  override fun onKoinStartup() = koinConfiguration {
    androidContext(this@App)
    modules(
      AppModule,
      PreferencesModule,
      DatabaseModule,
      FileManagerModule,
      LibraryModule,
      ViewModelModule,
    )
  }
}
