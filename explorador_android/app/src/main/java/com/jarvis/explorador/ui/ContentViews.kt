package com.jarvis.explorador.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import com.jarvis.explorador.data.Thumbnails
import kotlin.math.abs
import android.os.SystemClock
import android.view.View
import androidx.compose.foundation.draganddrop.DragAndDropSourceScope
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import com.jarvis.explorador.data.FileTypes
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.jarvis.explorador.data.Category
import com.jarvis.explorador.data.FileItem
import com.jarvis.explorador.data.Fmt
import com.jarvis.explorador.data.GroupBy
import com.jarvis.explorador.data.ItemGroup
import com.jarvis.explorador.data.SortField
import com.jarvis.explorador.data.ViewMode
import java.io.File

/** Petición de menú contextual: elemento (o fondo de la carpeta si es null) y posición. */
private data class MenuReq(val item: FileItem?, val pos: Offset)

private class ItemCallbacks(
    val vm: ExplorerTab,
    val dialog: (DialogReq) -> Unit,
    val onInteract: () -> Unit,
    val openMenu: (FileItem) -> Unit,
) {
    /** Evita que el toque que suelta una pulsación larga cuente también como clic. */
    var suppressClickUntil = 0L
}

@Composable
fun ContentArea(vm: ExplorerTab, dialog: (DialogReq) -> Unit, onInteract: () -> Unit) {
    var menu by remember { mutableStateOf<MenuReq?>(null) }
    var lastDown by remember { mutableStateOf(Offset.Zero) }
    var area by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var marquee by remember { mutableStateOf<Rect?>(null) }
    val haptic = LocalHapticFeedback.current
    val cb = remember(vm) {
        ItemCallbacks(vm, dialog, onInteract) { item ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (!vm.selectionMode) {
                // Mantener pulsado: selecciona y muestra las casillas para seguir marcando.
                vm.setSelectionModeOn(true)
                vm.selectOnly(item)
            } else {
                // Ya en modo selección: menú con las acciones para todo lo seleccionado.
                vm.onLongPress(item)
                menu = MenuReq(item, lastDown)
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { area = it }
            // Clic derecho (ratón / botón del S Pen): menú contextual; arrastrar con clic derecho selecciona varios.
            .pointerInput(vm) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val toRoot = { p: Offset -> area?.localToRoot(p) ?: p }
                        // Ctrl + rueda del ratón: cambiar tamaño de iconos / vista
                        if (e.type == PointerEventType.Scroll && e.keyboardModifiers.isCtrlPressed) {
                            val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                            if (dy != 0f) { vm.s.zoomBy(if (dy < 0) 1.12f else 0.89f); vm.s.zoomEnd() }
                            e.changes.forEach { it.consume() }
                            continue
                        }
                        if (e.type != PointerEventType.Press) continue
                        val ch = e.changes.firstOrNull() ?: continue
                        lastDown = ch.position
                        // Ratón, botón principal: Ctrl+clic, Mayús+clic y selección con recuadro
                        if (ch.type == PointerType.Mouse && e.buttons.isPrimaryPressed) {
                            val mods = e.keyboardModifiers
                            val hitPath = vm.hit(toRoot(ch.position))
                            if (hitPath != null && (mods.isCtrlPressed || mods.isShiftPressed)) {
                                e.changes.forEach { it.consume() }
                                onInteract()
                                val item = vm.currentItems.firstOrNull { it.path == hitPath }
                                if (item != null) {
                                    if (mods.isShiftPressed) vm.selectRange(vm.focused?.path ?: hitPath, hitPath) else vm.toggle(item)
                                }
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    ev.changes.forEach { it.consume() }
                                    if (ev.type == PointerEventType.Release || !ev.buttons.isPrimaryPressed) break
                                }
                                continue
                            }
                            if (hitPath == null) {
                                e.changes.forEach { it.consume() }
                                onInteract()
                                val base = if (mods.isCtrlPressed) vm.selection else emptySet()
                                val start = ch.position
                                var moved = false
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    val c = ev.changes.firstOrNull() ?: break
                                    c.consume()
                                    if (ev.type == PointerEventType.Release || !ev.buttons.isPrimaryPressed) break
                                    if (!moved && (c.position - start).getDistance() > viewConfiguration.touchSlop) moved = true
                                    if (moved) {
                                        val r = Rect(
                                            minOf(start.x, c.position.x), minOf(start.y, c.position.y),
                                            maxOf(start.x, c.position.x), maxOf(start.y, c.position.y),
                                        )
                                        marquee = r
                                        val rr = Rect(toRoot(r.topLeft), toRoot(r.bottomRight))
                                        vm.setSelectionPaths(base + vm.pathsIn(rr))
                                    }
                                }
                                marquee = null
                                if (!moved && !mods.isCtrlPressed) vm.clearSelection()
                                continue
                            }
                        }
                        if (!e.buttons.isSecondaryPressed) continue
                        e.changes.forEach { it.consume() }
                        onInteract()
                        val start = vm.hit(toRoot(ch.position))
                        var moved = false
                        var last = ch.position
                        while (true) {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull() ?: break
                            c.consume()
                            last = c.position
                            if (ev.type == PointerEventType.Release || !ev.buttons.isSecondaryPressed) break
                            val k = vm.hit(toRoot(c.position))
                            if (start != null && k != null && (k != start || moved)) {
                                moved = moved || k != start
                                vm.selectRange(start, k)
                            }
                        }
                        val item = start?.let { p -> vm.currentItems.firstOrNull { it.path == p } }
                        if (!moved) {
                            if (item == null) vm.clearSelection() else if (item.path !in vm.selection) vm.selectOnly(item)
                        }
                        menu = MenuReq(if (moved) vm.focused ?: item else item, last)
                    }
                }
            }
            // Zoom con dos dedos: tamaño de iconos y paso entre Detalles / Mosaicos / Iconos
            .pointerInput(vm) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var zooming = false
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        if (ev.changes.count { it.pressed } >= 2) {
                            val z = ev.calculateZoom()
                            if (zooming || abs(z - 1f) > 0.01f) {
                                zooming = true
                                if (z != 1f) vm.s.zoomBy(z)
                                ev.changes.forEach { it.consume() }
                            }
                        } else if (zooming) {
                            ev.changes.forEach { it.consume() }
                        }
                    } while (ev.changes.any { it.pressed })
                    if (zooming) vm.s.zoomEnd()
                }
            }
            .pointerInput(vm) {
                detectTapGestures(
                    onTap = { vm.clearSelection(); onInteract() },
                    onLongPress = { p -> vm.clearSelection(); menu = MenuReq(null, p) },
                )
            }
    ) {
        when {
            vm.loading && vm.currentItems.isEmpty() ->
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            vm.error != null -> CenterMessage(vm.error!!)
            vm.currentItems.isEmpty() && !vm.searching -> CenterMessage(
                when {
                    vm.searchResults != null -> "No hay elementos que coincidan con la búsqueda."
                    vm.filter.isNotBlank() -> "Ningún elemento coincide con «${vm.filter}».\nPulsa la lupa para buscar también en subcarpetas."
                    else -> "Esta carpeta está vacía."
                }
            )
            else -> when (vm.viewMode) {
                ViewMode.DETAILS -> DetailsView(cb)
                ViewMode.LIST -> GridItems(cb, 250.dp) { ListCell(it, cb) }
                ViewMode.TILES -> GridItems(cb, 300.dp) { TileCell(it, cb) }
                ViewMode.MEDIUM_ICONS, ViewMode.LARGE_ICONS -> {
                    val sz = vm.s.iconSize
                    GridItems(cb, (sz + 36f).dp) { IconCell(it, cb, sz.dp) }
                }
            }
        }
        marquee?.let { r ->
            val c = MaterialTheme.colorScheme.primary
            Canvas(Modifier.fillMaxSize()) {
                drawRect(c.copy(alpha = 0.14f), r.topLeft, r.size)
                drawRect(c, r.topLeft, r.size, style = Stroke(1.dp.toPx()))
            }
        }
        menu?.let { m ->
            Box(Modifier.offset { IntOffset(m.pos.x.roundToInt(), m.pos.y.roundToInt()) }.size(1.dp)) {
                DropdownMenu(expanded = true, onDismissRequest = { menu = null }) {
                    val close = { menu = null }
                    if (m.item != null) ItemMenuItems(m.item, vm, dialog, close)
                    else BackgroundMenuItems(vm, dialog, close)
                }
            }
        }
    }
}

