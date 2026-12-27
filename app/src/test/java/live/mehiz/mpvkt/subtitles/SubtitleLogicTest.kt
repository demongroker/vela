package live.mehiz.mpvkt.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLogicTest {

  @Test
  fun releaseNameIsTurnedIntoAReadableQuery() {
    assertEquals(
      "Game of Thrones S01E01 1080p WEB-DL",
      SubtitleLogic.cleanName("Game.of.Thrones.S01E01.1080p.WEB-DL.mkv"),
    )
    assertEquals("The Matrix 1999", SubtitleLogic.cleanName("[Group] The.Matrix.1999.mp4"))
  }

  @Test
  fun fallbackQueryKeepsTheShowAndEpisodeMarker() {
    val cleaned = SubtitleLogic.cleanName("Game.of.Thrones.S01E01.1080p.BluRay.x264.mkv")
    assertEquals("Game of Thrones S01E01", SubtitleLogic.fallbackQuery(cleaned))
  }

  @Test
  fun movieTitleDropsTheYearAndTheReleaseTags() {
    val cleaned = SubtitleLogic.cleanName("The.Matrix.Resurrections.2021.1080p.WEB.H264-NAISU.mkv")
    assertEquals("The Matrix Resurrections", SubtitleLogic.fallbackQuery(cleaned))
    assertEquals("The Matrix Resurrections", SubtitleLogic.titleOf(cleaned))
    assertEquals("2021", SubtitleLogic.yearOf(cleaned))
  }

  @Test
  fun queriesGoFromEpisodeToTitleAndNeverCarryReleaseTags() {
    assertEquals(listOf("Dark S01E01", "Dark"), SubtitleLogic.queries("Dark.S01E01.720p.mkv"))
    assertEquals(emptyList<String>(), SubtitleLogic.queries(""))
  }

  @Test
  fun releaseGroupSuffixesNeverReachTheProvider() {
    assertEquals(
      listOf("Dune 2021", "Dune"),
      SubtitleLogic.queries("Dune.2021.1080p.BluRay.x264-SPARKS.mkv"),
    )
  }

  @Test
  fun filmTitlesThatLookLikeNumbersAreKeptWhole() {
    val plan = SubtitleLogic.plan("2001.A.Space.Odyssey.1968.1080p.mkv")
    assertNotNull(plan)
    assertEquals("2001 A Space Odyssey", plan!!.title)
    assertEquals("1968", plan.year)
    assertEquals(
      listOf("2001 A Space Odyssey 1968", "2001 A Space Odyssey"),
      SubtitleLogic.queries("2001.A.Space.Odyssey.1968.1080p.mkv"),
    )
    assertEquals("1917", SubtitleLogic.plan("1917.2019.1080p.BluRay.mkv")?.title)
  }

  @Test
  fun aTagAfterTheTitleIsNotPartOfTheTitle() {
    val plan = SubtitleLogic.plan("Dune.Part.Two.2024.2160p.WEB-DL.DDP5.1.Atmos.H.265-FLUX.mkv")
    assertNotNull(plan)
    assertEquals("Dune Part Two", plan!!.title)
    assertEquals("2024", plan.year)
    assertEquals(
      listOf("Dune Part Two 2024", "Dune Part Two"),
      SubtitleLogic.queries("Dune.Part.Two.2024.2160p.WEB-DL.DDP5.1.Atmos.H.265-FLUX.mkv"),
    )
  }

  @Test
  fun episodesInOtherNotationsAreUnderstood() {
    assertEquals(1 to 5, SubtitleLogic.episodeOf(SubtitleLogic.cleanName("Breaking.Bad.1x05.720p.mkv")))
    assertEquals(
      listOf("Breaking Bad S01E05", "Breaking Bad"),
      SubtitleLogic.queries("Breaking.Bad.1x05.720p.mkv"),
    )
    assertEquals(2 to 7, SubtitleLogic.episodeOf(SubtitleLogic.cleanName("The.Wire.Season.2.Ep.7.mkv")))
    assertEquals(3 to 2, SubtitleLogic.episodeOf(SubtitleLogic.cleanName("The.Bear.S03E02.1080p.mkv")))
  }

  @Test
  fun anEpisodeCarriesItsMarkerInsteadOfAYear() {
    val plan = SubtitleLogic.plan("The.Bear.2022.S03E02.1080p.WEB.mkv")
    assertEquals("The Bear", plan?.title)
    assertEquals("S03E02", plan?.marker)
    assertNull(plan?.year)
    assertEquals(listOf("The Bear S03E02", "The Bear"), SubtitleLogic.queries("The.Bear.2022.S03E02.1080p.WEB.mkv"))
  }

  @Test
  fun aYearInParenthesesIsStillAYear() {
    assertEquals(
      listOf("Nine 1-2 Weeks 1986", "Nine 1-2 Weeks"),
      SubtitleLogic.queries("Nine 1-2 Weeks (1986).mp4"),
    )
    assertEquals("The Chaser", SubtitleLogic.plan("The Chaser (2008).mkv")?.title)
    assertEquals("2008", SubtitleLogic.plan("The Chaser (2008).mkv")?.year)
  }

  @Test
  fun aBareDocumentIdIsNotSearchedAtAll() {
    assertNull(SubtitleLogic.plan("1000000123.mkv"))
    assertEquals(emptyList<String>(), SubtitleLogic.queries("1000000123.mkv"))
  }

  @Test
  fun keylessProviderJsonIsParsedAndMalformedEntriesSkipped() {
    val body = """
      [
        {"SubFileName":"a.srt","SubLanguageID":"eng","SubFormat":"srt",
         "SubDownloadsCnt":"2589294","SubRating":"7.9","MovieYear":"2011",
         "SubDownloadLink":"https://dl.example/a.gz","IDSubtitleFile":"11"},
        {"SubFileName":"no-link.srt"},
        {"SubFileName":"b.ass","SubLanguageID":"eng","SubFormat":"ass",
         "SubDownloadsCnt":"12","SubDownloadLink":"https://dl.example/b.gz","IDSubtitleFile":"12"}
      ]
    """.trimIndent()
    val hits = SubtitleLogic.parseHits(body)
    assertEquals(2, hits.size)
    assertEquals("a.srt", hits[0].fileName)
    assertEquals(2589294, hits[0].downloads)
    assertEquals("eng", hits[0].language)
    assertEquals(7.9, hits[0].rating, 0.001)
    assertEquals("2011", hits[0].year)
    assertEquals(SubtitleLogic.PROVIDER_LEGACY, hits[0].providerId)
  }

  @Test
  fun openSubtitlesComJsonIsFlattenedIntoTheSameHitType() {
    val body = """
      {"total_count":1,"data":[
        {"attributes":{"language":"en","download_count":4210,"ratings":8.4,"format":"srt",
          "release":"Game.of.Thrones.S01E01.1080p.WEB-DL",
          "files":[{"file_id":987654,"file_name":"Game.of.Thrones.S01E01.srt"}],
          "feature_details":{"movie_name":"Game of Thrones","year":2011}}},
        {"attributes":{"language":"en","files":[]}}
      ]}
    """.trimIndent()
    val hits = SubtitleLogic.parseComHits(body)
    assertEquals(1, hits.size)
    assertEquals("987654", hits[0].downloadRef)
    assertEquals(4210, hits[0].downloads)
    assertEquals(8.4, hits[0].rating, 0.001)
    assertEquals("2011", hits[0].year)
    assertEquals(SubtitleLogic.PROVIDER_COM, hits[0].providerId)
  }

  @Test
  fun brokenJsonIsNotAnException() {
    assertEquals(emptyList<SubtitleHit>(), SubtitleLogic.parseHits("<html>not json</html>"))
    assertEquals(emptyList<SubtitleHit>(), SubtitleLogic.parseHits(""))
    assertEquals(emptyList<SubtitleHit>(), SubtitleLogic.parseComHits(""))
    assertEquals(emptyList<SubtitleHit>(), SubtitleLogic.parseComHits("""{"data":"nope"}"""))
  }

  @Test
  fun httpStatusMapsToTheSharedProviderErrors() {
    assertEquals(ProviderError.KeyMissing, SubtitleLogic.errorFor(401))
    assertEquals(ProviderError.KeyMissing, SubtitleLogic.errorFor(403))
    assertEquals(ProviderError.RateLimited, SubtitleLogic.errorFor(429))
    assertEquals(ProviderError.ProviderUnavailable, SubtitleLogic.errorFor(404))
    assertEquals(ProviderError.ProviderUnavailable, SubtitleLogic.errorFor(503))
    assertTrue(SubtitleLogic.isSuccess(200))
    assertFalse(SubtitleLogic.isSuccess(429))
    assertTrue(SubtitleLogic.isServerFailure(500))
  }

  @Test
  fun quotaWordingCountsAsRateLimited() {
    assertTrue(SubtitleLogic.looksRateLimited("""{"message":"Too many requests"}"""))
    assertTrue(SubtitleLogic.looksRateLimited("Daily quota exceeded"))
    assertFalse(SubtitleLogic.looksRateLimited("""{"message":"not found"}"""))
  }

  @Test
  fun srtFilesRankAboveOtherFormatsThenByRatingAndPopularity() {
    val hits = listOf(
      SubtitleHit("1", "a.ass", "eng", "ass", 900_000, 9.0, SubtitleLogic.PROVIDER_LEGACY, "u1"),
      SubtitleHit("2", "b.srt", "eng", "srt", 10, 1.0, SubtitleLogic.PROVIDER_LEGACY, "u2"),
      SubtitleHit("3", "c.srt", "eng", "srt", 5000, 5.0, SubtitleLogic.PROVIDER_LEGACY, "u3"),
      SubtitleHit("4", "d.srt", "eng", "srt", 50, 9.5, SubtitleLogic.PROVIDER_LEGACY, "u4"),
    )
    assertEquals(listOf("d.srt", "c.srt", "b.srt", "a.ass"), SubtitleLogic.rank(hits).map { it.fileName })
  }

  @Test
  fun theMatchingYearBeatsAMorePopularRemake() {
    val hits = listOf(
      SubtitleHit("1", "Dune.1984.1080p.srt", "eng", "srt", 900_000, 9.0, SubtitleLogic.PROVIDER_LEGACY, "u1", "1984"),
      SubtitleHit("2", "Dune.2021.1080p.srt", "eng", "srt", 50, 6.0, SubtitleLogic.PROVIDER_LEGACY, "u2", "2021"),
    )
    assertEquals(
      listOf("Dune.2021.1080p.srt", "Dune.1984.1080p.srt"),
      SubtitleLogic.rank(hits, "Dune 2021", "2021").map { it.fileName },
    )
  }

  @Test
  fun onlyRealSubtitleCuesCountAsASubtitle() {
    assertTrue(SubtitleLogic.looksLikeSubtitle("1\r\n00:00:10,038 --> 00:00:12,873\r\nHello\r\n"))
    assertFalse(SubtitleLogic.looksLikeSubtitle("<html><body>404 Not Found</body></html>"))
    assertFalse(SubtitleLogic.looksLikeSubtitle(""))
  }

  @Test
  fun languageCodesGetReadableLabels() {
    assertEquals("English", SubtitleLogic.languageLabel("eng"))
    assertEquals("Indonesian", SubtitleLogic.languageLabel("IND"))
    assertEquals("XXX", SubtitleLogic.languageLabel("xxx"))
  }

  @Test
  fun titleMatchingHitsRankAboveUnrelatedPopularOnes() {
    val hits = listOf(
      SubtitleHit("1", "Sex.and.Zen.III.1998.1080p.srt", "eng", "srt", 10, 5.0, SubtitleLogic.PROVIDER_LEGACY, "u1"),
      SubtitleHit("2", "One.Piece.190.srt", "eng", "srt", 900_000, 9.0, SubtitleLogic.PROVIDER_LEGACY, "u2"),
      SubtitleHit("3", "Naruto.190.srt", "eng", "srt", 500_000, 8.0, SubtitleLogic.PROVIDER_LEGACY, "u3"),
    )
    assertEquals(
      listOf("Sex.and.Zen.III.1998.1080p.srt", "One.Piece.190.srt", "Naruto.190.srt"),
      SubtitleLogic.rank(hits, "Sex and Zen III 1998").map { it.fileName },
    )
  }

  @Test
  fun relevanceIgnoresQualityAndNumericQueryTokens() {
    assertEquals(4, SubtitleLogic.relevance("Sex.and.Zen.III.1998.1080p.srt", "Sex and Zen III 1998"))
    assertEquals(0, SubtitleLogic.relevance("One.Piece.190.srt", "Sex and Zen III 1998"))
    assertEquals(0, SubtitleLogic.relevance("One.Piece.190.srt", "190"))
  }

  @Test
  fun identityTakesTheCleanTitleYearAndHash() {
    val identity = SubtitleLogic.identityFor("Memories.of.Murder.2003.1080p.BluRay.mkv", "0123456789abcdef")
    assertEquals("Memories of Murder", identity?.title)
    assertEquals(2003, identity?.year)
    assertEquals("0123456789abcdef", identity?.hash)
    assertNull(SubtitleLogic.identityFor("1000000123.mkv"))
  }

  @Test
  fun aHitNamingAnotherFilmIsDroppedFromTheResults() {
    val identity = SubtitleLogic.identityFor("Memories.of.Murder.2003.1080p.mkv")!!
    val otherFilm = SubtitleHit(
      "1", "Memories.of.Murder.2015.S01E01.srt", "eng", "srt", 5000, 8.0, SubtitleLogic.PROVIDER_LEGACY, "u1",
      year = null, movieName = "Memories of Murder", movieYear = 2015,
    )
    val rightFilm = SubtitleHit(
      "2", "Memories.of.Murder.2003.srt", "eng", "srt", 50, 6.0, SubtitleLogic.PROVIDER_LEGACY, "u2",
      year = "2003", movieName = "Memories of Murder", movieYear = 2003,
    )
    assertEquals(false, SubtitleLogic.belongsTo(otherFilm, identity))
    assertEquals(true, SubtitleLogic.belongsTo(rightFilm, identity))
    assertEquals(
      listOf("Memories.of.Murder.2003.srt"),
      SubtitleLogic.rank(listOf(otherFilm, rightFilm), "Memories of Murder 2003", "2003", identity).map { it.fileName },
    )
  }

  @Test
  fun aHitWithoutProviderMetadataFallsBackToItsFileName() {
    val identity = SubtitleLogic.identityFor("Memories.of.Murder.2003.mkv")!!
    val sameName = SubtitleHit("1", "Memories.of.Murder.srt", "eng", "srt", 5, 1.0, SubtitleLogic.PROVIDER_LEGACY, "u1")
    val otherName = SubtitleHit("2", "Some.Other.Film.srt", "eng", "srt", 5, 1.0, SubtitleLogic.PROVIDER_LEGACY, "u2")
    assertEquals(true, SubtitleLogic.belongsTo(sameName, identity))
    assertEquals(false, SubtitleLogic.belongsTo(otherName, identity))
    assertEquals(1, SubtitleLogic.rank(listOf(sameName, otherName), "Memories of Murder", "2003", identity).size)
  }

  @Test
  fun aHashMatchRanksFirstAndSurvivesTheIdentityFilter() {
    val identity = SubtitleLogic.identityFor("Dune.2021.1080p.mkv", "abc123")!!
    val exact = SubtitleHit(
      "1", "Some.Other.Release.srt", "eng", "srt", 3, 0.0, SubtitleLogic.PROVIDER_LEGACY, "u1", matchedBy = "moviehash",
    )
    val popular = SubtitleHit(
      id = "2",
      fileName = "Dune.2021.1080p.srt",
      language = "eng",
      format = "srt",
      downloads = 900_000,
      rating = 9.0,
      providerId = SubtitleLogic.PROVIDER_LEGACY,
      downloadRef = "u2",
    )
    assertEquals(
      listOf("Some.Other.Release.srt", "Dune.2021.1080p.srt"),
      SubtitleLogic.rank(listOf(popular, exact), "Dune 2021", "2021", identity).map { it.fileName },
    )
  }

  @Test
  fun parsedHitsCarryTheFilmIdentityAndHashMarker() {
    val legacyJson = """[{"SubFileName":"a.srt","SubLanguageID":"eng","SubFormat":"srt",
      "MovieName":"Memories of Murder","MovieYear":"2003","MatchedBy":"moviehash",
      "SubDownloadLink":"https://dl.example/a.gz","IDSubtitleFile":"11"}]"""
    val legacy = SubtitleLogic.parseHits(legacyJson).single()
    assertEquals("Memories of Murder", legacy.movieName)
    assertEquals(2003, legacy.movieYear)
    assertEquals("moviehash", legacy.matchedBy)

    val comJson = """{"data":[{"attributes":{"language":"en","release":"a.srt",
      "moviehash_match":true,"files":[{"file_id":1}],
      "feature_details":{"movie_name":"Memories of Murder","year":2003}}}]}"""
    val com = SubtitleLogic.parseComHits(comJson).single()
    assertEquals("Memories of Murder", com.movieName)
    assertEquals(2003, com.movieYear)
    assertEquals("moviehash", com.matchedBy)
  }

  @Test
  fun identityQueriesTryTheYearFirstThenTheBareTitle() {
    val identity = SubtitleIdentity("Memories of Murder", 2003, null)
    assertEquals(listOf("Memories of Murder 2003", "Memories of Murder"), SubtitleLogic.identityQueries(identity))
    assertEquals(listOf("Dune"), SubtitleLogic.identityQueries(SubtitleIdentity("Dune", null, null)))
  }
}
