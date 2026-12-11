package com.jarvis.explorador.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.webkit.MimeTypeMap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.explorador.data.FileOps
import com.jarvis.explorador.data.FileTypes
import com.jarvis.explorador.data.Fmt
import com.jarvis.explorador.data.NaturalOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Carpeta de una app de nube (Google Drive, OneDrive, Dropbox…) concedida con el selector de Android. */
data class CloudRoot(val label: String, val uri: String)

data class CloudItem(
    val docId: String,
    val uri: Uri,
    val name: String,
    val mime: String,
    val size: Long,
    val modified: Long,
    val flags: Int,
) {
    val isDir get() = mime == Document.MIME_TYPE_DIR
    val ext get() = if (isDir) "" else name.substringAfterLast('.', "").lowercase()
    val canDelete get() = flags and Document.FLAG_SUPPORTS_DELETE != 0
    val canRename get() = flags and Document.FLAG_SUPPORTS_RENAME != 0
}

fun cloudProviderName(authority: String?): String = when {
    authority == null -> "Nube"
    authority.contains("com.google.android.apps.docs") -> "Google Drive"
    authority.contains("skydrive", true) || authority.contains("onedrive", true) -> "OneDrive"
    authority.contains("dropbox", true) -> "Dropbox"
    authority.contains("box.android", true) -> "Box"
    authority == "com.android.externalstorage.documents" -> "Almacenamiento"
    else -> authority.substringAfterLast('.').replaceFirstChar { it.uppercase() }
}

private var cloudCounter = 0

/**
 * Una pestaña que explora una carpeta de nube. Todo pasa por la app de la nube instalada
 * (su cuenta y su conexión): el Explorador no necesita permiso de Internet.
 */
class CloudTab(val s: Shared, val root: CloudRoot) {
    val id = ++cloudCounter
    private val tree = Uri.parse(root.uri)
    private val cr get() = s.app.contentResolver
    val stack = mutableStateListOf<Pair<String, String>>()
    var items by mutableStateOf<List<CloudItem>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var selection by mutableStateOf<Set<String>>(emptySet())
    var tick by mutableIntStateOf(0); private set

    init {
        val rootId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull()
        if (rootId != null) stack.add(rootId to root.label) else error = "Ubicación no válida"
        load()
    }

