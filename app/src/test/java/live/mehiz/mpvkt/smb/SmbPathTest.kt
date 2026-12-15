package live.mehiz.mpvkt.smb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmbPathTest {

  @Test
  fun normalizeStripsSlashesAndDots() {
    assertEquals("", SmbPath.normalize(""))
    assertEquals("", SmbPath.normalize("/"))
    assertEquals("movies", SmbPath.normalize("/movies/"))
    assertEquals("movies/2026", SmbPath.normalize("\\movies\\.\\2026\\"))
    assertEquals("a/b", SmbPath.normalize("./a//b"))
  }

  @Test
  fun childBuildsShareRelativePaths() {
    assertEquals("movies", SmbPath.child("", "movies"))
    assertEquals("movies/action", SmbPath.child("movies", "action"))
    assertEquals("movies/action", SmbPath.child("/movies/", "/action/"))
    assertEquals("", SmbPath.child("", ""))
  }

  @Test
  fun parentWalksBackToTheRoot() {
    assertEquals("movies", SmbPath.parent("movies/action"))
    assertEquals("", SmbPath.parent("movies"))
    assertEquals("", SmbPath.parent(""))
  }

  @Test
  fun nameIsTheLastSegment() {
    assertEquals("film.mkv", SmbPath.name("movies/action/film.mkv"))
    assertEquals("movies", SmbPath.name("/movies/"))
    assertEquals("", SmbPath.name(""))
  }

  @Test
  fun videoExtensionMatchIsCaseInsensitive() {
    val exts = setOf("mkv", "mp4")
    assertTrue(SmbPath.isVideo("Film.MKV", exts))
    assertTrue(SmbPath.isVideo("clip.mp4", exts))
    assertFalse(SmbPath.isVideo("notes.txt", exts))
    assertFalse(SmbPath.isVideo("noextension", exts))
  }

  @Test
  fun entryOrderPutsFoldersFirstThenAlphabetical() {
    val sorted = listOf(
      SmbEntry("zeta.mkv", isDirectory = false, sizeBytes = 1),
      SmbEntry("Alpha", isDirectory = true, sizeBytes = 0),
      SmbEntry("beta.mkv", isDirectory = false, sizeBytes = 1),
      SmbEntry("beta", isDirectory = true, sizeBytes = 0),
    ).sortedWith(SmbEntry.ORDER)
    assertEquals(listOf("Alpha", "beta", "beta.mkv", "zeta.mkv"), sorted.map { it.name })
  }
}
