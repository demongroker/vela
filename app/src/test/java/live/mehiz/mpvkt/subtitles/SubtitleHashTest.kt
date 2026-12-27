package live.mehiz.mpvkt.subtitles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class SubtitleHashTest {

  @Test
  fun hashComesFromTheSizeAndBothEndsOfTheFile() {
    val file = File.createTempFile("vela-hash", ".bin")
    try {
      file.outputStream().use { out ->
        for (index in 0 until 200_000) out.write((index * 31 + 7) % 251)
      }
      assertEquals("b451c230ab1e77de", SubtitleHash.of(file.absolutePath))
    } finally {
      file.delete()
    }
  }

  @Test
  fun aFileTooSmallOrMissingIsNotHashed() {
    val small = File.createTempFile("vela-hash-small", ".bin")
    try {
      small.writeBytes(ByteArray(1000))
      assertNull(SubtitleHash.of(small.absolutePath))
    } finally {
      small.delete()
    }
    assertNull(SubtitleHash.of("/no/such/file.mkv"))
    assertNull(SubtitleHash.of(null))
  }
}
