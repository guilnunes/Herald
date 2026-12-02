package com.guilnunes.herald.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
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
                SectionTitle("Voice")
                Text(
                    "Herald uses the phone's own offline voices. Install or update English and Portuguese (Brazil) voices in Android's text-to-speech settings.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { openTtsSettings(ctx) }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Text-to-speech settings") }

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

private fun version(ctx: Context): String =
    runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()?.let { "v$it" } ?: ""
