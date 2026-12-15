package live.mehiz.mpvkt.ui.home

import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `is`.xyz.mpv.Utils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import live.mehiz.mpvkt.presentation.Screen
import live.mehiz.mpvkt.smb.SmbCache
import live.mehiz.mpvkt.smb.SmbClient
import live.mehiz.mpvkt.smb.SmbEntry
import live.mehiz.mpvkt.smb.SmbPath
import live.mehiz.mpvkt.smb.SmbSettings
import live.mehiz.mpvkt.smb.SmbSettingsStore
import live.mehiz.mpvkt.ui.utils.LocalBackStack

/**
 * Browses one SMB share (server/share/username stored, password in SecureSecrets).
 * Tapping a video downloads it to the app cache and hands the local file to the player,
 * because libmpv plays local files and HTTP streams, not smb:// URLs.
 */
@Serializable
object SmbBrowserScreen : Screen {

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val scope = rememberCoroutineScope()

    var settings by remember { mutableStateOf(SmbSettingsStore.load(context)) }
    var editing by remember { mutableStateOf(!settings.isConfigured) }
    var path by rememberSaveable { mutableStateOf(SmbPath.ROOT) }
    var entries by remember { mutableStateOf<List<SmbEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(0f) }

    val mediaExtensions = remember { Utils.MEDIA_EXTENSIONS.map { it.lowercase() }.toSet() }

    LaunchedEffect(settings, path, editing, reload) {
      if (editing || !settings.isConfigured) return@LaunchedEffect
      loading = true
      error = null
      runCatching {
        withContext(Dispatchers.IO) {
          SmbClient(settings, SmbSettingsStore.password(context)).list(path)
        }
      }.onSuccess { entries = it }
        .onFailure {
          entries = emptyList()
          error = it.message ?: it.javaClass.simpleName
        }
      loading = false
    }

    fun openEntry(entry: SmbEntry) {
      if (downloading != null) return
      scope.launch {
        downloading = entry.name
        progress = 0f
        val result = runCatching {
          withContext(Dispatchers.IO) {
            val dest = SmbCache.fileFor(context.cacheDir, entry.name)
            if (!(dest.exists() && dest.length() == entry.sizeBytes)) {
              SmbClient(settings, SmbSettingsStore.password(context)).download(
                path = SmbPath.child(path, entry.name),
                totalBytes = entry.sizeBytes,
                dest = dest,
              ) { written ->
                progress = if (entry.sizeBytes > 0) {
                  (written.toFloat() / entry.sizeBytes).coerceIn(0f, 1f)
                } else {
                  0f
                }
              }
            }
            dest
          }
        }
        downloading = null
        result.onSuccess { file -> HomeScreen.playFile(file.absolutePath, context) }
          .onFailure {
            Toast.makeText(
              context,
              "Download failed: ${it.message ?: it.javaClass.simpleName}",
              Toast.LENGTH_LONG,
            ).show()
          }
      }
    }

    val title = if (editing) {
      "Network (SMB)"
    } else {
      "smb://${settings.host}/${settings.share}/${path}"
    }

    Scaffold(
      topBar = {
        TopAppBar(
          title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
          navigationIcon = {
            IconButton(
              onClick = {
                when {
                  editing && settings.isConfigured -> editing = false
                  editing -> backstack.removeAll { it is SmbBrowserScreen }
                  path.isNotEmpty() -> path = SmbPath.parent(path)
                  else -> backstack.removeAll { it is SmbBrowserScreen }
                }
              },
            ) {
              Icon(Icons.AutoMirrored.Default.ArrowBack, null)
            }
          },
          actions = {
            if (!editing) {
              IconButton(onClick = { editing = true }) {
                Icon(Icons.Default.Settings, null)
              }
              IconButton(onClick = { reload++ }) {
                Icon(Icons.Default.Refresh, null)
              }
            }
          },
        )
      },
    ) { padding ->
      Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        if (editing) {
          SmbSettingsForm(
            settings = settings,
            password = SmbSettingsStore.password(context),
            onSave = { newSettings, newPassword ->
              SmbSettingsStore.save(context, newSettings)
              SmbSettingsStore.savePassword(context, newPassword)
              settings = newSettings
              path = SmbPath.ROOT
              editing = false
            },
          )
        } else {
          Column(Modifier.fillMaxSize()) {
            downloading?.let { name ->
              LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
              )
              Text(
                text = "Downloading $name… ${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
              )
            }
            when {
              loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
              }
              error != null -> Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(error ?: "", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { reload++ }) { Text("Retry") }
              }
              else -> LazyColumn(Modifier.fillMaxSize()) {
                if (path.isNotEmpty()) {
                  item(key = "..") {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .clickable { path = SmbPath.parent(path) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                      Icon(Icons.Default.Folder, null)
                      Text("..")
                    }
                  }
                }
                items(
                  entries.filter {
                    it.isDirectory || SmbPath.isVideo(it.name, mediaExtensions)
                  },
                  key = { it.name },
                ) { entry ->
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .heightIn(min = 56.dp)
                      .clickable {
                        if (entry.isDirectory) {
                          path = SmbPath.child(path, entry.name)
                        } else {
                          openEntry(entry)
                        }
                      }
                      .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    Icon(
                      if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Movie,
                      null,
                    )
                    Column {
                      Text(
                        text = entry.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                      )
                      if (!entry.isDirectory) {
                        Text(
                          text = Formatter.formatShortFileSize(context, entry.sizeBytes),
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SmbSettingsForm(
  settings: SmbSettings,
  password: String,
  onSave: (SmbSettings, String) -> Unit,
) {
  var host by remember { mutableStateOf(settings.host) }
  var share by remember { mutableStateOf(settings.share) }
  var username by remember { mutableStateOf(settings.username) }
  var secret by remember { mutableStateOf(password) }
  val valid = host.isNotBlank() && share.isNotBlank()

  Column(
    modifier = Modifier.fillMaxSize().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("Connect to an SMB share", style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
      value = host,
      onValueChange = { host = it },
      label = { Text("Server (IP or hostname)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = share,
      onValueChange = { share = it },
      label = { Text("Share name") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = username,
      onValueChange = { username = it },
      label = { Text("Username (blank = guest)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = secret,
      onValueChange = { secret = it },
      label = { Text("Password") },
      singleLine = true,
      visualTransformation = PasswordVisualTransformation(),
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
      modifier = Modifier.fillMaxWidth(),
    )
    Button(
      enabled = valid,
      onClick = {
        onSave(
          SmbSettings(
            host = host.trim(),
            share = share.trim().trim('/'),
            username = username.trim(),
          ),
          secret,
        )
      },
    ) { Text("Save & connect") }
    Text(
      "The password is stored encrypted on this device (Android Keystore). " +
        "Videos are downloaded to the app cache before playing.",
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
