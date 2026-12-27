package live.mehiz.mpvkt.subtitles

/**
 * Errors every subtitle provider reports the same way, so the UI never has to
 * know which backend answered.
 */
enum class ProviderError {
  /** Network, DNS, timeout, HTTP 5xx, or an answer we could not parse. */
  ProviderUnavailable,

  /** The provider asked us to slow down (HTTP 429 or an exhausted quota). */
  RateLimited,

  /** The selected provider needs an API key (or account) that is missing or was rejected. */
  KeyMissing,
}

/**
 * What the player knows about the film that is running, used to reject subtitles
 * belonging to a different film. [hash] is the OpenSubtitles movie hash when the
 * file is local, which is the only identifier that proves an exact match.
 */
data class SubtitleIdentity(
  val title: String,
  val year: Int?,
  val hash: String?,
)

/** One subtitle file offered by a provider. */
data class SubtitleHit(
  val id: String,
  val fileName: String,
  val language: String,
  val format: String,
  val downloads: Int,
  val rating: Double,
  val providerId: String,
  /** Provider-specific handle: a download URL for the keyless endpoint, a file id for OpenSubtitles.com. */
  val downloadRef: String,
  /** Release year the provider reported, when it reports one. Used to tell remakes apart. */
  val year: String? = null,
  /** The film this subtitle belongs to, as stated by the provider — null when it does not say. */
  val movieName: String? = null,
  val movieYear: Int? = null,
  /** "moviehash" for a byte-exact match, "fulltext" for a word match. */
  val matchedBy: String? = null,
)

sealed interface SubtitleSearchResult {
  data class Found(val hits: List<SubtitleHit>) : SubtitleSearchResult
  data class Failure(val error: ProviderError) : SubtitleSearchResult
}

sealed interface SubtitleSaveResult {
  data class Saved(val file: java.io.File) : SubtitleSaveResult
  data class Failure(val error: ProviderError) : SubtitleSaveResult
}

sealed interface SubtitleFileResult {
  data class Text(val body: String) : SubtitleFileResult
  data class Failure(val error: ProviderError) : SubtitleFileResult
}

/** State of the in-player "download subtitles" sheet. */
sealed interface SubtitleSearchState {
  data class Idle(val query: String) : SubtitleSearchState

  data class Searching(val query: String) : SubtitleSearchState

  data class Results(val query: String, val hits: List<SubtitleHit>) : SubtitleSearchState

  /** The provider answered fine but had nothing for [query] — distinct from a failure. */
  data class NotFound(val query: String) : SubtitleSearchState

  /** [error] is a [ProviderError]; the sheet turns it into a sentence. */
  data class Failed(val query: String, val error: ProviderError) : SubtitleSearchState

  data class Downloading(val fileName: String) : SubtitleSearchState
}

/**
 * A subtitle backend. Adding a provider means implementing this — the player and
 * the sheet stay unchanged.
 */
interface SubtitleProvider {
  val id: String

  suspend fun search(
    query: String,
    language: String,
    identity: SubtitleIdentity? = null,
  ): SubtitleSearchResult

  suspend fun download(hit: SubtitleHit): SubtitleFileResult
}
