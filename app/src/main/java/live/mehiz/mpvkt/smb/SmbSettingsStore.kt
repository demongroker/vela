package live.mehiz.mpvkt.smb

import android.content.Context
import androidx.core.content.edit
import live.mehiz.mpvkt.security.SecureSecrets

/**
 * Persists the SMB server/share/username in plain preferences and the password in
 * [SecureSecrets] (Android Keystore ciphertext only). The password is never logged.
 */
object SmbSettingsStore {
  private const val PREFS = "vela_smb"
  private const val KEY_HOST = "host"
  private const val KEY_SHARE = "share"
  private const val KEY_USERNAME = "username"
  private const val KEY_PASSWORD = "smb_password"

  fun load(context: Context): SmbSettings {
    val prefs = prefs(context)
    return SmbSettings(
      host = prefs.getString(KEY_HOST, "") ?: "",
      share = prefs.getString(KEY_SHARE, "") ?: "",
      username = prefs.getString(KEY_USERNAME, "") ?: "",
    )
  }

  fun save(context: Context, settings: SmbSettings) {
    prefs(context).edit {
      putString(KEY_HOST, settings.host)
      putString(KEY_SHARE, settings.share)
      putString(KEY_USERNAME, settings.username)
    }
  }

  fun password(context: Context): String = SecureSecrets.get(context, KEY_PASSWORD) ?: ""

  fun savePassword(context: Context, password: String) {
    SecureSecrets.put(context, KEY_PASSWORD, password)
  }

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
