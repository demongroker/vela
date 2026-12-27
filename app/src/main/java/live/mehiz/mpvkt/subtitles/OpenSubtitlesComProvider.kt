package live.mehiz.mpvkt.subtitles

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URLEncoder

/**
 * Optional provider: the official OpenSubtitles.com REST API. It needs an API key
 * from the user's account (stored encrypted, never in source) and, for the actual
 * download, the account's username and password. Missing credentials are reported
 * as [ProviderError.KeyMissing] instead of failing obscurely.
 */
class OpenSubtitlesComProvider(
  private val apiKey: String?,
  private val username: String?,
  private val password: String?,
) : SubtitleProvider {
  override val id: String = SubtitleLogic.PROVIDER_COM

  @Volatile
  private var token: String? = null

  override suspend fun search(
    query: String,
    language: String,
    identity: SubtitleIdentity?,
  ): SubtitleSearchResult =
    withContext(Dispatchers.IO) {
      val key = apiKey?.trim().orEmpty()
      if (key.isEmpty()) return@withContext SubtitleSearchResult.Failure(ProviderError.KeyMissing)
      val plan = SubtitleLogic.plan(query) ?: return@withContext SubtitleSearchResult.Found(emptyList())
      // 1. Exact release: the API accepts a movie hash, and those hits are timed for this file.
      identity?.hash?.let { hash ->
        val hashReply = runCatching { SubtitleHttp.get(hashUrl(hash, language), headers(key)) }.getOrNull()
        if (hashReply != null && SubtitleLogic.isSuccess(hashReply.status)) {
          val exact = SubtitleLogic.rank(SubtitleLogic.parseComHits(hashReply.text()), identity.title, null, identity)
            .map { it.copy(matchedBy = "moviehash") }
          if (exact.isNotEmpty()) return@withContext SubtitleSearchResult.Found(exact)
        }
      }
      // 2. Title + episode/year, then the bare title — filtered by film identity.
      for (candidate in SubtitleLogic.queries(query)) {
        val reply = runCatching {
          SubtitleHttp.get(searchUrl(candidate, language, plan), headers(key))
        }.getOrNull() ?: return@withContext SubtitleSearchResult.Failure(ProviderError.ProviderUnavailable)
        if (!SubtitleLogic.isSuccess(reply.status)) {
          return@withContext SubtitleSearchResult.Failure(SubtitleLogic.errorFor(reply.status))
        }
        val hits = SubtitleLogic.rank(SubtitleLogic.parseComHits(reply.text()), candidate, plan.year, identity)
        if (hits.isNotEmpty()) return@withContext SubtitleSearchResult.Found(hits)
      }
      SubtitleSearchResult.Found(emptyList())
    }

  override suspend fun download(hit: SubtitleHit): SubtitleFileResult = withContext(Dispatchers.IO) {
    val key = apiKey?.trim().orEmpty()
    if (key.isEmpty()) return@withContext SubtitleFileResult.Failure(ProviderError.KeyMissing)
    val auth = token ?: login(key) ?: return@withContext SubtitleFileResult.Failure(ProviderError.KeyMissing)
    token = auth
    val request = """{"file_id":${hit.downloadRef.toLongOrNull() ?: return@withContext SubtitleFileResult.Failure(
      ProviderError.ProviderUnavailable,
    )}}"""
    val reply = runCatching {
      SubtitleHttp.postJson(
        "$API/download",
        headers(key) + mapOf("Authorization" to "Bearer $auth"),
        request,
      )
    }.getOrNull() ?: return@withContext SubtitleFileResult.Failure(ProviderError.ProviderUnavailable)
    if (!SubtitleLogic.isSuccess(reply.status)) {
      val error = SubtitleLogic.errorFor(reply.status)
      if (error == ProviderError.KeyMissing) token = null
      return@withContext SubtitleFileResult.Failure(error)
    }
    val link = runCatching { field(reply.text(), "link") }.getOrNull()
      ?: return@withContext SubtitleFileResult.Failure(ProviderError.ProviderUnavailable)
    val file = runCatching { SubtitleHttp.get(link) }.getOrNull()
      ?: return@withContext SubtitleFileResult.Failure(ProviderError.ProviderUnavailable)
    if (!SubtitleLogic.isSuccess(file.status)) {
      return@withContext SubtitleFileResult.Failure(SubtitleLogic.errorFor(file.status))
    }
    val text = file.text().removePrefix("\uFEFF")
    if (!SubtitleLogic.looksLikeSubtitle(text)) {
      return@withContext SubtitleFileResult.Failure(ProviderError.ProviderUnavailable)
    }
    SubtitleFileResult.Text(text)
  }

  /** Returns an auth token, or null when the account credentials are missing or rejected. */
  private fun login(key: String): String? {
    val user = username?.trim().orEmpty()
    val pass = password.orEmpty()
    if (user.isEmpty() || pass.isEmpty()) return null
    val body = """{"username":${quote(user)},"password":${quote(pass)}}"""
    val reply = runCatching { SubtitleHttp.postJson("$API/login", headers(key), body) }.getOrNull() ?: return null
    if (!SubtitleLogic.isSuccess(reply.status)) return null
    return runCatching { field(reply.text(), "token") }.getOrNull()
  }

  private fun headers(key: String): Map<String, String> = mapOf(
    "Api-Key" to key,
    "User-Agent" to USER_AGENT,
    "Accept" to "application/json",
  )

  private fun field(body: String, name: String): String? {
    val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() as? JsonObject ?: return null
    return (root[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
  }

  private fun quote(value: String): String = JsonPrimitive(value).toString()

  /**
   * The documented search parameters, not a raw file name. `query` is the title
   * alone; `year` / `season_number` + `episode_number` pin the exact release, and
   * `type` tells the API which of the two it is looking at.
   */
  private fun searchUrl(query: String, language: String, plan: SubtitleLogic.MediaQuery): String {
    val params = buildList {
      add("query=" + URLEncoder.encode(query, "UTF-8"))
      add("languages=" + shortLanguage(language))
      if (plan.isEpisode) {
        add("type=episode")
        add("season_number=${plan.season}")
        add("episode_number=${plan.episode}")
      } else {
        add("type=movie")
        plan.year?.let { add("year=$it") }
      }
    }
    return "$API/subtitles?" + params.joinToString("&")
  }

  /** Movie-hash lookup: the API's only exact-release search, no title needed. */
  private fun hashUrl(hash: String, language: String): String =
    "$API/subtitles?moviehash=$hash&languages=" + shortLanguage(language)

  /** The preferences store three-letter codes; this API wants two-letter ones. */
  private fun shortLanguage(code: String): String = THREE_TO_TWO[code.lowercase()] ?: code.lowercase()

  private companion object {
    const val API = "https://api.opensubtitles.com/api/v1"

    /** BCP-47 two-letter codes for the three-letter codes the preferences store. */
    val THREE_TO_TWO = mapOf(
      "eng" to "en", "ind" to "id", "may" to "ms", "msa" to "ms", "zho" to "zh", "chi" to "zh",
      "jpn" to "ja", "kor" to "ko", "tha" to "th", "vie" to "vi", "tgl" to "tl", "fil" to "tl",
      "mya" to "my", "ara" to "ar", "spa" to "es", "fre" to "fr", "fra" to "fr", "ger" to "de",
      "deu" to "de", "rus" to "ru", "por" to "pt", "nld" to "nl", "dut" to "nl", "ita" to "it",
      "tur" to "tr", "pol" to "pl", "hin" to "hi",
    )

    /**
     * BuildConfig.VERSION_NAME keeps this honest: upstream APIs see the version that is
     * actually running instead of a literal that goes stale every release.
     */
    val USER_AGENT = "Vela v${live.mehiz.mpvkt.BuildConfig.VERSION_NAME}"
  }
}
