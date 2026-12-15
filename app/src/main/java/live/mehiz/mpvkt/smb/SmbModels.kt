package live.mehiz.mpvkt.smb

import java.io.File

/** One entry in an SMB share folder, as the browser shows it. */
data class SmbEntry(
  val name: String,
  val isDirectory: Boolean,
  val sizeBytes: Long,
) {
  companion object {
    /** Folders first, then files, both alphabetical and case-insensitive. */
    val ORDER: Comparator<SmbEntry> =
      compareBy<SmbEntry> { !it.isDirectory }.thenBy { it.name.lowercase() }
  }
}

/** Server settings for one share. The password lives in SecureSecrets, never here. */
data class SmbSettings(
  val host: String = "",
  val share: String = "",
  val username: String = "",
) {
  val isConfigured: Boolean get() = host.isNotBlank() && share.isNotBlank()
}

/** Where a downloaded SMB file is cached before playback. */
object SmbCache {
  fun fileFor(cacheDir: File, name: String): File = File(File(cacheDir, "smb"), name)
}
