package live.mehiz.mpvkt.subtitles

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

/**
 * Default provider: OpenSubtitles' public search endpoint (the one VLC's VLSub
 * uses). No account, no API key — but it wants a plain User-Agent, answers with
 * a redirect and hands out gzipped .srt files.
 *
 * The endpoint is a WORD matcher, so it happily returns a 2015 TV episode called
 * "Memories of Murder" for a 2003 film. Two things keep that out of the results:
 * asking by movie hash first (an exact release), and filtering every answer
 * through [SubtitleLogic.belongsTo].
 */
class LegacyOpenSubtitlesProvider : SubtitleProvider {
  override val id: String = SubtitleLogic.PROVIDER_LEGACY

  private val headers = mapOf("User-Agent" to USER_AGENT, "Accept" to "*/*")

  override suspend fun search(
    query: String,
    language: String,
    identity: SubtitleIdentity?,
  ): SubtitleSearchResult =
    withContext(Dispatchers.IO) {
      val plan = SubtitleLogic.plan(query) ?: return@withContext SubtitleSearchResult.Found(emptyList())
      // 1. Exact release: a hash hit is both the right film and correctly timed.
      if (identity?.hash != null) {
        exactHits(identity.hash, language, identity)?.let { return@withContext it }
      }
      // 2. Title + episode/year, then the bare title — both filtered by film identity.
      for (candidate in SubtitleLogic.queries(query)) {
        val reply = runCatching { SubtitleHttp.get(searchUrl(candidate, language, plan), headers) }.getOrNull()
          ?: return@withContext SubtitleSearchResult.Failure(ProviderError.ProviderUnavailable)
        if (!SubtitleLogic.isSuccess(reply.status)) {
          return@withContext SubtitleSearchResult.Failure(SubtitleLogic.errorFor(reply.status))
        }
        val hits = SubtitleLogic.rank(SubtitleLogic.parseHits(reply.text()), candidate, plan.year, identity)
        if (hits.isNotEmpty()) return@withContext SubtitleSearchResult.Found(hits)
      }
      SubtitleSearchResult.Found(emptyList())
    }

  override suspend fun download(hit: SubtitleHit): SubtitleFileResult = withContext(Dispatchers.IO) {
    val reply = runCatching { SubtitleHttp.get(hit.downloadRef, headers) }.getOrNull()
      ?: return@withContext SubtitleFileResult.Failure(ProviderError.ProviderUnavailable)
    if (!SubtitleLogic.isSuccess(reply.status)) {
      return@withContext SubtitleFileResult.Failure(SubtitleLogic.errorFor(reply.status))
    }
    val text = reply.text().removePrefix("\uFEFF")
    if (!SubtitleLogic.looksLikeSubtitle(text)) {
      return@withContext SubtitleFileResult.Failure(ProviderError.ProviderUnavailable)
    }
    SubtitleFileResult.Text(text)
  }

  /** Hash lookup; null means "nothing usable, keep searching", never a hard failure. */
  private fun exactHits(hash: String, language: String, identity: SubtitleIdentity): SubtitleSearchResult? {
    val body = runCatching { SubtitleHttp.get(hashUrl(hash, language), headers) }.getOrNull()
      ?.takeIf { SubtitleLogic.isSuccess(it.status) }
      ?.text()
    val hits = body?.let {
      SubtitleLogic.rank(SubtitleLogic.parseHits(it), identity.title, null, identity)
        .filter { hit -> hit.matchedBy == "moviehash" }
    }.orEmpty()
    return hits.takeIf { it.isNotEmpty() }?.let(SubtitleSearchResult::Found)
  }

  /**
   * The keyless endpoint's search path: `query-<words>/year-<y>/sublanguageid-<lang>`,
   * or `season-<n>/episode-<n>` instead of a year for an episode. Passing the year
   * is what keeps a remake from answering for the film that is playing.
   */
  private fun searchUrl(query: String, language: String, plan: SubtitleLogic.MediaQuery): String {
    val parts = buildList {
      add("query-${encode(query)}")
      if (plan.isEpisode) {
        add("season-${plan.season}")
        add("episode-${plan.episode}")
      } else {
        plan.year?.let { add("year-$it") }
      }
      add("sublanguageid-$language")
    }
    return "$API/search/" + parts.joinToString("/")
  }

  private fun hashUrl(hash: String, language: String): String =
    "$API/moviehash-$hash/sublanguageid-$language"

  private fun encode(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")

  private companion object {
    const val API = "https://rest.opensubtitles.org/search"
    const val USER_AGENT = "TemporaryUserAgent"
  }
}
