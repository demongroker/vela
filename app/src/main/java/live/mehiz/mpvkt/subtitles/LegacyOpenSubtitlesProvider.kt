package live.mehiz.mpvkt.subtitles

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLEncoder

/**
 * Default provider: OpenSubtitles' public search endpoint (the one VLC's VLSub
 * uses). No account, no API key — but it wants a plain User-Agent, answers with
 * a redirect and hands out gzipped .srt files.
 */
class LegacyOpenSubtitlesProvider : SubtitleProvider {
  override val id: String = SubtitleLogic.PROVIDER_LEGACY

  private val headers = mapOf("User-Agent" to USER_AGENT, "Accept" to "*/*")

  override suspend fun search(query: String, language: String): SubtitleSearchResult =
    withContext(Dispatchers.IO) {
      val plan = SubtitleLogic.plan(query) ?: return@withContext SubtitleSearchResult.Found(emptyList())
      for (candidate in SubtitleLogic.queries(query)) {
        val reply = runCatching { SubtitleHttp.get(searchUrl(candidate, language, plan), headers) }.getOrNull()
          ?: return@withContext SubtitleSearchResult.Failure(ProviderError.ProviderUnavailable)
        if (!SubtitleLogic.isSuccess(reply.status)) {
          return@withContext SubtitleSearchResult.Failure(SubtitleLogic.errorFor(reply.status))
        }
        val hits = SubtitleLogic.rank(SubtitleLogic.parseHits(reply.text()), candidate, plan.year)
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

  private fun encode(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")

  private companion object {
    const val API = "https://rest.opensubtitles.org/search"
    const val USER_AGENT = "TemporaryUserAgent"
  }
}
