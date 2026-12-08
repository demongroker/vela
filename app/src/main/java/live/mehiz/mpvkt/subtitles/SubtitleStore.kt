package live.mehiz.mpvkt.subtitles

import android.content.Context
import java.io.File

/**
 * Where downloaded subtitles land.
 *
 * Preferred location: beside the playing video, named after the video file
 * (`<video>.<lang>.srt`) so Jellyfin and external players auto-match it. If the
 * video is not a local file or its folder is not writable, fall back to the
 * app's own files — never fail the download just because the sidecar write was
 * refused.
 */
object SubtitleStore {
  private const val DIR = "subtitles"
  private const val SRT_EXTENSION = "srt"
  private const val FALLBACK_BASENAME = "video"

  fun save(
    context: Context,
    body: String,
    mediaTitle: String,
    language: String,
    videoFile: File? = null,
  ): File? {
    // Sidecar next to the video.
    videoFile?.parentFile?.takeIf { it.isDirectory && it.canWrite() }?.let { dir ->
      val stem = videoFile.nameWithoutExtension.ifBlank { FALLBACK_BASENAME }
      val beside = File(dir, "$stem.$language.$SRT_EXTENSION")
      runCatching {
        beside.writeText(body)
        return beside
      }
    }
    // App-private fallback: next to the app's own files, never the media folder.
    val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, DIR)
    if (!dir.exists() && !dir.mkdirs()) return null
    val basename = SubtitleLogic.cleanName(mediaTitle).ifBlank { FALLBACK_BASENAME }
    val file = File(dir, "$basename.$language.$SRT_EXTENSION")
    return runCatching {
      file.writeText(body)
      file
    }.getOrNull()
  }
}
