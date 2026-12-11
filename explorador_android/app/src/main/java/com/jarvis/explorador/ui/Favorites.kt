package com.jarvis.explorador.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.explorador.data.FileOps
import com.jarvis.explorador.data.FileTypes
import java.io.File

/** Pestañas del panel derecho: Vista previa | Favoritos. */
@Composable
fun RightPanelTabs(s: Shared) {
    Row(
        Modifier.fillMaxWidth().height(38.dp).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf("Vista previa", "Favoritos (${s.favorites.size})").forEachIndexed { i, label ->
            val on = s.rightTab == i
            Box(
                Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                    .background(if (on) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent)
                    .clickable { s.showRightTab(i) },
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (i == 1) {
                        Icon(Icons.Filled.Star, null, tint = FolderColor, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(label, fontSize = 13.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
                }
            }
        }
    }
}

/**
 * Zona de accesos directos: carpetas y archivos favoritos. Se añaden arrastrando
 * elementos aquí, con «Añadir a Favoritos» del menú contextual o con el botón +.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoritesView(vm: ExplorerTab, modifier: Modifier = Modifier) {
    val s = vm.s
    var hover by remember { mutableStateOf(false) }
    val target = remember(vm) {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                hover = false
                val payload = event.toAndroidDragEvent().localState as? DragPayload ?: return false
                s.addFavorites(payload.paths)
                return true
            }
            override fun onEntered(event: DragAndDropEvent) { hover = true }
            override fun onExited(event: DragAndDropEvent) { hover = false }
            override fun onEnded(event: DragAndDropEvent) { hover = false }
        }
    }
    Column(
        modifier
            .dragAndDropTarget(shouldStartDragAndDrop = { true }, target = target)
            .border(if (hover) 2.dp else 0.dp, if (hover) MaterialTheme.colorScheme.primary else Color.Transparent)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Accesos directos", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.currentDir?.let { s.addFavorites(listOf(it.path)) } }) {
                Icon(Icons.Filled.Add, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Carpeta actual", fontSize = 13.sp)
            }
        }
        if (s.favorites.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Arrastra aquí archivos o carpetas, o usa «Añadir a Favoritos» en el menú contextual (clic derecho o mantener pulsado).",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, textAlign = TextAlign.Center,
                )
            }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            items(s.favorites, key = { it }) { path -> FavoriteRow(vm, path) }
            item {
                Text(
                    "Suelta elementos sobre una carpeta favorita para moverlos/copiarlos allí, o en el espacio libre para añadirlos a Favoritos.",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(12.dp), textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteRow(vm: ExplorerTab, path: String) {
    val s = vm.s
    val f = remember(path) { File(path) }
    val exists = remember(path, s.freeSpaceTick) { f.exists() }
    val isDir = remember(path, s.freeSpaceTick) { f.isDirectory }
    val cat = FileTypes.category(if (isDir) "" else f.extension.lowercase(), isDir)
    var menu by remember { mutableStateOf(false) }
    var dropHover by remember { mutableStateOf(false) }
    val rowTarget = remember(path) {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                dropHover = false
                val payload = event.toAndroidDragEvent().localState as? DragPayload ?: return false
                vm.dropPaths(payload.paths, f)
                return true
            }
            override fun onEntered(event: DragAndDropEvent) { dropHover = true }
            override fun onExited(event: DragAndDropEvent) { dropHover = false }
            override fun onEnded(event: DragAndDropEvent) { dropHover = false }
        }
    }
    fun open() {
        if (!exists) s.message = "«${f.name}» ya no existe"
        else if (isDir) vm.navigate(f)
        else vm.open(FileOps.toItem(f))
    }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (dropHover) focusBg else if (vm.currentDir?.path == path) selectionBg else Color.Transparent)
                .then(
                    if (isDir && exists) Modifier.dragAndDropTarget(shouldStartDragAndDrop = { true }, target = rowTarget)
                    else Modifier
                )
                .pointerInput(path) {
                    // Clic derecho del ratón: menú
                    awaitPointerEventScope {
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
                                e.changes.forEach { it.consume() }
                                menu = true
                            }
                        }
                    }
                }
                .combinedClickable(onClick = { open() }, onLongClick = { menu = true })
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .alpha(if (exists) 1f else 0.45f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(iconFor(cat), null, tint = colorFor(cat), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(f.name.ifEmpty { path }, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (exists) (f.parent ?: "") else "No encontrado",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("Abrir") }, leadingIcon = { Icon(Icons.Filled.FolderOpen, null) }, onClick = { menu = false; open() })
            if (exists) {
                val dir = if (isDir) f else f.parentFile
                if (dir != null) {
                    DropdownMenuItem(
                        text = { Text(if (isDir) "Abrir en nueva pestaña" else "Abrir ubicación en nueva pestaña") },
                        leadingIcon = { Icon(Icons.Filled.Tab, null) },
                        onClick = { menu = false; vm.openInNewTab(dir, if (isDir) null else path) },
                    )
                    DropdownMenuItem(
                        text = { Text(if (isDir) "Abrir en el otro panel" else "Abrir ubicación en el otro panel") },
                        leadingIcon = { Icon(Icons.Filled.VerticalSplit, null) },
                        onClick = { menu = false; vm.openInOtherPane(dir, if (isDir) null else path) },
                    )
                    if (!isDir) {
                        DropdownMenuItem(
                            text = { Text("Abrir ubicación del archivo") },
                            leadingIcon = { Icon(Icons.Filled.FolderOpen, null) },
                            onClick = { menu = false; vm.navigate(dir, select = path) },
                        )
                    }
                }
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("Subir") }, leadingIcon = { Icon(Icons.Filled.ArrowUpward, null) }, onClick = { s.moveFavorite(path, -1) })
            DropdownMenuItem(text = { Text("Bajar") }, leadingIcon = { Icon(Icons.Filled.ArrowDownward, null) }, onClick = { s.moveFavorite(path, 1) })
            DropdownMenuItem(
                text = { Text("Quitar de Favoritos") },
                leadingIcon = { Icon(Icons.Filled.Close, null) },
                onClick = { menu = false; s.removeFavorite(path) },
            )
        }
    }
}
