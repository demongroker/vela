package live.mehiz.mpvkt.preferences

import live.mehiz.mpvkt.BuildConfig
import live.mehiz.mpvkt.preferences.preference.PreferenceStore

class AdvancedPreferences(preferenceStore: PreferenceStore) {
  val mpvConfStorageUri = preferenceStore.getString("mpv_conf_storage_location_uri")

  /** Separate tree for input.conf; blank falls back to "filesDir only". */
  val inputConfStorageUri = preferenceStore.getString("input_conf_storage_location_uri")
  val mpvConf = preferenceStore.getString("mpv.conf")
  val inputConf = preferenceStore.getString("input.conf")

  val verboseLogging = preferenceStore.getBoolean("verbose_logging", BuildConfig.BUILD_TYPE != "release")

  val enabledStatisticsPage = preferenceStore.getInt("enabled_stats_page", 0)

  /** Update tag the owner dismissed, so the banner stays gone for that version. */
  val dismissedUpdateTag = preferenceStore.getString("update_dismissed_tag")
}
