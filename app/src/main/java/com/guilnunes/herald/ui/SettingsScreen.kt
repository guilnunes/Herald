package com.guilnunes.herald.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.DisposableEffect
import com.guilnunes.herald.data.Lang
import com.guilnunes.herald.player.VoiceCatalog
import com.guilnunes.herald.smart.SmartState
import com.guilnunes.herald.smart.SmartSummaries
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Settings once Herald is connected. Shows the state of things and offers only actions that make sense now;
 * the first-time setup form lives in [SetupScreen] and is shown only when no secret is saved.
 */
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val connection by vm.connection.collectAsStateWithLifecycle()
    val lib by vm.library.collectAsStateWithLifecycle()
    val saved by vm.repo.saved.collectAsStateWithLifecycle()
    val replaceError by vm.setupError.collectAsStateWithLifecycle()
    val checking by vm.checking.collectAsStateWithLifecycle()
    var replacing by remember { mutableStateOf(false) }
    var secret by remember { mutableStateOf("") }
    var confirmDisconnect by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    // Close the secret field only after Notion accepted the new secret; on failure keep it open with the error.
    LaunchedEffect(checking) {
        if (submitted && !checking) {
            if (vm.repo.prefs.token == secret.trim()) { replacing = false; secret = "" }
            submitted = false
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.go(Screen.HOME) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ------------------------------------------------ Notion connection
                SectionTitle("Notion connection")
                StatusLine(connection)
                OutlinedButton(onClick = vm::checkConnection, enabled = connection !is Connection.Checking, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Test connection")
                }
                Text(
                    "Herald only sees pages you share with it. In Notion, open a top-level page, tap ••• › Connections and add Herald. Every page inside it is included.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { open(ctx, "https://www.notion.so/profile/integrations") }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Open Notion connections")
                }
                if (!replacing) {
                    OutlinedButton(onClick = { replacing = true; secret = "" }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("Replace secret")
                    }
                } else {
                    Text("Paste the new secret. The current one stays until the new one is checked.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = secret, onValueChange = { secret = it }, label = { Text("New connection secret") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        textStyle = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth(),
                    )
                    replaceError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { submitted = true; vm.saveToken(secret, fromSettings = true) },
                            enabled = secret.isNotBlank() && !checking, modifier = Modifier.weight(1f).height(56.dp),
                        ) { if (checking) CircularProgressIndicator(Modifier.size(24.dp)) else Text("Save") }
                        OutlinedButton(onClick = { replacing = false; secret = "" }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Cancel") }
                    }
                }
                TextButton(onClick = { confirmDisconnect = true }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Disconnect from Notion", color = MaterialTheme.colorScheme.error)
                }

                HorizontalDivider()
                // ------------------------------------------------ Voice
                VoiceSection(vm)

                HorizontalDivider()
                // ------------------------------------------------ Smart table summaries
                SmartSection(vm)

                HorizontalDivider()
                // ------------------------------------------------ About
                SectionTitle("About")
                Text("Herald ${version(ctx)}", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Library: ${lib.pages.size} ${if (lib.pages.size == 1) "page" else "pages"}, ${lib.playlists.size} " +
                        "${if (lib.playlists.size == 1) "playlist" else "playlists"}. Offline copies: ${saved.size}.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (confirmDisconnect) {
        AlertDialog(
            onDismissRequest = { confirmDisconnect = false },
            title = { Text("Disconnect from Notion?") },
            text = {
                Text("Herald forgets the secret and stops reading. Your library, playlists and offline copies stay on this phone. To reconnect, paste a secret again.")
            },
            confirmButton = { TextButton(onClick = { confirmDisconnect = false; vm.disconnect() }) { Text("Disconnect") } },
            dismissButton = { TextButton(onClick = { confirmDisconnect = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(t, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun StatusLine(c: Connection) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        when (c) {
            Connection.Checking -> CircularProgressIndicator(Modifier.size(28.dp))
            is Connection.Ok -> Icon(Icons.Filled.CheckCircle, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
            is Connection.Failed -> Icon(Icons.Filled.Warning, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            when (c) {
                Connection.Checking -> "Checking the connection…"
                is Connection.Ok -> buildString {
                    append(if (c.workspace != null) "Connected to ${c.workspace}." else "Connected.")
                    append(
                        when {
                            c.visiblePages == 0 -> " No pages shared with Herald yet."
                            c.more -> " Herald can see ${c.visiblePages}+ pages."
                            else -> " Herald can see ${c.visiblePages} ${if (c.visiblePages == 1) "page" else "pages"}."
                        },
                    )
                }
                is Connection.Failed -> "Not working: ${c.message}"
            },
            style = MaterialTheme.typography.bodyLarge,
            color = if (c is Connection.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun open(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun openTtsSettings(ctx: Context) {
    try {
        ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }
}

private fun openDownloads(ctx: Context) {
    runCatching { ctx.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun version(ctx: Context): String =
    runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()?.let { "v$it" } ?: ""

// ---------------------------------------------------------------- Voice

@Composable
private fun VoiceSection(vm: MainViewModel) {
    val ctx = LocalContext.current
    val catalog = remember { VoiceCatalog(ctx) }
    DisposableEffect(Unit) { onDispose { catalog.close() } }
    var engine by remember { mutableStateOf(vm.repo.prefs.ttsEngine) }
    LaunchedEffect(engine) { catalog.load(engine) }
    val engines by catalog.engines.collectAsStateWithLifecycle()
    val defaultEngine by catalog.defaultEngine.collectAsStateWithLifecycle()
    val voices by catalog.voices.collectAsStateWithLifecycle()
    val loading by catalog.loading.collectAsStateWithLifecycle()
    var pickEngine by remember { mutableStateOf(false) }
    var pickVoiceFor by remember { mutableStateOf<Lang?>(null) }
    var chosen by remember { mutableStateOf(Lang.entries.associateWith { vm.repo.prefs.voice(it) }) }

    fun engineLabel(pkg: String?): String {
        val def = engines.firstOrNull { it.pkg == defaultEngine }?.label
        return if (pkg == null) "Phone default" + (def?.let { " ($it)" } ?: "") else engines.firstOrNull { it.pkg == pkg }?.label ?: pkg
    }

    SectionTitle("Voice")
    Text("Speech engine", style = MaterialTheme.typography.titleMedium)
    OutlinedButton(onClick = { pickEngine = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Text(engineLabel(engine), style = MaterialTheme.typography.bodyLarge)
    }
    Lang.entries.forEach { lang ->
        val name = chosen[lang]
        val label = name?.let { n -> voices[lang]?.firstOrNull { it.name == n }?.label ?: n } ?: "Automatic (best offline voice)"
        Text(if (lang == Lang.EN) "English voice" else "Portuguese (Brazil) voice", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { pickVoiceFor = lang }, enabled = !loading, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(if (loading) "Loading voices…" else label, style = MaterialTheme.typography.bodyLarge)
        }
    }
    Text(
        "Want more natural voices? Install a free offline engine with neural voices (Kokoro or Piper), then pick it above. " +
            "SherpaTTS is on F-Droid; VoxSherpa is on GitHub and Google Play.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { open(ctx, "https://f-droid.org/packages/org.woheller69.ttsengine/") }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
            Text("SherpaTTS")
        }
        OutlinedButton(onClick = { open(ctx, "https://github.com/CodeBySonu95/VoxSherpa-TTS/releases") }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
            Text("VoxSherpa")
        }
    }
    OutlinedButton(onClick = { openTtsSettings(ctx) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Android text-to-speech settings") }

    if (pickEngine) {
        ChoiceDialog(
            title = "Speech engine",
            options = listOf<String?>(null) + engines.map { it.pkg },
            selected = engine,
            label = { engineLabel(it) },
            detail = { if (it == null) "Whatever Android uses for all apps" else null },
            onPick = { pkg ->
                pickEngine = false
                if (pkg != engine) {
                    engine = pkg
                    vm.repo.prefs.ttsEngine = pkg
                    Lang.entries.forEach { vm.repo.prefs.setVoice(it, null) } // voice names belong to one engine
                    chosen = Lang.entries.associateWith { null }
                    vm.engine.reloadVoiceSettings()
                }
            },
            onDismiss = { pickEngine = false },
        )
    }
    pickVoiceFor?.let { lang ->
        val list = voices[lang].orEmpty()
        ChoiceDialog(
            title = if (lang == Lang.EN) "English voice" else "Portuguese (Brazil) voice",
            options = listOf<String?>(null) + list.map { it.name },
            selected = chosen[lang],
            label = { n -> if (n == null) "Automatic" else list.first { it.name == n }.label },
            detail = { n -> if (n == null) "Best offline voice of this engine" else list.first { it.name == n }.detail },
            empty = "This engine has no ${if (lang == Lang.EN) "English" else "Portuguese"} voice. Pick another engine or install voices.",
            onPreview = { n -> catalog.preview(lang, n) },
            onPick = { n ->
                catalog.stopPreview()
                pickVoiceFor = null
                vm.repo.prefs.setVoice(lang, n)
                chosen = chosen + (lang to n)
                vm.engine.reloadVoiceSettings()
            },
            onDismiss = { catalog.stopPreview(); pickVoiceFor = null },
        )
    }
}

// ---------------------------------------------------------------- Smart table summaries

/**
 * The optional table summary model: which model, whether it is installed and in use, download (Wi-Fi only)
 * and remove. Without it, Herald's own summary is used.
 */
@Composable
private fun SmartSection(vm: MainViewModel) {
    val ctx = LocalContext.current
    val smart = vm.smart
    LaunchedEffect(Unit) { smart.refresh() }
    val state by smart.state.collectAsStateWithLifecycle()
    val lastRun by smart.lastRun.collectAsStateWithLifecycle()
    var enabled by remember { mutableStateOf(smart.enabled) }
    var confirmRemove by remember { mutableStateOf(false) }
    val mb = SmartSummaries.SIZE / 1_000_000

    SectionTitle("Smart table summaries")
    Text(
        "An optional AI model that runs on this phone and says what a table is about before Herald's own takeaways. " +
            "Nothing leaves the phone. Without it, Herald summarizes tables by itself.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text("Model: ${SmartSummaries.MODEL_NAME}, $mb MB", style = MaterialTheme.typography.titleMedium)
    Text(SmartSummaries.MODEL_DETAIL, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

    val status = when (val s = state) {
        SmartState.Unsupported -> "Not available on this phone: the model needs a 64-bit ARM processor."
        SmartState.NotInstalled -> "Not downloaded. Table summaries use Herald's own summary."
        is SmartState.Downloading -> "${s.phase} ${s.bytes / 1_000_000} of $mb MB so far." +
            if (s.stalledSeconds >= 30) " No progress for ${s.stalledSeconds} s." else ""
        SmartState.Verifying -> "Checking the downloaded file…"
        SmartState.Ready -> if (enabled) "Downloaded and in use for table summaries." else "Downloaded, but turned off: table summaries use Herald's own summary."
        is SmartState.Failed -> s.message
    }
    Text(
        status, style = MaterialTheme.typography.bodyLarge,
        color = if (state is SmartState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
    (state as? SmartState.Downloading)?.let { s ->
        LinearProgressIndicator(progress = { (s.bytes.toFloat() / s.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
    }

    when (state) {
        SmartState.NotInstalled, is SmartState.Failed -> {
            Button(onClick = smart::download, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Download ($mb MB, Wi-Fi only)") }
        }
        is SmartState.Downloading -> {
            if ((state as SmartState.Downloading).stalledSeconds >= 30) {
                Button(onClick = smart::restartDownload, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Restart the download") }
            }
            OutlinedButton(onClick = { openDownloads(ctx) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Open Android downloads") }
            OutlinedButton(onClick = smart::remove, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Cancel download") }
        }
        SmartState.Ready -> {
            Row(
                Modifier.fillMaxWidth().clickable { enabled = !enabled; smart.enabled = enabled }.heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Use for table summaries", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = { enabled = it; smart.enabled = it })
            }
            lastRun?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            TextButton(onClick = { confirmRemove = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text("Remove the model ($mb MB)", color = MaterialTheme.colorScheme.error)
            }
        }
        else -> Unit
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove the model?") },
            text = { Text("This frees $mb MB. Table summaries go back to Herald's own summary. You can download the model again any time.") },
            confirmButton = { TextButton(onClick = { confirmRemove = false; smart.remove() }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

/** A list of choices with radio buttons; each row may offer a ▶ sample. */
@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    detail: (T) -> String?,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    empty: String? = null,
    onPreview: ((T) -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { o ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(o) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = o == selected, onClick = { onPick(o) })
                        Column(Modifier.weight(1f)) {
                            Text(label(o), style = MaterialTheme.typography.bodyLarge)
                            detail(o)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        if (onPreview != null) {
                            IconButton(onClick = { onPreview(o) }, modifier = Modifier.size(56.dp)) {
                                Icon(Icons.Filled.PlayArrow, "Play a sample", Modifier.size(32.dp))
                            }
                        }
                    }
                }
                if (options.size <= 1 && empty != null) {
                    Text(empty, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
