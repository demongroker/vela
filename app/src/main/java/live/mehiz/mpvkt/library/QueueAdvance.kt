package live.mehiz.mpvkt.library

/**
 * Advancing the queue at the end of a file.
 *
 * The player's idea of "the current file" can be a different string from the one
 * the library stored (a resolved file descriptor, a title, a re-scanned path), so
 * the current item is located by key, then by uri/path/name before giving up.
 */
object QueueAdvance {

  /** Highest number of failed opens to skip past before giving up. */
  const val MAX_SKIPS = 3

  fun indexOfCurrent(items: List<QueueItem>, key: String, uri: String, path: String, name: String): Int {
    val byKey = items.indexOfFirst { it.fileKey == key }
    if (byKey >= 0) return byKey
    val byUri = items.indexOfFirst { it.uri == uri }
    if (byUri >= 0) return byUri
    val byPath = items.indexOfFirst { it.path == path && path.isNotBlank() }
    if (byPath >= 0) return byPath
    return items.indexOfFirst { it.name == name && name.isNotBlank() }
  }

  /**
   * The next item to play after [currentKey] ended, skipping anything that already
   * failed to open. Returns null when the queue is missing or exhausted.
   */
  fun nextAfterEnd(
    queue: PlaybackQueue?,
    currentKey: String,
    currentUri: String,
    currentPath: String,
    currentName: String,
    failedKeys: Set<String>,
    loop: Boolean,
    currentIndex: Int = -1,
  ): QueueItem? {
    if (queue == null) return null
    val order = QueueLogic.ordered(queue)
    if (order.isEmpty()) return null
    if (failedKeys.size >= MAX_SKIPS) return null
    // A tracked position beats string matching: the player's idea of the current file
    // (a descriptor path, a title, a re-scanned key) drifts from the library's, and a
    // failed match used to hand the file already on screen back — "Next" then restarted
    // the video. The session records the index when it opens a queue item.
    val index = if (currentIndex in order.indices) {
      currentIndex
    } else {
      indexOfCurrent(order, currentKey, currentUri, currentPath, currentName)
    }
    val tail = if (index >= 0) {
      // Known position: everything after it, wrapping only when looping. The wrap also
      // drops the file already playing, so a one-item folder has nothing next.
      order.drop(index + 1).ifEmpty {
        if (loop) {
          order.filterNot { isPlaying(it, currentKey, currentUri, currentPath, currentName) }
        } else {
          emptyList()
        }
      }
    } else {
      // The player could not identify the file it is playing. Starting at index 0
      // used to hand back the file that was already on screen, which is why "next"
      // restarted the current video. Skip anything that matches what is playing now.
      // Nothing is "next" when the only entry is the file already playing.
      order.filterNot { isPlaying(it, currentKey, currentUri, currentPath, currentName) }
    }
    return tail.firstOrNull { it.fileKey !in failedKeys }
  }

  /** Does [item] describe the file currently on screen, by any of the loose keys? */
  private fun isPlaying(item: QueueItem, key: String, uri: String, path: String, name: String): Boolean =
    (key.isNotBlank() && item.fileKey == key) ||
      (uri.isNotBlank() && item.uri == uri) ||
      (path.isNotBlank() && item.path == path) ||
      (name.isNotBlank() && item.name == name)

  /**
   * The item before [currentKey], so the Previous button can mirror Next. Returns
   * null at the top of the folder unless [loop] is on, in which case it wraps.
   */
  fun previous(
    queue: PlaybackQueue?,
    currentKey: String,
    currentUri: String,
    currentPath: String,
    currentName: String,
    loop: Boolean,
    currentIndex: Int = -1,
  ): QueueItem? {
    if (queue == null) return null
    val order = QueueLogic.ordered(queue)
    if (order.isEmpty()) return null
    val index = if (currentIndex in order.indices) {
      currentIndex
    } else {
      indexOfCurrent(order, currentKey, currentUri, currentPath, currentName)
    }
    val target = when {
      index < 0 -> null
      index == 0 -> if (loop) order.last() else null
      else -> order[index - 1]
    }
    // A one-item folder looping back to itself is a restart, not a step back.
    return target?.takeUnless { isPlaying(it, currentKey, currentUri, currentPath, currentName) }
  }

  fun hasPrevious(
    queue: PlaybackQueue?,
    currentKey: String,
    currentUri: String,
    currentPath: String,
    currentName: String,
    loop: Boolean,
    currentIndex: Int = -1,
  ): Boolean = previous(
    queue, currentKey, currentUri, currentPath, currentName, loop, currentIndex,
  ) != null

  /** Builds a queue from a folder listing when the player was started without one. */
  fun queueFromFolder(
    videos: List<LibraryVideo>,
    folder: String,
    shuffled: Boolean,
    seed: Long,
  ): PlaybackQueue? =
    if (videos.isEmpty()) null else QueueLogic.queueFor(videos, folder, shuffled, seed)

  /** The folder the current file lives in, matched by path, uri, name or file key. */
  fun folderOf(
    videos: List<LibraryVideo>,
    currentKey: String,
    currentUri: String,
    currentPath: String,
    currentName: String,
  ): String? {
    val match = videos.firstOrNull { it.fileKey == currentKey }
      ?: videos.firstOrNull { it.uri == currentUri }
      ?: videos.firstOrNull { it.path == currentPath && currentPath.isNotBlank() }
      ?: videos.firstOrNull { it.name == currentName && currentName.isNotBlank() }
    return match?.folder
  }
}
