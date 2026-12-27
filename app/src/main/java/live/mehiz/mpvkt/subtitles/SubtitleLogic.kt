package live.mehiz.mpvkt.subtitles

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Pure subtitle-search decisions — no Android, no network — so the parts that
 * decide *what to ask for*, *which reply to trust* and *how an HTTP status maps
 * to a shared error* can be unit tested.
 */
object SubtitleLogic {
  const val PROVIDER_LEGACY = "opensubtitles-legacy"
  const val PROVIDER_COM = "opensubtitles-com"

  private const val MAX_TITLE_WORDS = 8
  private const val MAX_RESULTS = 30
  private const val SRT = "srt"
  private const val UNKNOWN_LANGUAGE = "und"
  private const val FALLBACK_NAME = "subtitle.srt"
  private const val HTTP_UNAUTHORIZED = 401
  private const val HTTP_FORBIDDEN = 403
  private const val HTTP_TOO_MANY = 429
  private const val HTTP_SERVER_ERROR = 500

  private val VIDEO_EXTENSION =
    Regex("""\.(mkv|mp4|m4v|avi|mov|webm|ts|m2ts|flv|wmv|mpg|mpeg|iso|strm)$""", RegexOption.IGNORE_CASE)
  private val SEPARATORS = Regex("""[._]+""")
  private val RELEASE_GROUP = Regex("""\[[^\]]*]""")

  /** "Movie (2019).mkv" keeps its year inside brackets unless they come off too. */
  private val BRACKETS = Regex("""[(){}]""")
  private val WHITESPACE = Regex("""\s+""")
  private val CUE = Regex("""\d{1,2}:\d{2}:\d{2}[,.]\d{1,3}\s*-->""")

  /** S01E01, s1e1, S01.E01, S01_E01. */
  private val EPISODE_MARKER = Regex("""[Ss](\d{1,2})[ ._-]?[Ee](\d{1,4})""")

  /** Season 1 Episode 5, Season.1.Ep.5. */
  private val EPISODE_WORDS =
    Regex("""[Ss]eason[ ._-]?(\d{1,2})[ ._-]*(?:[Ee]pisode|[Ee]p)[ ._-]?(\d{1,3})""", RegexOption.IGNORE_CASE)

  /** 1x05 — common in scene names and invisible to the marker regex above. */
  private val EPISODE_CROSS = Regex("""(?<![\dx])(\d{1,2})x(\d{2,3})(?![\dx])""")

  /** A four-digit year, never part of a longer number. */
  private val YEAR = Regex("""(?<!\d)(19\d{2}|20\d{2})(?!\d)""")

  /** Words that carry no film identity, so they never count as a match on their own. */
  private val STOPWORDS = setOf(
    "the", "a", "an", "of", "and", "or", "to", "in", "on", "for", "with", "at", "by",
    "de", "la", "le", "el", "der", "die", "das",
  )

  /** A SAF document id, which names nothing: 1000000123. */
  private val DOCUMENT_ID = Regex("""\d{7,}""")

  private val RESOLUTION = Regex("""\d{3,4}[pi]""")
  private val BIT_DEPTH = Regex("""\d{1,2}bit""")
  private val CODEC = Regex("""(?:x|h)\.?26[45]""")
  private val AUDIO = Regex("""(?:ddp?|dts|ac3|eac3|aac|truehd|atmos|flac|opus|mp3)[ .-]?\d?(?:[ .]\d)?""")

  /**
   * Release tags that never help a subtitle search and only narrow it to nothing.
   * Keep this list strictly about *how a file was encoded*: a word that can be
   * part of a real title must never appear here.
   */
  private val QUALITY_TOKENS = setOf(
    "1080p", "720p", "2160p", "480p", "576p", "4k", "uhd", "x264", "x265", "h264", "h265", "hevc", "avc",
    "bluray", "blu-ray", "brrip", "bdrip", "webrip", "web-dl", "webdl", "hdtv", "hdrip", "dvdrip", "remux",
    "aac", "ac3", "eac3", "dts", "ddp", "dd", "truehd", "atmos", "flac", "opus", "hdr", "hdr10", "dv",
    "sdr", "10bit", "8bit", "proper", "repack", "extended", "internal", "uncut", "remastered", "multi",
    "dual", "dubbed", "subbed", "subs", "yts", "yify", "rarbg",
  )