    val title get() = stack.lastOrNull()?.second ?: root.label
    private val dirId get() = stack.last().first
    private fun dirUri(id: String = dirId) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    private fun query(dir: String): Pair<List<CloudItem>, Boolean> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir)
        val cols = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
        )
        val out = ArrayList<CloudItem>()
        var stillLoading = false
        cr.query(childrenUri, cols, null, null, null)?.use { c ->
            stillLoading = c.extras?.getBoolean(DocumentsContract.EXTRA_LOADING) == true
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                out += CloudItem(
                    docId = id,
                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, id),
                    name = c.getString(1) ?: id,
                    mime = c.getString(2) ?: "application/octet-stream",
                    size = if (c.isNull(3)) 0L else c.getLong(3),
                    modified = if (c.isNull(4)) 0L else c.getLong(4),
                    flags = if (c.isNull(5)) 0 else c.getInt(5),
                )
            }
        } ?: throw IllegalStateException("La app de la nube no responde. ¿Sigue instalada y con la sesión iniciada?")
        return out to stillLoading
    }

    fun load() {
        if (stack.isEmpty()) return
        val dir = dirId
        s.scope.launch {
            loading = true
            error = null
            var tries = 0
            while (true) {
                val r = withContext(Dispatchers.IO) { runCatching { query(dir) } }
                r.onSuccess { (list, more) ->
                    val folders = compareBy<CloudItem> { if (s.foldersLast) it.isDir else !it.isDir }
                    items = list.sortedWith(folders.thenBy(NaturalOrder) { it.name })
                    if (more && tries++ < 8) { delay(1200); return@onSuccess }
                    loading = false
                }.onFailure {
                    error = it.message ?: "No se pudo leer la carpeta de la nube"
                    loading = false
                }
                if (!loading || dir != dirId) break
            }
            loading = false
            selection = selection.filterTo(HashSet()) { k -> items.any { it.docId == k } }
        }
    }

    fun open(item: CloudItem) {
        if (item.isDir) {
            stack.add(item.docId to item.name)
            selection = emptySet()
            load()
        } else {
            try {
                val i = Intent(Intent.ACTION_VIEW).setDataAndType(item.uri, item.mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                s.app.startActivity(Intent.createChooser(i, "Abrir «${item.name}» con").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                s.message = "No se pudo abrir: ${e.message}"
            }
        }
    }

    fun goTo(index: Int) {
        if (index !in stack.indices || index == stack.lastIndex) return
        while (stack.size > index + 1) stack.removeAt(stack.lastIndex)
        selection = emptySet()
        load()
    }

    fun up() = goTo(stack.lastIndex - 1)

    fun toggle(item: CloudItem) {
        selection = if (item.docId in selection) selection - item.docId else selection + item.docId
    }

    fun selected() = items.filter { it.docId in selection }

    private fun copyDocTo(item: CloudItem, dest: File, depth: Int = 0) {
        if (depth > 32) throw IllegalStateException("Demasiados niveles de carpetas en la nube")
        if (item.isDir) {
            val dir = FileOps.uniqueChild(dest, item.name)
            dir.mkdirs()
            query(item.docId).first.forEach { copyDocTo(it, dir, depth + 1) }
        } else {
            val target = FileOps.uniqueChild(dest, item.name)
            cr.openInputStream(item.uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
                ?: throw IllegalStateException("No se pudo descargar «${item.name}»")
        }
    }

    /** Descarga (copia) elementos de la nube a una carpeta de la tablet. */
    fun download(list: List<CloudItem>, dest: File) {
        if (list.isEmpty()) return
        s.runOp("Descargando ${list.size} elemento(s) de ${cloudProviderName(tree.authority)}…") {
            list.forEach { copyDocTo(it, dest) }
            "${list.size} elemento(s) copiados a «${dest.name}»"
        }
    }

    private fun uploadFile(f: File, parent: Uri, depth: Int = 0) {
        if (depth > 32) throw IllegalStateException("Demasiados niveles de carpetas")
        if (java.nio.file.Files.isSymbolicLink(f.toPath())) return // nunca seguir enlaces simbólicos
        if (f.isDirectory) {
            val d = DocumentsContract.createDocument(cr, parent, Document.MIME_TYPE_DIR, FileOps.safeName(f.name))
                ?: throw IllegalStateException("No se pudo crear la carpeta «${f.name}» en la nube")
            f.listFiles()?.forEach { uploadFile(it, d, depth + 1) }
        } else {
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "application/octet-stream"
            val doc = DocumentsContract.createDocument(cr, parent, mime, FileOps.safeName(f.name))
                ?: throw IllegalStateException("No se pudo crear «${f.name}» en la nube")
            cr.openOutputStream(doc, "w")?.use { out -> f.inputStream().use { it.copyTo(out) } }
                ?: throw IllegalStateException("No se pudo escribir «${f.name}»")
        }
    }

    /** Sube (copia) archivos o carpetas de la tablet a la carpeta actual de la nube. */
    fun upload(files: List<File>) {
        val target = dirUri()
        val list = files.filter { it.exists() }
        if (list.isEmpty()) return
        s.runOp("Subiendo ${list.size} elemento(s) a ${cloudProviderName(tree.authority)}…") {
            list.forEach { uploadFile(it, target) }
            withContext(Dispatchers.Main) { load() }
            "${list.size} elemento(s) subidos a «$title»"
        }
    }

    fun newFolder(name: String) {
        s.runOp("Creando carpeta…") {
            DocumentsContract.createDocument(cr, dirUri(), Document.MIME_TYPE_DIR, FileOps.safeName(name))
                ?: throw IllegalStateException("La nube no permitió crear la carpeta")
            withContext(Dispatchers.Main) { load() }
            "Carpeta «${name.trim()}» creada"
        }
    }

    fun rename(item: CloudItem, name: String) {
        s.runOp("Cambiando nombre…") {
            DocumentsContract.renameDocument(cr, item.uri, FileOps.safeName(name))
                ?: throw IllegalStateException("La nube no permitió cambiar el nombre")
            withContext(Dispatchers.Main) { load() }
            "Nombre cambiado a «${name.trim()}»"
        }
    }

    fun delete(list: List<CloudItem>) {
        s.runOp("Eliminando ${list.size} elemento(s) de la nube…") {
            list.forEach {
                if (!DocumentsContract.deleteDocument(cr, it.uri)) throw IllegalStateException("No se pudo eliminar «${it.name}»")
            }
            withContext(Dispatchers.Main) { selection = emptySet(); load() }
            "${list.size} elemento(s) eliminado(s)"
        }
    }

    fun share(list: List<CloudItem>) {
        val files = list.filter { !it.isDir }
        if (files.isEmpty()) return
        try {
            val i = if (files.size == 1) Intent(Intent.ACTION_SEND).setType(files[0].mime).putExtra(Intent.EXTRA_STREAM, files[0].uri)
            else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(files.map { it.uri }))
            i.clipData = ClipData.newRawUri("", files[0].uri).apply { files.drop(1).forEach { addItem(ClipData.Item(it.uri)) } }
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            s.app.startActivity(Intent.createChooser(i, "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            s.message = "No se pudo compartir: ${e.message}"
        }
    }
}

// ======================= Vista =======================

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CloudView(c: CloudTab, localDir: File?, modifier: Modifier = Modifier) {
    val s = c.s
    var dialog by remember { mutableStateOf<String?>(null) } // "new", "rename", "delete"
    var hover by remember { mutableStateOf(false) }
    val target = remember(c) {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                hover = false
                val p = event.toAndroidDragEvent().localState as? DragPayload ?: return false
                c.upload(p.paths.map { File(it) })
                return true
            }
            override fun onEntered(event: DragAndDropEvent) { hover = true }
            override fun onExited(event: DragAndDropEvent) { hover = false }
            override fun onEnded(event: DragAndDropEvent) { hover = false }
        }
    }
    val sel = c.selected()
    Column(
        modifier
            .background(MaterialTheme.colorScheme.surface)
            .dragAndDropTarget(shouldStartDragAndDrop = { true }, target = target)
            .border(if (hover) 2.dp else 0.dp, if (hover) MaterialTheme.colorScheme.primary else Color.Transparent)
    ) {
        // Ruta
        Row(Modifier.fillMaxWidth().height(42.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CloudIcon(Icons.AutoMirrored.Filled.ArrowBack, "Subir un nivel", c.stack.size > 1) { c.up() }
            CloudIcon(Icons.Filled.Refresh, "Actualizar", true) { c.load() }
            Icon(Icons.Filled.Cloud, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 6.dp).size(18.dp))
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                c.stack.forEachIndexed { i, (_, name) ->
                    if (i > 0) Icon(Icons.Filled.ChevronRight, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        name, fontSize = 14.sp, maxLines = 1,
                        fontWeight = if (i == c.stack.lastIndex) FontWeight.Medium else FontWeight.Normal,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { c.goTo(i) }.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
            }
        }
        // Acciones
        Row(
            Modifier.fillMaxWidth().height(40.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ToolButton(Icons.Filled.CreateNewFolder, "Nueva carpeta", true) { dialog = "new" }
            ToolButton(Icons.Filled.CloudUpload, "Subir lo copiado (${s.clipboard.size})", true, s.clipboard.isNotEmpty()) {
                c.upload(s.clipboard.map { File(it) })
            }
            ToolButton(Icons.Filled.CloudDownload, "Descargar a la carpeta del panel", true, sel.isNotEmpty() && localDir != null) {
                localDir?.let { c.download(sel, it) }
            }
            ToolButton(Icons.Filled.Share, "Compartir", false, sel.any { !it.isDir }) { c.share(sel) }
            ToolButton(Icons.Filled.DriveFileRenameOutline, "Cambiar nombre", false, sel.size == 1 && sel[0].canRename) { dialog = "rename" }
            ToolButton(Icons.Filled.Delete, "Eliminar", false, sel.isNotEmpty() && sel.all { it.canDelete }) { dialog = "delete" }
            if (sel.isNotEmpty()) {
                TextButton(onClick = { c.selection = emptySet() }) { Text("Quitar selección (${sel.size})") }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                c.error != null -> Text(
                    c.error!!, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
                c.items.isEmpty() && c.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                c.items.isEmpty() -> Text(
                    "Carpeta vacía. Arrastra aquí archivos del explorador para subirlos.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(c.items, key = { it.docId }) { item ->
                        val on = item.docId in c.selection
                        val cat = FileTypes.category(item.ext, item.isDir)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(s.density.rowDp.dp + 6.dp)
                                .padding(horizontal = 4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (on) selectionBg else Color.Transparent)
                                .combinedClickable(
                                    onClick = { if (c.selection.isNotEmpty()) c.toggle(item) else c.open(item) },
                                    onLongClick = { c.toggle(item) },
                                )
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (c.selection.isNotEmpty()) {
                                Icon(
                                    if (on) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank, null,
                                    Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Icon(iconFor(cat), null, tint = colorFor(cat), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(item.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(Fmt.date(item.modified), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(130.dp).padding(start = 10.dp))
                            Text(
                                if (item.isDir) "" else Fmt.size(item.size), fontSize = 12.sp, textAlign = TextAlign.End,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(80.dp),
                            )
                        }
                    }
                }
            }
        }
        Text(
            "${c.items.size} elementos · ${cloudProviderName(Uri.parse(c.root.uri).authority)} · mantén pulsado para seleccionar · arrastra aquí para subir",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }

    when (dialog) {
        "new" -> CloudNameDialog("Nueva carpeta", "Nueva carpeta", "Crear", { c.newFolder(it); dialog = null }) { dialog = null }
        "rename" -> sel.firstOrNull()?.let { item ->
            CloudNameDialog("Cambiar nombre", item.name, "Cambiar", { c.rename(item, it); dialog = null }) { dialog = null }
        }
        "delete" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Eliminar de la nube") },
            text = { Text("¿Eliminar ${sel.size} elemento(s)? Normalmente van a la papelera de la nube.") },
            confirmButton = { TextButton(onClick = { c.delete(sel); dialog = null }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun CloudIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.85f else 0.3f))
    }
}

@Composable
private fun CloudNameDialog(title: String, initial: String, confirm: String, onOk: (String) -> Unit, onDismiss: () -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(v, { v = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onOk(v) }, enabled = v.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
