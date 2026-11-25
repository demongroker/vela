package live.mehiz.mpvkt.di

import androidx.room.Room
import live.mehiz.mpvkt.database.Migrations
import live.mehiz.mpvkt.database.MpvKtDatabase
import live.mehiz.mpvkt.database.repository.CustomButtonRepositoryImpl
import live.mehiz.mpvkt.database.repository.PlaybackStateRepositoryImpl
import live.mehiz.mpvkt.database.repository.ResumeRepositoryImpl
import live.mehiz.mpvkt.domain.custombuttons.repository.CustomButtonRepository
import live.mehiz.mpvkt.domain.playbackstate.repository.PlaybackStateRepository
import live.mehiz.mpvkt.domain.resume.repository.ResumeRepository
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.bind
import live.mehiz.mpvkt.presentation.startup.StartupLog
import org.koin.dsl.module

val DatabaseModule = module {
  single<MpvKtDatabase> {
    val db = Room
      .databaseBuilder(androidContext(), MpvKtDatabase::class.java, "mpvKt.db")
      .addMigrations(migrations = Migrations)
      .build()
    StartupLog.step("DB open")
    db
  }

  singleOf(::CustomButtonRepositoryImpl).bind(CustomButtonRepository::class)
  singleOf(::PlaybackStateRepositoryImpl).bind(PlaybackStateRepository::class)
  single { get<MpvKtDatabase>().resumeStateDao() }
  singleOf(::ResumeRepositoryImpl).bind(ResumeRepository::class)
}