  private val LANGUAGES = mapOf(
    "eng" to "English",
    "en" to "English",
    "ind" to "Indonesian",
    "may" to "Malay",
    "msa" to "Malay",
    "zho" to "Chinese",
    "chi" to "Chinese",
    "jpn" to "Japanese",
    "kor" to "Korean",
    "tha" to "Thai",
    "vie" to "Vietnamese",
    "tgl" to "Tagalog",
    "fil" to "Filipino",
    "mya" to "Burmese",
    "ara" to "Arabic",
    "spa" to "Spanish",
    "fre" to "French",
    "ger" to "German",
    "rus" to "Russian",
    "por" to "Portuguese",
  )

  /** What to ask a provider for: the title alone, plus the exact episode and year when they are known. */
  data class MediaQuery(
    val title: String,
    val year: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
  ) {
    /** Empty for a film, `S03E02` for an episode. */
    val marker: String
      get() {
        val seasonNumber = season
        val episodeNumber = episode
        if (seasonNumber == null || episodeNumber == null) return ""
        return "S%02dE%02d".format(seasonNumber, episodeNumber)
      }

    val isEpisode: Boolean
      get() = marker.isNotEmpty()
  }

  /** "Game.of.Thrones.S01E01.1080p.mkv" -> "Game of Thrones S01E01 1080p". */
  fun cleanName(raw: String): String =
    raw.replace(VIDEO_EXTENSION, "")
      .replace(SEPARATORS, " ")
      .replace(RELEASE_GROUP, " ")
      .replace(BRACKETS, " ")
      .replace(WHITESPACE, " ")
      .trim()

  /** True when a token describes the encode rather than the film or the episode. */
  internal fun isReleaseTag(token: String): Boolean {
    val lower = token.lowercase().trim('-', '_', '.', ' ')
    // "x264-SPARKS", "DDP5.1-Atmos": the release group rides along on the tag.
    val head = lower.substringBefore('-')
    val known = lower in QUALITY_TOKENS ||
      RESOLUTION.matches(lower) || BIT_DEPTH.matches(lower) || CODEC.matches(lower) ||
      AUDIO.containsMatchIn(lower)
    val suffixed = head != lower && head.isNotEmpty() &&
      (head in QUALITY_TOKENS || RESOLUTION.matches(head) || CODEC.matches(head))
    return lower.isNotEmpty() && (known || suffixed)
  }

  private fun tokensOf(cleaned: String): List<String> = cleaned.split(' ').filter { it.isNotBlank() }

  /** Index of the title's last year token. The first year-looking token may be part of the title. */
  private fun yearIndexOf(tokens: List<String>): Int? =
    tokens.indices.lastOrNull { YEAR.matches(tokens[it]) }?.takeIf { it > 0 }

  private fun episodeIndexOf(tokens: List<String>): Int? =
    tokens.indices.firstOrNull { index ->
      val token = tokens[index]
      EPISODE_MARKER.matches(token) || EPISODE_CROSS.matches(token) || EPISODE_WORDS.containsMatchIn(token)
    }

  /** The title without its year, episode marker or release tags: "Dune Part Two". */
  fun titleOf(cleaned: String): String {
    val tokens = tokensOf(cleaned)
    if (tokens.isEmpty()) return ""
    val stopAt = listOfNotNull(yearIndexOf(tokens), episodeIndexOf(tokens)).minOrNull() ?: tokens.size
    return tokens.take(stopAt)
      .takeWhile { !isReleaseTag(it) }
      .take(MAX_TITLE_WORDS)
      .joinToString(" ")
      .trim()
  }

  /** The release year from the last year token: "2001.A.Space.Odyssey.1968" is 1968, not 2001. */
  fun yearOf(cleaned: String): String? =
    tokensOf(cleaned).lastOrNull { YEAR.matches(it) }?.let { YEAR.find(it)?.value }

  /** Season/episode for every notation that shows up in real file names. */
  fun episodeOf(cleaned: String): Pair<Int, Int>? {
    val match = listOf(EPISODE_WORDS, EPISODE_MARKER, EPISODE_CROSS)
      .firstNotNullOfOrNull { it.find(cleaned) } ?: return null
    return match.groupValues[1].toInt() to match.groupValues[2].toInt()
  }

  /**
   * What to search for, or null when the name carries nothing to search for. A
   * bare document id (a SAF file opened by content URI) searches for digits, every
   * hit then scores zero, and the most-downloaded subtitles on the site end up
   * looking like a match — refusing is the honest answer.
   */
  fun plan(mediaTitle: String): MediaQuery? {
    val cleaned = cleanName(mediaTitle)
    val title = if (cleaned.isBlank() || DOCUMENT_ID.matches(cleaned)) "" else titleOf(cleaned)
    if (title.isBlank()) return null
    val (season, episode) = episodeOf(cleaned) ?: (null to null)
    return MediaQuery(
      title = title,
      year = yearOf(cleaned).takeIf { season == null },
      season = season,
      episode = episode,
    )
  }