@Composable
private fun CenterMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.itemGestures(item: FileItem, cb: ItemCallbacks): Modifier {
    val vm = cb.vm
    val singleTapOpens = item.isDir && vm.tapOpensFolders && !vm.selectionMode
    val startDrag: DragAndDropSourceScope.() -> Unit = {
        val (clip, payload) = vm.dragData(item)
        startTransfer(DragAndDropTransferData(clip, payload, View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ))
    }
    return this
        .onGloballyPositioned { vm.rowCoords[item.path] = it }
        .combinedClickable(
            onClick = {
                if (SystemClock.uptimeMillis() > cb.suppressClickUntil) { cb.onInteract(); vm.onTap(item) }
            },
            onDoubleClick = if (singleTapOpens) null else ({ vm.onDoubleTap(item) }),
        )
        // Arrastrar a otro panel o a otra app: ratón = arrastrar; táctil = mantener pulsado y mover.
        // Mantener pulsado y soltar sin mover = menú contextual.
        .dragAndDropSource {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                if (down.type == PointerType.Mouse) {
                    val drag = awaitTouchSlopOrCancellation(down.id) { ch, _ -> ch.consume() }
                    if (drag != null) startDrag()
                } else {
                    val lp = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    cb.suppressClickUntil = SystemClock.uptimeMillis() + 60_000
                    lp.consume()
                    var dragging = false
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) { c.consume(); break }
                        if ((c.position - lp.position).getDistance() > viewConfiguration.touchSlop) {
                            dragging = true
                            c.consume()
                            break
                        }
                        c.consume()
                    }
                    cb.suppressClickUntil = SystemClock.uptimeMillis() + 400
                    if (dragging) startDrag() else cb.openMenu(item)
                }
            }
        }
}

