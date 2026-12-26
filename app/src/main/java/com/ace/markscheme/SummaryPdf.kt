package com.ace.markscheme

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream

object SummaryPdf {

    data class Block(val heading: String, val lines: List<String>)

    private const val W = 595
    private const val H = 842
    private const val M = 36f

    private val bg = Color.parseColor("#070C0A")
    private val card = Color.parseColor("#0D1712")
    private val cardEdge = Color.parseColor("#1E3A2B")
    private val green = Color.parseColor("#00FF66")
    private val ink = Color.parseColor("#E6FFF0")
    private val dim = Color.parseColor("#9FC7AE")
    private val gold = Color.parseColor("#FFB000")

    private fun paint(size: Float, color: Int, bold: Boolean = false, serif: Boolean = true): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.textSize = size
        p.color = color
        p.typeface = Typeface.create(if (serif) Typeface.SERIF else Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        p.isSubpixelText = true
        return p
    }

    private fun wrap(text: String, p: Paint, maxWidth: Float): List<String> {
        val words = text.split(" ")
        val lines = ArrayList<String>()
        var cur = StringBuilder()
        for (w in words) {
            val test = if (cur.isEmpty()) w else "$cur $w"
            if (p.measureText(test) > maxWidth && cur.isNotEmpty()) {
                lines.add(cur.toString())
                cur = StringBuilder(w)
            } else {
                cur = StringBuilder(test)
            }
        }
        if (cur.isNotEmpty()) lines.add(cur.toString())
        return lines
    }

    fun generate(ctx: Context, title: String, subtitle: String, blocks: List<Block>): Pair<String, Uri?> {
        val doc = PdfDocument()
        val titleP = paint(20f, green, true)
        val subP = paint(10f, dim)
        val headP = paint(14f, gold, true)
        val bodyP = paint(11.5f, ink)
        val arabicBody = paint(13f, ink, false)
        val boxP = paint(12.5f, ink, true)
        val footP = paint(8.5f, dim, false, false)
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
        var canvas = page.canvas
        canvas.drawColor(bg)

        fun newPage() {
            drawFooter(canvas, footP, pageNo)
            doc.finishPage(page)
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            canvas = page.canvas
            canvas.drawColor(bg)
        }

        var y = M + 18
        // header card
        canvas.drawRect(M, M, W.toFloat() - M, M + 58f, fill(card))
        canvas.drawRect(M, M, M + 4f, M + 58f, fill(green))
        canvas.drawText(title, M + 14, M + 26, titleP)
        canvas.drawText(subtitle, M + 14, M + 46, subP)
        y = M + 78

        for (b in blocks) {
            // heading
            val headLines = wrap(b.heading, headP, W.toFloat() - 2 * M - 20f)
            val estHead = headLines.size * 18 + 26
            if (y + estHead > H.toFloat() - 50f) newPage()
            canvas.drawRect(M, y, W.toFloat() - M, y + estHead, fill(card))
            canvas.drawRect(M, y, M + 3f, y + estHead, fill(gold))
            var hy = y + 20
            headLines.forEach { line ->
                if (Text.isArabic(line)) {
                    val hp = paint(14f, gold, true)
                    canvas.drawText(line, W.toFloat() - M - 10f, hy, hp)
                } else canvas.drawText(line, M + 12, hy, headP)
                hy += 18
            }
            y += estHead + 8

            for (raw in b.lines) {
                val line = raw.trim()
                if (line.isEmpty()) continue
                val isAyah = line.startsWith("﴿") || line.startsWith("«") || line.contains("﴾") || line.startsWith("قال الله") || line.startsWith("قال رسول")
                if (isAyah) {
                    val p = if (Text.isArabic(line)) arabicBody else boxP
                    val wrapped = wrap(line, p, W.toFloat() - 2 * M - 24f)
                    val bh = wrapped.size * 17 + 16
                    if (y + bh > H.toFloat() - 50f) newPage()
                    canvas.drawRect(M, y, W.toFloat() - M, y + bh, fill(Color.parseColor("#10241A")))
                    canvas.drawRect(M, y, W.toFloat() - M, y + 2f, fill(green))
                    canvas.drawRect(M, y + bh - 2f, W.toFloat() - M, y + bh, fill(green))
                    var ay = y + 18
                    wrapped.forEach { wl ->
                        if (Text.isArabic(wl)) canvas.drawText(wl, W.toFloat() - M - 12f, ay, arabicBody)
                        else canvas.drawText(wl, M + 12, ay, boxP)
                        ay += 17
                    }
                    y += bh + 8
                } else {
                    val p = if (Text.isArabic(line)) arabicBody else bodyP
                    val wrapped = wrap(line, p, W.toFloat() - 2 * M - 10f)
                    val lh = 16f
                    for (wl in wrapped) {
                        if (y + lh > H.toFloat() - 46f) { newPage(); y = M + 16f }
                        if (Text.isArabic(wl)) {
                            canvas.drawText(wl, W.toFloat() - M, y, arabicBody)
                        } else {
                            // bullet dot
                            canvas.drawCircle(M + 4, y - 4, 2.2f, fill(green))
                            canvas.drawText(wl, M + 12, y, bodyP)
                        }
                        y += lh
                    }
                    y += 4
                }
            }
            y += 10
        }
        drawFooter(canvas, footP, pageNo)
        doc.finishPage(page)

        val name = "MarkScheme-" + sanitize(title) + "-" + System.currentTimeMillis() / 1000 + ".pdf"
        val (path, uri) = savePdf(ctx, doc, name)
        doc.close()
        return path to uri
    }

    private fun fill(c: Int): Paint {
        val p = Paint()
        p.color = c
        p.style = Paint.Style.FILL
        return p
    }

    private fun drawFooter(canvas: Canvas, p: Paint, pageNo: Int) {
        val wf = W.toFloat()
        val hf = H.toFloat()
        canvas.drawLine(M, hf - 34f, wf - M, hf - 34f, fill(cardEdge))
        canvas.drawText("Mark Scheme • $pageNo", M, hf - 18f, p)
        val rtl = "صفحة $pageNo"
        canvas.drawText(rtl, wf - M - 40f, hf - 18f, p)
    }

    private fun sanitize(s: String): String = s.replace(Regex("[^A-Za-z0-9\\u0600-\\u06FF]+"), "-").trim('-').take(40).ifEmpty { "Summary" }

    private fun savePdf(ctx: Context, doc: PdfDocument, name: String): Pair<String, Uri?> {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Study")
                }
                val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    ctx.contentResolver.openOutputStream(uri)?.use { out -> doc.writeTo(out) }
                    return (Environment.DIRECTORY_DOWNLOADS + "/Study/" + name) to uri
                }
            }
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Study")
            if (!dir.exists()) dir.mkdirs()
            val f = File(dir, name)
            FileOutputStream(f).use { out -> doc.writeTo(out) }
            f.absolutePath to null
        } catch (e: Exception) {
            try {
                val f = File(ctx.cacheDir, name)
                FileOutputStream(f).use { out -> doc.writeTo(out) }
                f.absolutePath to null
            } catch (e2: Exception) { "" to null }
        }
    }

    fun sharePdf(ctx: Context, path: String, uri: Uri?, packageName: String? = null) {
        try {
            val shareUri: Uri = if (uri != null) uri else {
                val f = File(path)
                if (!f.exists()) return
                androidx.core.content.FileProvider.getUriForFile(ctx, "com.ace.markscheme.files", f)
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (packageName != null) setPackage(packageName)
            }
            ctx.startActivity(Intent.createChooser(intent, "Share summary"))
        } catch (e: Exception) { }
    }
}
