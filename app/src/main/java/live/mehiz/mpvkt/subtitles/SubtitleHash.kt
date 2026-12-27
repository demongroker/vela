package live.mehiz.mpvkt.subtitles

import java.io.File
import java.io.RandomAccessFile

/**
 * The OpenSubtitles movie hash: file size plus the 64-bit little-endian words of
 * the first and last 64 KiB. It identifies one exact release, which is the only
 * thing that proves a subtitle was timed for this file.
 */
object SubtitleHash {
  private const val CHUNK = 65_536
  private const val WORD = 8
  private const val MASK = 0xFFFFFFFFFFFFFFFFuL

  /** Hash of [path], or null when it is not a local file we can read. */
  fun of(path: String?): String? {
    val file = path?.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { local ->
      local.isFile && local.canRead() && local.length() >= CHUNK * 2L
    }
    return file?.let { local ->
      runCatching {
        RandomAccessFile(local, "r").use { raf ->
          var hash = local.length().toULong()
          val first = ByteArray(CHUNK).also { raf.readFully(it) }
          hash += sumWords(first)
          raf.seek(local.length() - CHUNK)
          val last = ByteArray(CHUNK).also { raf.readFully(it) }
          hash += sumWords(last)
          hash and MASK
        }.toString(16).padStart(16, '0')
      }.getOrNull()
    }
  }

  private fun sumWords(block: ByteArray): ULong {
    var total = 0uL
    var index = 0
    while (index + WORD <= block.size) {
      var word = 0uL
      for (offset in 0 until WORD) {
        word = word or ((block[index + offset].toUByte().toULong()) shl (8 * offset))
      }
      total += word
      index += WORD
    }
    return total
  }
}