@Composable
private fun rowBackground(item: FileItem, vm: ExplorerTab): Color = when {
    item.path in vm.selection && vm.focused?.path == item.path -> focusBg
    item.path in vm.selection -> selectionBg
    else -> Color.Transparent
}

private fun itemAlpha(item: FileItem, vm: ExplorerTab): Float = when {
    vm.clipCut && item.path in vm.clipboard -> 0.45f
    item.hidden -> 0.6f
    else -> 1f
}

// ======================= Detalles =======================

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailsView(cb: ItemCallbacks) {
    val vm = cb.vm
    val state = rememberLazyListState()
    val grouped = vm.groupBy != GroupBy.NONE
    val rowH = vm.density.rowDp.dp

    // Mantener visible el elemento enfocado (navegación con teclado).
    LaunchedEffect(vm.focused?.path) {
        val target = vm.focused?.path ?: return@LaunchedEffect
        var idx = 0
        var found = -1
        for (g in vm.groups) {
            if (grouped) idx++
            if (grouped && g.key in vm.collapsed) continue
            val i = g.items.indexOfFirst { it.path == target }
            if (i >= 0) { found = idx + i; break }
            idx += g.items.size
        }
        if (found >= 0) {
            val info = state.layoutInfo.visibleItemsInfo
            val first = info.firstOrNull()?.index ?: 0
            val last = info.lastOrNull()?.index ?: 0
            if (found <= first || found >= last) state.scrollToItem((found - 2).coerceAtLeast(0))
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
    // Columnas que caben: el Nombre siempre visible (mín. 160 dp); se ocultan Tipo, Ubicación, Fecha y Tamaño.
    val cols = remember(maxWidth, vm.searchResults != null, vm.showColDate, vm.showColType, vm.showColSize, vm.colDate, vm.colType, vm.colSize, vm.colLocation, vm.selectionMode) {
        var loc = vm.searchResults != null
        var date = vm.showColDate
        var type = vm.showColType
        var size = vm.showColSize
        val avail = maxWidth.value - 48f - (if (vm.selectionMode) 30f else 0f)
        fun need() = 160f + (if (loc) vm.colLocation else 0f) + (if (date) vm.colDate else 0f) +
            (if (type) vm.colType else 0f) + (if (size) vm.colSize else 0f)
        if (need() > avail) type = false
        if (need() > avail) loc = false
        if (need() > avail) date = false
        if (need() > avail) size = false
        Cols(loc, date, type, size)
    }
    Column(Modifier.fillMaxSize()) {
        DetailsHeader(vm, cols)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            vm.groups.forEach { g ->
                if (grouped) {
                    stickyHeader(key = "h:" + g.key, contentType = "header") {
                        GroupHeader(g, g.key in vm.collapsed) { vm.toggleGroup(g.key) }
                    }
                }
                if (!grouped || g.key !in vm.collapsed) {
                    items(g.items, key = { it.path }, contentType = { "row" }) { item ->
                        DetailsRow(item, cb, rowH, cols)
                    }
                }
            }
        }
    }
    }
}

