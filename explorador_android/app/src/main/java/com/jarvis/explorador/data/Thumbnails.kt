package com.jarvis.explorador.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

/**
 * Miniaturas del contenido de documentos: PDF (primera página), Word, Excel y PowerPoint
 * (miniatura incrustada o una vista dibujada a partir de su texto/celdas), OpenDocument,
 * textos, APK (icono de la app) y audio (carátula). Caché en memoria y en disco.
 */
object Thumbnails {
    private val mem = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val io = Dispatchers.IO.limitedParallelism(3)

    private val ooxmlDoc = setOf("docx", "docm", "dotx")
    private val ooxmlSheet = setOf("xlsx", "xlsm", "xltx")
    private val ooxmlSlides = setOf("pptx", "pptm", "potx")
    private val odf = setOf("odt", "ods", "odp", "odg")

    fun supports(item: FileItem): Boolean = when (item.category) {
        Category.PDF, Category.TEXT, Category.CODE, Category.APK, Category.AUDIO -> true
        Category.DOC, Category.SHEET, Category.SLIDES -> item.extension in ooxmlDoc || item.extension in ooxmlSheet ||
            item.extension in ooxmlSlides || item.extension in odf
        else -> false
    }

    /** Los documentos se dibujan como página (con marco); APK y audio no. */
    fun isPage(item: FileItem) = item.category != Category.APK && item.category != Category.AUDIO

    private fun key(item: FileItem, px: Int) = "${item.path}|${item.lastModified}|${item.size}|$px"

    fun cached(item: FileItem, px: Int): Bitmap? = mem.get(key(item, px))

    suspend fun load(ctx: Context, item: FileItem, px: Int): Bitmap? = withContext(io) {
        val k = key(item, px)
        mem.get(k)?.let { return@withContext it }
        val dir = File(ctx.cacheDir, "miniaturas").apply { mkdirs() }
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(k.toByteArray())
        val disk = File(dir, digest.joinToString("") { "%02x".format(it) } + ".png")
        val fromDisk = if (disk.exists()) runCatching { BitmapFactory.decodeFile(disk.path) }.getOrNull() else null
        val bmp = fromDisk ?: runCatching { generate(ctx, item, px) }.getOrNull()?.also { b ->
            runCatching { disk.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        bmp?.also { mem.put(k, it) }
    }

    private fun generate(ctx: Context, item: FileItem, px: Int): Bitmap? {
        val f = item.file
        val ext = item.extension
        // Límites: no analizar automáticamente archivos enormes (evita bloqueos/agotar memoria).
        val limit = when (item.category) {
            Category.PDF -> 100L * 1024 * 1024
            Category.APK -> 500L * 1024 * 1024
            Category.AUDIO -> 300L * 1024 * 1024
            else -> 60L * 1024 * 1024
        }
        if (item.size > limit) return null
        return when {
            item.category == Category.PDF -> Meta.renderPdf(f, 0, px).first.let { framed(it) }
            ext in ooxmlDoc -> zipImage(f, "docProps/thumbnail.jpeg", "docProps/thumbnail.png")?.let { framed(it) } ?: docxPage(f, px)
            ext in ooxmlSheet -> zipImage(f, "docProps/thumbnail.jpeg", "docProps/thumbnail.png")?.let { framed(it) } ?: xlsxGrid(f, px)
            ext in ooxmlSlides -> zipImage(f, "docProps/thumbnail.jpeg", "docProps/thumbnail.png")?.let { framed(it) } ?: pptxSlide(f, px)
            ext in odf -> zipImage(f, "Thumbnails/thumbnail.png")?.let { framed(it) }
            item.category == Category.TEXT || item.category == Category.CODE -> textPage(f, px)
            item.category == Category.APK -> apkIcon(ctx, f, px)
            item.category == Category.AUDIO -> Meta.audioArt(f.path)
            else -> null
        }
    }

    // ---------- utilidades ----------

    private fun zipImage(f: File, vararg names: String): Bitmap? = runCatching {
        ZipFile(f).use { z ->
            for (n in names) {
                val e = z.getEntry(n) ?: continue
                if (e.size > 8L * 1024 * 1024) continue
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                z.getInputStream(e).use { s -> BitmapFactory.decodeStream(s, null, o) }
                if (o.outWidth <= 0 || o.outHeight <= 0 || o.outWidth.toLong() * o.outHeight > 40_000_000L) continue
                var sample = 1
                while (o.outWidth / sample > 1600 || o.outHeight / sample > 1600) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                z.getInputStream(e).use { s -> BitmapFactory.decodeStream(s, null, opts)?.let { return it } }
            }
            null
        }
    }.getOrNull()

    private fun <T> zipXml(f: File, name: String, block: (XmlPullParser) -> T): T? = runCatching {
        ZipFile(f).use { z ->
            val e = z.getEntry(name) ?: return null
            if (e.size > 30L * 1024 * 1024) return null // XML demasiado grande para una miniatura
            z.getInputStream(e).use { s -> block(parser(s)) }
        }
    }.getOrNull()

    private fun parser(s: InputStream): XmlPullParser =
        XmlPullParserFactory.newInstance().newPullParser().apply { setInput(s, "UTF-8") }

    /** Añade un marco gris fino alrededor de la página. */
    private fun framed(src: Bitmap): Bitmap {
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)
        val p = Paint().apply { style = Paint.Style.STROKE; color = Color.rgb(190, 190, 190); strokeWidth = 2f }
        c.drawRect(1f, 1f, out.width - 1f, out.height - 1f, p)
        return out
    }

    private fun blankPage(w: Int, h: Int): Pair<Bitmap, Canvas> {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.WHITE)
        return b to c
    }

