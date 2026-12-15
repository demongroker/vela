package live.mehiz.mpvkt.smb

/**
 * Share-relative path arithmetic, kept free of Android and smbj so it can be unit tested.
 *
 * The share root is the empty string; every path is forward-slashed with no leading or
 * trailing slash, so the same value works for `DiskShare.list()` and the UI title.
 */
object SmbPath {
  const val ROOT = ""

  /** Normalise a path: forward slashes, no empty segments, no `.` segments. */
  fun normalize(path: String): String =
    path.split('/', '\\')
      .filter { it.isNotEmpty() && it != "." }
      .joinToString("/")

  fun child(parent: String, name: String): String {
    val cleanParent = normalize(parent)
    val cleanName = normalize(name)
    return if (cleanParent.isEmpty()) cleanName else "$cleanParent/$cleanName"
  }

  fun parent(path: String): String {
    val clean = normalize(path)
    val idx = clean.lastIndexOf('/')
    return if (idx < 0) ROOT else clean.substring(0, idx)
  }

  fun name(path: String): String = normalize(path).substringAfterLast('/')

  fun isVideo(name: String, extensions: Collection<String>): Boolean =
    name.substringAfterLast('.', "").lowercase() in extensions
}