private data class Cols(val location: Boolean, val date: Boolean, val type: Boolean, val size: Boolean)

@Composable
private fun DetailsHeader(vm: ExplorerTab, cols: Cols) {
    Row(
        Modifier.fillMaxWidth().height(32.dp).background(MaterialTheme.colorScheme.surface).padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (vm.selectionMode) {
            Box(Modifier.width(30.dp).fillMaxHeight().clickable {
                if (vm.selection.size == vm.visibleItems.size) vm.clearSelection() else vm.selectAll()
            }, contentAlignment = Alignment.CenterStart) {
                Icon(
                    if (vm.selection.isNotEmpty() && vm.selection.size == vm.visibleItems.size) Icons.Filled.CheckBox
                    else Icons.Filled.CheckBoxOutlineBlank,
                    "Seleccionar todo", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        HeaderCell(vm, SortField.NAME, Modifier.weight(1f), resizable = false)
        if (cols.location) HeaderCell(vm, SortField.LOCATION, Modifier.width(vm.colLocation.dp))
        if (cols.date) HeaderCell(vm, SortField.DATE, Modifier.width(vm.colDate.dp))
        if (cols.type) HeaderCell(vm, SortField.TYPE, Modifier.width(vm.colType.dp))
        if (cols.size) HeaderCell(vm, SortField.SIZE, Modifier.width(vm.colSize.dp), alignEnd = true)
        Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun HeaderCell(
    vm: ExplorerTab,
    field: SortField,
    modifier: Modifier,
    resizable: Boolean = true,
    alignEnd: Boolean = false,
) {
    val density = LocalDensity.current
    val active = vm.sortField == field
    val drag = rememberDraggableState { px -> vm.resizeColumn(field, -with(density) { px.toDp().value }) }
    Row(modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
        if (resizable) {
            // Asa para redimensionar (arrastrar hacia la izquierda ensancha la columna).
            Box(
                Modifier.width(10.dp).fillMaxHeight().draggable(drag, Orientation.Horizontal),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(1.dp).height(18.dp).background(MaterialTheme.colorScheme.outlineVariant))
            }
        }
        Row(
            Modifier.weight(1f).fillMaxHeight().clickable { vm.sortBy(field) }.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
        ) {
            Text(
                field.label,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (active) {
                Icon(
                    if (vm.sortAsc) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown, null,
                    Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun DetailsRow(item: FileItem, cb: ItemCallbacks, rowH: Dp, cols: Cols) {
    val vm = cb.vm
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    val cell = TextStyle(fontSize = 13.sp, color = secondary)
    val iconSize = if (rowH < 32.dp) 18.dp else 22.dp
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .height(rowH)
                .padding(horizontal = 4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(rowBackground(item, vm))
                .itemGestures(item, cb)
                .padding(start = 6.dp, end = 4.dp)
                .alpha(itemAlpha(item, vm)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (vm.selectionMode) SelectBox(item.path in vm.selection, Modifier.width(30.dp))
            Icon(iconFor(item.category), null, tint = colorFor(item.category), modifier = Modifier.size(iconSize))
            Spacer(Modifier.width(8.dp))
            Text(
                item.name,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (cols.location) {
                Text(
                    item.parent, style = cell, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(vm.colLocation.dp).padding(horizontal = 12.dp),
                )
            }
            if (cols.date) {
                Text(Fmt.date(item.lastModified), style = cell, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(vm.colDate.dp).padding(horizontal = 14.dp))
            }
            if (cols.type) {
                Text(item.typeName, style = cell, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(vm.colType.dp).padding(horizontal = 14.dp))
            }
            if (cols.size) {
                Text(if (item.isDir) "" else Fmt.size(item.size), style = cell, maxLines = 1, textAlign = TextAlign.End,
                    modifier = Modifier.width(vm.colSize.dp).padding(start = 14.dp, end = 4.dp))
            }
        }
    }
}

@Composable
private fun SelectBox(checked: Boolean, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        Icon(
            if (checked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, null,
            Modifier.size(18.dp),
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun GroupHeader(g: ItemGroup, collapsed: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (collapsed) Icons.Filled.ChevronRight else Icons.Filled.ExpandMore, null,
            Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "${g.label} (${g.items.size})", fontSize = 13.sp, fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(10.dp))
        HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

// ======================= Lista / Mosaicos / Iconos =======================

@Composable
private fun GridItems(cb: ItemCallbacks, minCell: Dp, cell: @Composable (FileItem) -> Unit) {
    val vm = cb.vm
    val grouped = vm.groupBy != GroupBy.NONE
    val state = rememberLazyGridState()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minCell),
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(6.dp),
    ) {
        vm.groups.forEach { g ->
            if (grouped) {
                item(key = "h:" + g.key, span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                    GroupHeader(g, g.key in vm.collapsed) { vm.toggleGroup(g.key) }
                }
            }
            if (!grouped || g.key !in vm.collapsed) {
                items(g.items, key = { it.path }, contentType = { "cell" }) { cell(it) }
            }
        }
    }
}

@Composable
private fun ListCell(item: FileItem, cb: ItemCallbacks) {
    val vm = cb.vm
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .height(vm.density.rowDp.dp)
                .padding(1.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(rowBackground(item, vm))
                .itemGestures(item, cb)
                .padding(horizontal = 6.dp)
                .alpha(itemAlpha(item, vm)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (vm.selectionMode) SelectBox(item.path in vm.selection, Modifier.width(28.dp))
            Icon(iconFor(item.category), null, tint = colorFor(item.category), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(item.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TileCell(item: FileItem, cb: ItemCallbacks) {
    val vm = cb.vm
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(2.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(rowBackground(item, vm))
                .itemGestures(item, cb)
                .padding(6.dp)
                .alpha(itemAlpha(item, vm)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (vm.selectionMode) SelectBox(item.path in vm.selection, Modifier.width(26.dp))
            Thumb(item, 52.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.typeName, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(
                    if (item.isDir) Fmt.date(item.lastModified) else Fmt.size(item.size),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun IconCell(item: FileItem, cb: ItemCallbacks, size: Dp) {
    val vm = cb.vm
    Box {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(3.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(rowBackground(item, vm))
                .itemGestures(item, cb)
                .padding(6.dp)
                .alpha(itemAlpha(item, vm)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                Thumb(item, size)
                if (vm.selectionMode) {
                    SelectBox(item.path in vm.selection, Modifier.align(Alignment.TopStart))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                item.name, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, lineHeight = 15.sp,
            )
        }
    }
}

/** Miniatura: fotos y vídeos (Coil), documentos (contenido de PDF/Word/Excel/PowerPoint/texto), APK y audio. */
@Composable
fun Thumb(item: FileItem, size: Dp) {
    val showImage = item.category == Category.IMAGE || item.category == Category.VIDEO
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val docBmp = if (!showImage && Thumbnails.supports(item)) {
        val v by produceState(Thumbnails.cached(item, px), item.path, item.lastModified, px) {
            if (value == null) value = Thumbnails.load(ctx, item, px)
        }
        v
    } else null
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (docBmp != null) {
            val img = remember(docBmp) { docBmp.asImageBitmap() }
            Image(img, item.name, contentScale = ContentScale.Fit, modifier = Modifier.size(size))
            if (Thumbnails.isPage(item) && size >= 40.dp) {
                // Insignia del tipo de archivo, como en Windows
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size((size * 0.3f).coerceIn(14.dp, 30.dp))
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(iconFor(item.category), null, tint = colorFor(item.category), modifier = Modifier.fillMaxSize(0.85f))
                }
            }
        } else {
            Icon(
                iconFor(item.category), null, tint = colorFor(item.category).copy(alpha = if (showImage) 0.35f else 1f),
                modifier = Modifier.size(size * 0.8f),
            )
            if (showImage) {
                val req = remember(item.path, item.lastModified, px) {
                    ImageRequest.Builder(ctx)
                        .data(File(item.path))
                        .size(px)
                        .memoryCacheKey("${item.path}#${item.lastModified}#$px")
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size).clip(RoundedCornerShape(4.dp)),
                )
                if (item.category == Category.VIDEO) {
                    Icon(
                        Icons.Filled.PlayCircle, null, tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size((size * 0.3f).coerceAtLeast(14.dp)),
                    )
                }
            }
        }
    }
}

// ======================= Menú contextual =======================

@Composable
private fun ItemMenuItems(item: FileItem, vm: ExplorerTab, dialog: (DialogReq) -> Unit, close: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val sel = vm.selectedItems().ifEmpty { listOf(item) }
    val multi = sel.size > 1
    val files = sel.filter { !it.isDir }
    val dual = vm.s.isDual()
    if (multi) {
        Text(
            "${sel.size} elementos seleccionados", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
    } else {
        MenuEntry(if (item.isDir) Icons.Filled.FolderOpen else Icons.AutoMirrored.Filled.OpenInNew, "Abrir") { close(); vm.open(item) }
        if (!item.isDir) {
            MenuEntry(Icons.Filled.Apps, "Abrir con…") { close(); vm.openWith(item) }
            if (FileTypes.isTextPreviewable(item.category) || item.extension.isEmpty() || item.size < 512 * 1024) {
                MenuEntry(Icons.Filled.Edit, "Editar en una pestaña") { close(); vm.edit(item) }
            }
        }
    }
    if (vm.searchResults != null && !multi) {
        HorizontalDivider()
        MenuEntry(Icons.Filled.FolderOpen, "Abrir ubicación del archivo") { close(); vm.openLocation(item) }
        MenuEntry(Icons.Filled.Tab, "Abrir ubicación en nueva pestaña") { close(); vm.openInNewTab(File(item.parent), item.path) }
        MenuEntry(Icons.Filled.VerticalSplit, "Abrir ubicación en el otro panel") { close(); vm.openInOtherPane(File(item.parent), item.path) }
        MenuEntry(Icons.Filled.OpenInBrowser, "Abrir ubicación en nueva ventana") { close(); vm.openInNewWindow(File(item.parent)) }
    }
    if (item.isDir && !multi) {
        HorizontalDivider()
        MenuEntry(Icons.Filled.Tab, "Abrir en nueva pestaña") { close(); vm.openInNewTab(File(item.path)) }
        MenuEntry(Icons.Filled.VerticalSplit, "Abrir en el otro panel") { close(); vm.openInOtherPane(File(item.path)) }
        MenuEntry(Icons.Filled.OpenInBrowser, "Abrir en nueva ventana") { close(); vm.openInNewWindow(File(item.path)) }
    }
    HorizontalDivider()
    MenuEntry(Icons.Filled.ContentCut, "Cortar") { close(); vm.copySelection(true) }
    MenuEntry(Icons.Filled.ContentCopy, "Copiar") { close(); vm.copySelection(false) }
    if (dual) {
        MenuEntry(Icons.Filled.FileCopy, "Copiar al otro panel") { close(); vm.s.transferToOther(sel.map { it.file }, false) }
        MenuEntry(Icons.Filled.DriveFileMove, "Mover al otro panel") { close(); vm.s.transferToOther(sel.map { it.file }, true) }
    }
    MenuEntry(Icons.Filled.DriveFileMove, "Mover a…") { close(); dialog(DialogReq.PickFolder(sel, move = true)) }
    MenuEntry(Icons.Filled.FileCopy, "Copiar a…") { close(); dialog(DialogReq.PickFolder(sel, move = false)) }
    if (!multi) MenuEntry(Icons.Filled.DriveFileRenameOutline, "Cambiar nombre") { close(); dialog(DialogReq.Rename(item)) }
    MenuEntry(Icons.Filled.Delete, "Eliminar") { close(); dialog(DialogReq.Delete(sel)) }
    HorizontalDivider()
    if (files.isNotEmpty()) MenuEntry(Icons.Filled.Share, "Compartir") { close(); vm.share(files) }
    MenuEntry(Icons.Filled.FolderZip, "Comprimir en ZIP") { close(); vm.compress(sel) }
    if (!multi && item.extension == "zip") MenuEntry(Icons.Filled.Unarchive, "Extraer todo") { close(); vm.extract(item) }
    if (vm.s.favorites.isNotEmpty()) {
        MenuEntry(Icons.Filled.Bookmark, "Copiar o mover a un favorito…") { close(); dialog(DialogReq.ToFavorite(sel)) }
    }
    MenuEntry(Icons.Filled.Star, "Añadir a Favoritos") { close(); vm.addFavorites(sel.map { it.path }) }
    if (!multi && item.isDir) MenuEntry(Icons.Filled.PushPin, "Anclar a Acceso rápido") { close(); vm.pin(item.path) }
    MenuEntry(Icons.Filled.Link, if (multi) "Copiar rutas" else "Copiar ruta") {
        close(); clipboard.setText(AnnotatedString(sel.joinToString("\n") { it.path }))
    }
    MenuEntry(Icons.Filled.Info, "Propiedades") { close(); vm.showPreviewFor(item) }
}

@Composable
private fun BackgroundMenuItems(vm: ExplorerTab, dialog: (DialogReq) -> Unit, close: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val dir = vm.currentDir
    if (vm.clipboard.isNotEmpty()) {
        MenuEntry(Icons.Filled.ContentPaste, "Pegar (${vm.clipboard.size})") { close(); vm.paste() }
        HorizontalDivider()
    }
    MenuEntry(Icons.Filled.CreateNewFolder, "Nueva carpeta") { close(); dialog(DialogReq.NewFolder) }
    MenuEntry(Icons.Filled.Description, "Nuevo documento de texto") { close(); vm.newTextFile() }
    HorizontalDivider()
    MenuEntry(Icons.Filled.SelectAll, "Seleccionar todo") { close(); vm.selectAll() }
    MenuEntry(Icons.Filled.Refresh, "Actualizar") { close(); vm.refresh() }
    if (dir != null) {
        HorizontalDivider()
        MenuEntry(Icons.Filled.Tab, "Abrir carpeta en nueva pestaña") { close(); vm.openInNewTab(dir) }
        MenuEntry(Icons.Filled.VerticalSplit, "Abrir carpeta en el otro panel") { close(); vm.openInOtherPane(dir) }
        MenuEntry(Icons.Filled.Star, "Añadir carpeta a Favoritos") { close(); vm.addFavorites(listOf(dir.path)) }
        MenuEntry(Icons.Filled.PushPin, "Anclar a Acceso rápido") { close(); vm.pin(dir.path) }
        MenuEntry(Icons.Filled.Link, "Copiar ruta de la carpeta") { close(); clipboard.setText(AnnotatedString(dir.path)) }
    }
}

@Composable
private fun MenuEntry(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, fontSize = 14.sp) },
        leadingIcon = { Icon(icon, null, Modifier.size(20.dp)) },
        onClick = onClick,
        modifier = Modifier.height(40.dp),
    )
}