  /**
   * Queries to try in order, narrowest first: the episode marker, then the year,
   * then the title alone. Never the raw release name — quality tags and group
   * suffixes are exactly what makes a provider answer with nothing.
   */
  fun queries(mediaTitle: String): List<String> {
    val plan = plan(mediaTitle) ?: return emptyList()
    val candidates = buildList {
      if (plan.isEpisode) add("${plan.title} ${plan.marker}")
      plan.year?.let { add("${plan.title} $it") }
      add(plan.title)
    }
    return candidates.map { it.trim() }.filter { it.isNotBlank() }.distinct()
  }

  /** The single loosest query: title plus episode marker, or just the title. */
  fun fallbackQuery(cleaned: String): String {
    val title = titleOf(cleaned)
    val (season, episode) = episodeOf(cleaned) ?: (null to null)
    return if (season != null && episode != null) "$title S%02dE%02d".format(season, episode) else title
  }

  /**
   * What the running file is, taken from its name: the film title without release
   * noise, the year when the name carries one, and the movie hash when we have it.
   */
  fun identityFor(mediaTitle: String, hash: String? = null): SubtitleIdentity? {
    val plan = plan(mediaTitle) ?: return null
    return SubtitleIdentity(title = plan.title, year = plan.year?.toIntOrNull(), hash = hash)
  }

  /** Meaningful words of a name: no quality tags, no release groups, no year, no stopwords. */
  fun titleTokens(value: String): List<String> =
    cleanName(value).lowercase().split(' ')
      .filter { it.isNotBlank() && it !in QUALITY_TOKENS && !it.all(Char::isDigit) && it !in STOPWORDS }

  /**
   * Whether a hit may belong to [identity]: null when the provider said nothing,
   * true when it matches, false when it provably does not. A false is what keeps a
   * 2015 TV episode out of a 2003 film's results.
   */
  fun belongsTo(hit: SubtitleHit, identity: SubtitleIdentity): Boolean? {
    val hashMatch = identity.hash != null && hit.matchedBy == "moviehash"
    val hitYear = hit.movieYear ?: hit.year?.toIntOrNull()
    val yearConflict = hitYear != null && identity.year != null && kotlin.math.abs(hitYear - identity.year) > 1
    val wanted = titleTokens(identity.title).toSet()
    val claimed = titleTokens(hit.movieName ?: "").toSet() + titleTokens(hit.fileName).toSet()
    return when {
      hashMatch -> true
      yearConflict -> false
      wanted.isEmpty() || claimed.isEmpty() -> null
      else -> wanted.any { it in claimed }
    }
  }

  /** How many identity words the hit's own film name shares — higher is a closer film. */
  fun identityOverlap(hit: SubtitleHit, identity: SubtitleIdentity): Int {
    val wanted = titleTokens(identity.title).toSet()
    val claimed = titleTokens(hit.movieName ?: "").toSet()
    return wanted.count { it in claimed }
  }

  /** Title-first queries: "memories of murder 2003", then the bare title. */
  fun identityQueries(identity: SubtitleIdentity): List<String> =
    listOfNotNull(
      listOfNotNull(identity.title, identity.year?.toString()).joinToString(" "),
      identity.title,
    ).filter { it.isNotBlank() }.distinct()

  /**
   * One place that decides what HTTP means, so both providers report the same
   * [ProviderError] for the same situation.
   */
  fun errorFor(status: Int): ProviderError = when {
    status == HTTP_UNAUTHORIZED || status == HTTP_FORBIDDEN -> ProviderError.KeyMissing
    status == HTTP_TOO_MANY -> ProviderError.RateLimited
    else -> ProviderError.ProviderUnavailable
  }

  fun isSuccess(status: Int): Boolean = status in 200..299

  fun isServerFailure(status: Int): Boolean = status >= HTTP_SERVER_ERROR

  /** Keyless endpoint: a plain JSON array of results. */
  fun parseHits(body: String): List<SubtitleHit> {
    val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonArray ?: return emptyList()
    return root.mapNotNull { (it as? JsonObject)?.toLegacyHit() }
  }