    /** Dibuja párrafos con ajuste de línea; devuelve la Y final. */
    private fun drawParagraphs(c: Canvas, paras: List<Pair<String, Boolean>>, left: Float, top: Float, width: Float, bottom: Float, size: Float, mono: Boolean) {
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(60, 60, 60); textSize = size
            typeface = if (mono) Typeface.MONOSPACE else Typeface.SERIF
        }
        val head = Paint(body).apply { color = Color.rgb(30, 30, 30); textSize = size * 1.45f; isFakeBoldText = true; typeface = Typeface.SANS_SERIF }
        var y = top
        for ((text, heading) in paras) {
            val p = if (heading) head else body
            if (text.isBlank()) { y += p.textSize * 0.6f; continue }
            var rest = text
            while (rest.isNotEmpty()) {
                if (y + p.textSize > bottom) return
                val n = p.breakText(rest, true, width, null).coerceAtLeast(1)
                c.drawText(rest, 0, n, left, y + p.textSize, p)
                y += p.textSize * 1.3f
                rest = rest.substring(n).trimStart()
            }
            y += p.textSize * 0.35f
        }
    }

    // ---------- Word ----------

    private fun docxPage(f: File, px: Int): Bitmap? {
        val paras = zipXml(f, "word/document.xml") { xp ->
            val out = mutableListOf<Pair<String, Boolean>>()
            val sb = StringBuilder()
            var heading = false
            var chars = 0
            while (xp.next() != XmlPullParser.END_DOCUMENT && out.size < 80 && chars < 5000) {
                when (xp.eventType) {
                    XmlPullParser.START_TAG -> when (xp.name) {
                        "w:p" -> { sb.clear(); heading = false }
                        "w:pStyle" -> {
                            val v = xp.getAttributeValue(null, "w:val") ?: ""
                            heading = v.contains("Heading", true) || v.contains("Title", true) ||
                                v.contains("Ttulo", true) || v.contains("Título", true)
                        }
                        "w:t" -> { val t = xp.nextText(); sb.append(t); chars += t.length }
                        "w:tab" -> sb.append("    ")
                    }
                    XmlPullParser.END_TAG -> if (xp.name == "w:p") out += sb.toString() to heading
                }
            }
            out
        } ?: return null
        val w = px
        val h = (px * 1.414f).toInt()
        val (b, c) = blankPage(w, h)
        val m = w * 0.09f
        drawParagraphs(c, paras.ifEmpty { listOf("(documento vacío)" to false) }, m, m, w - 2 * m, h - m, w / 30f, false)
        return framed(b)
    }

    // ---------- Excel ----------

    private fun xlsxGrid(f: File, px: Int): Bitmap? {
        val shared = zipXml(f, "xl/sharedStrings.xml") { xp ->
            val list = mutableListOf<String>()
            val sb = StringBuilder()
            while (xp.next() != XmlPullParser.END_DOCUMENT && list.size < 20000) {
                when (xp.eventType) {
                    XmlPullParser.START_TAG -> when (xp.name) { "si" -> sb.clear(); "t" -> sb.append(xp.nextText()) }
                    XmlPullParser.END_TAG -> if (xp.name == "si") list += sb.toString()
                }
            }
            list
        } ?: emptyList()
        val sheetName = runCatching {
            ZipFile(f).use { z ->
                if (z.getEntry("xl/worksheets/sheet1.xml") != null) "xl/worksheets/sheet1.xml"
                else z.entries().asSequence().map { it.name }.firstOrNull { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }
            }
        }.getOrNull() ?: return null
        val maxRows = 22
        val maxCols = 7
        val cells = zipXml(f, sheetName) { xp ->
            val map = HashMap<Pair<Int, Int>, String>()
            var ref = ""
            var type = ""
            val sb = StringBuilder()
            loop@ while (xp.next() != XmlPullParser.END_DOCUMENT) {
                when (xp.eventType) {
                    XmlPullParser.START_TAG -> when (xp.name) {
                        "c" -> { ref = xp.getAttributeValue(null, "r") ?: ""; type = xp.getAttributeValue(null, "t") ?: ""; sb.clear() }
                        "v", "t" -> sb.append(xp.nextText())
                        "row" -> {
                            val r = xp.getAttributeValue(null, "r")?.toIntOrNull() ?: 0
                            if (r > maxRows) break@loop
                        }
                    }
                    XmlPullParser.END_TAG -> if (xp.name == "c") {
                        val col = ref.takeWhile { it.isLetter() }.fold(0) { acc, ch -> acc * 26 + (ch.uppercaseChar() - 'A' + 1) }
                        val row = ref.dropWhile { it.isLetter() }.toIntOrNull() ?: 0
                        if (row in 1..maxRows && col in 1..maxCols) {
                            val raw = sb.toString()
                            map[row to col] = when (type) {
                                "s" -> raw.toIntOrNull()?.let { shared.getOrNull(it) } ?: ""
                                "b" -> if (raw == "1") "VERDADERO" else "FALSO"
                                else -> raw.toDoubleOrNull()?.let { d ->
                                    if (d == Math.floor(d) && kotlin.math.abs(d) < 1e12) d.toLong().toString() else "%.2f".format(d)
                                } ?: raw
                            }
                        }
                    }
                }
            }
            map
        } ?: return null
        val w = px
        val h = (px * 0.8f).toInt()
        val (b, c) = blankPage(w, h)
        val headH = h / 18f
        val rowH = (h - headH) / maxRows
        val numW = w / 14f
        val colW = (w - numW) / maxCols
        val grid = Paint().apply { color = Color.rgb(218, 220, 224); strokeWidth = 1f }
        val headBg = Paint().apply { color = Color.rgb(242, 243, 245) }
        val headText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(110, 110, 110); textSize = headH * 0.6f; textAlign = Paint.Align.CENTER }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(40, 40, 40); textSize = rowH * 0.62f }
        val bold = Paint(text).apply { isFakeBoldText = true }
        c.drawRect(0f, 0f, w.toFloat(), headH, headBg)
        c.drawRect(0f, 0f, numW, h.toFloat(), headBg)
        for (col in 0 until maxCols) {
            val x = numW + col * colW
            c.drawText(('A' + col).toString(), x + colW / 2, headH * 0.75f, headText)
            c.drawLine(x, 0f, x, h.toFloat(), grid)
        }
        for (row in 0 until maxRows) {
            val y = headH + row * rowH
            c.drawLine(0f, y, w.toFloat(), y, grid)
            c.drawText((row + 1).toString(), numW / 2, y + rowH * 0.75f, headText)
            for (col in 0 until maxCols) {
                val v = cells[(row + 1) to (col + 1)] ?: continue
                val p = if (row == 0) bold else text
                val x = numW + col * colW + 3f
                c.save()
                c.clipRect(RectF(x, y, x + colW - 6f, y + rowH))
                c.drawText(v, x, y + rowH * 0.74f, p)
                c.restore()
            }
        }
        // Barra verde superior al estilo de las hojas de cálculo
        c.drawRect(0f, 0f, w.toFloat(), 3f, Paint().apply { color = Color.rgb(33, 115, 70) })
        return framed(b)
    }

    // ---------- PowerPoint ----------

    private fun pptxSlide(f: File, px: Int): Bitmap? {
        val paras = zipXml(f, "ppt/slides/slide1.xml") { xp ->
            val out = mutableListOf<String>()
            val sb = StringBuilder()
            while (xp.next() != XmlPullParser.END_DOCUMENT && out.size < 20) {
                when (xp.eventType) {
                    XmlPullParser.START_TAG -> when (xp.name) { "a:p" -> sb.clear(); "a:t" -> sb.append(xp.nextText()) }
                    XmlPullParser.END_TAG -> if (xp.name == "a:p" && sb.isNotBlank()) out += sb.toString()
                }
            }
            out
        } ?: return null
        val w = px
        val h = (px * 9f / 16f).toInt()
        val (b, c) = blankPage(w, h)
        c.drawRect(0f, 0f, w.toFloat(), h * 0.04f, Paint().apply { color = Color.rgb(210, 71, 38) })
        val m = w * 0.07f
        val list = paras.mapIndexed { i, s -> (if (i == 0) s else "•  $s") to (i == 0) }
        drawParagraphs(c, list.ifEmpty { listOf("(diapositiva vacía)" to false) }, m, h * 0.12f, w - 2 * m, h - m / 2, w / 28f, false)
        return framed(b)
    }

    // ---------- Texto ----------

    private fun textPage(f: File, px: Int): Bitmap? {
        val raw = runCatching {
            f.inputStream().use { s -> val buf = ByteArray(4096); val n = s.read(buf); if (n <= 0) "" else String(buf, 0, n, Charsets.UTF_8) }
        }.getOrNull() ?: return null
        if (raw.count { it == '\u0000' } > 4) return null
        val w = px
        val h = (px * 1.414f).toInt()
        val (b, c) = blankPage(w, h)
        val m = w * 0.07f
        drawParagraphs(c, raw.lines().take(80).map { it to false }, m, m, w - 2 * m, h - m, w / 26f, true)
        return framed(b)
    }

    // ---------- APK ----------

    private fun apkIcon(ctx: Context, f: File, px: Int): Bitmap? {
        val pm = ctx.packageManager
        val info = pm.getPackageArchiveInfo(f.path, 0) ?: return null
        val app = info.applicationInfo ?: return null
        app.sourceDir = f.path
        app.publicSourceDir = f.path
        return app.loadIcon(pm).toBitmap(px, px)
    }
}
