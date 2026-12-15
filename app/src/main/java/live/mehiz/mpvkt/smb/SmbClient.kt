package live.mehiz.mpvkt.smb

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import java.io.File
import java.io.FileOutputStream
import java.util.EnumSet

/**
 * Minimal SMB2/3 reader: list a folder in a share and download one file to local storage.
 *
 * A fresh connection is made per call. The browser is interactive and the connection is
 * cheap on the tailnet, so no session state is kept (and nothing leaks if the screen dies).
 */
class SmbClient(
  private val settings: SmbSettings,
  private val password: String,
) {
  /** Lists [path] in the configured share. Folders come first, then files. */
  fun list(path: String): List<SmbEntry> = withShare { share ->
    share.list(SmbPath.normalize(path)).mapNotNull { entry ->
      val name = entry.fileName
      if (name == "." || name == "..") {
        null
      } else {
        SmbEntry(
          name = name,
          isDirectory = (entry.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L,
          sizeBytes = entry.endOfFile,
        )
      }
    }.sortedWith(SmbEntry.ORDER)
  }

  /**
   * Downloads [path] into [dest], replacing it atomically through a `.part` file.
   * [onProgress] receives the number of bytes written so far.
   */
  fun download(path: String, totalBytes: Long, dest: File, onProgress: (Long) -> Unit) {
    withShare { share ->
      val remote = share.openFile(
        SmbPath.normalize(path),
        EnumSet.of(AccessMask.GENERIC_READ),
        null,
        SMB2ShareAccess.ALL,
        SMB2CreateDisposition.FILE_OPEN,
        EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
      )
      try {
        dest.parentFile?.mkdirs()
        val part = File(dest.parentFile, dest.name + ".part")
        try {
          remote.inputStream.use { input ->
            FileOutputStream(part).use { output ->
              val buffer = ByteArray(BUFFER_SIZE)
              var written = 0L
              while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                output.write(buffer, 0, read)
                written += read
                onProgress(written)
              }
            }
          }
          if (dest.exists()) dest.delete()
          if (!part.renameTo(dest)) {
            part.copyTo(dest, overwrite = true)
            part.delete()
          }
        } finally {
          if (part.exists()) part.delete()
        }
      } finally {
        remote.close()
      }
    }
  }

  private fun authentication(): AuthenticationContext {
    val user = settings.username
    if (user.isBlank()) return AuthenticationContext.anonymous()
    return AuthenticationContext(user, password.toCharArray(), "")
  }

  @Suppress("NestedBlockDepth")
  private fun <T> withShare(block: (DiskShare) -> T): T {
    val client = SMBClient()
    try {
      val connection = client.connect(settings.host)
      try {
        val session = connection.authenticate(authentication())
        try {
          val share = session.connectShare(settings.share) as DiskShare
          try {
            return block(share)
          } finally {
            share.close()
          }
        } finally {
          session.close()
        }
      } finally {
        connection.close()
      }
    } finally {
      client.close()
    }
  }

  private companion object {
    const val BUFFER_SIZE = 256 * 1024
  }
}
