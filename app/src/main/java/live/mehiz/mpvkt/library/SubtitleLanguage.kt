package live.mehiz.mpvkt.library

import android.net.Uri

/** Default subtitle preference when the user has not configured one. */
const val DEFAULT_PREFERRED_SUBTITLES = "en,eng,english"

/**
 * Orders sidecar subtitles so the user's preferred language comes first.
 * Matches language tokens against the filename (".en.", ".eng.", "(English)").
 */
fun orderSubtitleUrisByLanguage(
  subtitleUris: List<Uri>,
  preferredLanguages: String,
): List<Uri> {
  if (subtitleUris.size <= 1) return subtitleUris
  val spec = preferredLanguages.ifBlank { DEFAULT_PREFERRED_SUBTITLES }
  val tokens = spec.split(',', ' ', ';')
    .map { it.trim().lowercase() }
    .filter { it.isNotBlank() }
  if (tokens.isEmpty()) return subtitleUris

  val ranked = mutableListOf<Uri>()
  for (token in tokens) {
    val regex = Regex("(?i)(?:^|[^a-z])${Regex.escape(token)}(?:[^a-z]|$)")
    for (uri in subtitleUris) {
      if (uri !in ranked && regex.containsMatchIn(uri.toString())) ranked += uri
    }
  }
  // Keep any remaining subtitles in their original order after the preferred ones.
  for (uri in subtitleUris) {
    if (uri !in ranked) ranked += uri
  }
  return ranked
}
