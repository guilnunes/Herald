package com.guilnunes.herald.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.guilnunes.herald.data.LibraryPage
import com.guilnunes.herald.data.Playlist

// ---------------------------------------------------------------- Library tab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryTab(vm: MainViewModel, modifier: Modifier) {
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = vm::refreshLibrary, modifier = modifier) {
        LibraryList(vm, Modifier.fillMaxSize())
    }
}

@Composable
private fun LibraryList(vm: MainViewModel, modifier: Modifier) {
    val lib by vm.library.collectAsStateWithLifecycle()
    val saved by vm.repo.saved.collectAsStateWithLifecycle()
    var addTo by remember { mutableStateOf<LibraryPage?>(null) }
    var remove by remember { mutableStateOf<LibraryPage?>(null) }

    LazyColumn(modifier) {
        if (lib.pages.isEmpty()) {
            item {
                Text(
                    "Your library is empty.\n\nIn the Notion app, open a page, tap Share and pick Herald. " +
                        "Or find a page in Search and tap Add.\n\nPull down here any time to update every page from Notion.",
                    Modifier.padding(20.dp), style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        items(lib.pages, key = { it.id }) { p ->
            val pct = saved.firstOrNull { it.id == p.id }?.percent
            ItemRow(
                icon = p.icon, title = p.title,
                subtitle = when {
                    p.unreachable -> "Not shared with Herald in Notion"
                    pct == null || pct == 0 -> "Not started"
                    pct >= 100 -> "Finished"
                    else -> "$pct% read"
                },
                warn = p.unreachable,
                onClick = { vm.openPage(p.id) },
            ) {
                RowMenu(
                    listOf(
                        "Play" to { vm.openPage(p.id) },
                        "Add to playlist" to { addTo = p },
                        "Make a playlist from its links" to { vm.syncFromNotion(p.id) },
                        "Remove from library" to { remove = p },
                    ),
                )
            }
        }
    }

    addTo?.let { p -> AddToPlaylistDialog(vm, p) { addTo = null } }
    remove?.let { p ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text("Remove from library?") },
            text = { Text("\"${p.title}\" leaves the library and the playlists you made. It stays in Notion.") },
            confirmButton = { TextButton(onClick = { vm.removeFromLibrary(p.id); remove = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AddToPlaylistDialog(vm: MainViewModel, page: LibraryPage, onDone: () -> Unit) {
    val lib by vm.library.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    val manual = lib.playlists.filterNot { it.synced }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Add to playlist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                manual.forEach { pl ->
                    val already = page.id in pl.pageIds
                    TextButton(onClick = { vm.addToPlaylist(pl.id, page.id); onDone() }, enabled = !already, modifier = Modifier.fillMaxWidth()) {
                        Text(if (already) "${pl.name} (already in it)" else pl.name, style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth())
                    }
                }
                if (manual.isEmpty()) Text("No playlists yet. Name a new one:", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(name, { name = it }, label = { Text("New playlist") }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.createPlaylist(name, page.id); onDone() }, enabled = name.isNotBlank()) { Text("Create and add") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------- Playlists tab

@Composable
fun PlaylistsTab(vm: MainViewModel, modifier: Modifier) {
    val open by vm.openPlaylist.collectAsStateWithLifecycle()
    val lib by vm.library.collectAsStateWithLifecycle()
    val pl = open?.let { id -> lib.playlists.firstOrNull { it.id == id } }
    if (pl != null) {
        BackHandler { vm.showPlaylist(null) }
        PlaylistDetail(vm, pl, modifier)
    } else {
        PlaylistList(vm, lib.playlists, modifier)
    }
}

@Composable
private fun PlaylistList(vm: MainViewModel, playlists: List<Playlist>, modifier: Modifier) {
    var creating by remember { mutableStateOf(false) }
    LazyColumn(modifier) {
        item {
            Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp)) { Text("New playlist") }
        }
        if (playlists.isEmpty()) {
            item {
                Text(
                    "To follow a Notion page as a playlist (for example a reading queue), add that page to the library, " +
                        "tap its ⋮ menu and choose \"Make a playlist from its links\".",
                    Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        items(playlists, key = { it.id }) { pl ->
            ItemRow(
                icon = if (pl.synced) "🔗" else "🎧", title = pl.name,
                subtitle = "${pl.pageIds.size} ${if (pl.pageIds.size == 1) "page" else "pages"}" + if (pl.synced) " · follows a Notion page" else "",
                onClick = { vm.showPlaylist(pl.id) },
            ) {}
        }
    }
    if (creating) NameDialog("New playlist", "", "Create", { creating = false }) { vm.showPlaylist(vm.createPlaylist(it)) }
}

@Composable
private fun PlaylistDetail(vm: MainViewModel, pl: Playlist, modifier: Modifier) {
    val lib by vm.library.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    LazyColumn(modifier) {
        item {
            Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.showPlaylist(null) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "All playlists") }
                Text(pl.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                RowMenu(
                    buildList {
                        if (!pl.synced) add("Rename" to { renaming = true })
                        add("Delete playlist" to { deleting = true })
                    },
                )
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { vm.playPlaylist(pl.id) }, enabled = pl.pageIds.isNotEmpty(), modifier = Modifier.weight(1f).height(56.dp)) {
                    Text("Play all")
                }
                if (pl.synced) {
                    OutlinedButton(onClick = { vm.syncFromNotion(pl.sourcePageId!!) }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Sync") }
                }
            }
            if (pl.synced) {
                Text("Follows a Notion page. Change the list or its order in Notion, then tap Sync.",
                    Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (pl.pageIds.isEmpty()) {
                Text(if (pl.synced) "That page links to no pages Herald can see." else "Empty. Add pages from the Library tab (⋮ › Add to playlist).",
                    Modifier.padding(20.dp), style = MaterialTheme.typography.bodyLarge)
            }
            HorizontalDivider()
        }
        itemsIndexed(pl.pageIds, key = { i, id -> "$i:$id" }) { i, id ->
            val page = lib.pages.firstOrNull { it.id == id }
            ItemRow(
                icon = page?.icon, title = "${i + 1}. ${page?.title ?: "Page not in library"}",
                subtitle = if (page?.unreachable == true) "Not shared with Herald in Notion" else "Tap to play from here",
                warn = page?.unreachable == true,
                onClick = { vm.playPlaylist(pl.id, i) },
            ) {
                if (!pl.synced) {
                    IconButton(onClick = { vm.movePlaylistItem(pl.id, i, i - 1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                    IconButton(onClick = { vm.movePlaylistItem(pl.id, i, i + 1) }, enabled = i < pl.pageIds.size - 1) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                    IconButton(onClick = { vm.removeFromPlaylist(pl.id, i) }) { Icon(Icons.Filled.Close, "Remove from playlist") }
                }
            }
        }
    }

    if (renaming) NameDialog("Rename playlist", pl.name, "Save", { renaming = false }) { vm.renamePlaylist(pl.id, it) }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete playlist?") },
            text = { Text("\"${pl.name}\" is deleted. Its pages stay in the library" + if (pl.synced) " and the Notion page is untouched." else ".") },
            confirmButton = { TextButton(onClick = { vm.deletePlaylist(pl.id); deleting = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------- shared pieces

@Composable
fun ItemRow(icon: String?, title: String, subtitle: String, onClick: () -> Unit, warn: Boolean = false, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon ?: "📄", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium,
                    color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
    HorizontalDivider()
}

@Composable
private fun RowMenu(actions: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) { Icon(Icons.Filled.MoreVert, "More actions") }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        actions.forEach { (label, action) ->
            DropdownMenuItem(text = { Text(label, style = MaterialTheme.typography.bodyLarge) }, onClick = { open = false; action() })
        }
    }
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(onClick = { onConfirm(name); onDismiss() }, enabled = name.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