  /** OpenSubtitles.com: `data[].attributes`, with the file id under `files[0].file_id`. */
  fun parseComHits(body: String): List<SubtitleHit> {
    val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return emptyList()
    val data = root["data"] as? JsonArray ?: return emptyList()
    return data.mapNotNull { entry ->
      val attributes = (entry as? JsonObject)?.get("attributes") as? JsonObject ?: return@mapNotNull null
      val fileId = ((attributes["files"] as? JsonArray)?.firstOrNull() as? JsonObject)
        ?.get("file_id")?.let { (it as? JsonPrimitive)?.contentOrNull }
      if (fileId.isNullOrBlank()) return@mapNotNull null
      val details = attributes["feature_details"] as? JsonObject
      SubtitleHit(
        id = fileId,
        fileName = attributes.text("release")
          ?: details?.text("movie_name")
          ?: attributes.text("url")
          ?: FALLBACK_NAME,
        language = attributes.text("language") ?: UNKNOWN_LANGUAGE,
        format = attributes.text("format") ?: SRT,
        downloads = attributes.int("download_count"),
        rating = attributes.double("ratings"),
        providerId = PROVIDER_COM,
        downloadRef = fileId,
        year = details?.text("year"),
        movieName = details?.text("movie_name"),
        movieYear = details?.int("year")?.takeIf { it > 0 },
        matchedBy = attributes.text("moviehash_match")?.let { if (it == "true") "moviehash" else null },
      )
    }
  }

  /** Where the provider's answer says "slow down" in words rather than a 429. */
  fun looksRateLimited(body: String): Boolean {
    val lower = body.lowercase()
    return lower.contains("rate limit") || lower.contains("too many requests") ||
      lower.contains("quota") && lower.contains("exceed")
  }

  /** How many meaningful query words a hit's name shares. 0 when the query has none. */
  fun relevance(hitFileName: String, query: String): Int {
    val queryTokens = cleanName(query).lowercase().split(' ')
      .filter { token ->
        token.isNotBlank() && token.lowercase() !in QUALITY_TOKENS && !token.all(Char::isDigit)
      }
      .toSet()
    if (queryTokens.isEmpty()) return 0
    val hitTokens = cleanName(hitFileName).lowercase().split(' ')
      .filter { it.isNotBlank() && it.lowercase() !in QUALITY_TOKENS }
      .toSet()
    return queryTokens.count { it in hitTokens }
  }

  /**
   * Best first: an exact movie hash, then hits that name this film, then the year
   * that was searched for (remakes share a title, never a year), then name relevance,
   * then real .srt files, rating and popularity. Hits that provably belong to another
   * film are dropped — that is the wrong-movie fix.
   */
  fun rank(
    hits: List<SubtitleHit>,
    query: String = "",
    year: String? = null,
    identity: SubtitleIdentity? = null,
  ): List<SubtitleHit> {
    val kept = if (identity == null) hits else hits.filter { belongsTo(it, identity) != false }
    return kept.sortedWith(
      compareByDescending<SubtitleHit> { it.matchedBy == "moviehash" }
        .thenByDescending { if (identity == null) 0 else identityOverlap(it, identity) }
        .thenByDescending { relevance(it.fileName, query) }
        .thenByDescending { year != null && (it.year == year || it.movieYear?.toString() == year) }
        .thenByDescending { it.format.equals(SRT, ignoreCase = true) }
        .thenByDescending { it.rating }
        .thenByDescending { it.downloads }
        .thenBy { it.fileName.lowercase() },
    ).take(MAX_RESULTS)
  }

  /** A downloaded file is only usable when it actually contains subtitle cues. */
  fun looksLikeSubtitle(body: String): Boolean = CUE.containsMatchIn(body)

  fun languageLabel(code: String): String =
    LANGUAGES[code.lowercase()] ?: code.uppercase()

  private fun JsonObject.toLegacyHit(): SubtitleHit? {
    val url = text("SubDownloadLink") ?: return null
    return SubtitleHit(
      id = text("IDSubtitleFile") ?: text("IDSubtitle") ?: url,
      fileName = text("SubFileName") ?: FALLBACK_NAME,
      language = text("SubLanguageID") ?: UNKNOWN_LANGUAGE,
      format = text("SubFormat") ?: UNKNOWN_LANGUAGE,
      downloads = text("SubDownloadsCnt")?.toIntOrNull() ?: 0,
      rating = text("SubRating")?.toDoubleOrNull() ?: 0.0,
      providerId = PROVIDER_LEGACY,
      downloadRef = url,
      year = text("MovieYear"),
      movieName = text("MovieName"),
      movieYear = text("MovieYear")?.toIntOrNull(),
      matchedBy = text("MatchedBy"),
    )
  }

  private fun JsonObject.text(key: String): String? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

  private fun JsonObject.int(key: String): Int =
    (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() } ?: 0

  private fun JsonObject.double(key: String): Double =
    (this[key] as? JsonPrimitive)?.let {
      it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() ?: if (it.booleanOrNull == true) 1.0 else null
    } ?: 0.0
}
