package com.ace.markscheme

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import java.util.zip.ZipInputStream

object Importers {

    // ---------------- PDF text extraction (text-based PDFs, handles FlateDecode) ----------------

    fun pdfText(bytes: ByteArray): String {
        val latin = String(bytes, Charsets.ISO_8859_1)
        val out = StringBuilder()
        var idx = 0
        while (true) {
            val s = latin.indexOf("stream", idx)
            if (s < 0) break
            var start = s + 6
            if (start < latin.length && latin[start] == '\r') start++
            if (start < latin.length && latin[start] == '\n') start++
            val e = latin.indexOf("endstream", start)
            if (e < 0) break
            val chunk = bytes.copyOfRange(start, e)
            val text = tryDecompressAndExtract(chunk) ?: extractTextFromContent(latin.substring(start, e))
            if (text.isNotBlank()) out.append(text).append("\n")
            idx = e + 9
        }
        if (out.isBlank()) {
            // maybe raw content streams uncompressed
            return extractTextFromContent(latin)
        }
        return out.toString().replace(Regex("[ \\t]+"), " ").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun tryDecompressAndExtract(chunk: ByteArray): String? {
        return try {
            val inf = Inflater()
            inf.setInput(chunk)
            val bos = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (!inf.finished() && total < 4_000_000) {
                val n = inf.inflate(buf)
                if (n <= 0) break
                bos.write(buf, 0, n)
                total += n
            }
            inf.end()
            val raw = String(bos.toByteArray(), Charsets.ISO_8859_1)
            if (!raw.contains("BT") && !raw.contains("Tj") && !raw.contains("TJ")) null
            else extractTextFromContent(raw)
        } catch (e: Exception) { null }
    }

    private fun extractTextFromContent(content: String): String {
        val sb = StringBuilder()
        var i = 0
        var pendingSpace = false
        while (i < content.length) {
            val ch = content[i]
            if (ch == '(') {
                // literal string
                val end = findLiteralEnd(content, i)
                if (end > i) {
                    val s = decodePdfLiteral(content.substring(i + 1, end))
                    if (pendingSpace && sb.isNotEmpty() && !sb.endsWith(" ") && !sb.endsWith("\n")) sb.append(" ")
                    sb.append(s)
                    pendingSpace = false
                    i = end + 1
                    continue
                }
            } else if (ch == '<' && i + 1 < content.length && content[i + 1] != '<') {
                val end = content.indexOf('>', i)
                if (end > i) {
                    val hex = content.substring(i + 1, end).replace(Regex("\\s"), "")
                    val s = decodeHex(hex)
                    if (s.isNotEmpty()) {
                        if (pendingSpace && sb.isNotEmpty() && !sb.endsWith(" ") && !sb.endsWith("\n")) sb.append(" ")
                        sb.append(s)
                        pendingSpace = false
                    }
                    i = end + 1
                    continue
                }
            } else if (i + 1 < content.length && ch == 'T' && content[i + 1] == 'd') {
                sb.append("\n")
                i += 2
                continue
            } else if (i + 1 < content.length && ch == 'T' && content[i + 1] == '*') {
                sb.append("\n")
                i += 2
                continue
            } else if (i + 1 < content.length && ch == 'T' && (content[i + 1] == 'j' || content[i + 1] == 'J')) {
                pendingSpace = true
                i += 2
                continue
            } else if (i + 1 < content.length && ch == 'E' && content[i + 1] == 'T') {
                sb.append("\n")
                i += 2
                continue
            }
            i++
        }
        return sb.toString()
    }

    private fun findLiteralEnd(s: String, start: Int): Int {
        var depth = 0
        var i = start
        while (i < s.length) {
            val c = s[i]
            if (c == '\\') { i += 2; continue }
            if (c == '(') depth++
            else if (c == ')') {
                depth--
                if (depth == 0) return i
            }
            i++
        }
        return -1
    }

    private fun decodePdfLiteral(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                val n = s[i + 1]
                when (n) {
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    '(' -> { sb.append('('); i += 2 }
                    ')' -> { sb.append(')'); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    '\n' -> { i += 2 }
                    in '0'..'7' -> {
                        var oct = ""
                        var j = i + 1
                        while (j < s.length && oct.length < 3 && s[j] in '0'..'7') { oct += s[j]; j++ }
                        sb.append(oct.toInt(8).toChar())
                        i = j
                    }
                    else -> { sb.append(n); i += 2 }
                }
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    private fun decodeHex(hex: String): String {
        return try {
            val clean = if (hex.length % 2 == 0) hex else hex + "0"
            val bytes = ByteArray(clean.length / 2)
            for (i in bytes.indices) bytes[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            } else {
                String(bytes, Charsets.ISO_8859_1)
            }
        } catch (e: Exception) { "" }
    }

    // ---------------- EPUB ----------------

    fun epubText(bytes: ByteArray): String {
        val sb = StringBuilder()
        val zis = ZipInputStream(bytes.inputStream())
        while (true) {
            val entry = zis.nextEntry ?: break
            val name = entry.name.lowercase()
            if (name.endsWith(".xhtml") || name.endsWith(".html") || name.endsWith(".htm") || name.endsWith(".txt")) {
                val content = zis.readBytes().toString(Charsets.UTF_8)
                sb.append(stripHtml(content)).append("\n\n")
            }
        }
        return sb.toString().trim()
    }

    fun stripHtml(html: String): String {
        var t = html.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
        t = t.replace(Regex("(?i)</(p|div|h[1-6]|li|br)[^>]*>"), "\n")
        t = t.replace(Regex("<[^>]+>"), " ")
        t = t.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'")
        t = t.replace(Regex("[ \\t]+"), " ").replace(Regex("\n{3,}"), "\n\n")
        return t.trim()
    }

    // ---------------- OCR (English/Latin, on-device) ----------------

    fun ocr(bitmap: Bitmap, onDone: (String) -> Unit) {
        try {
            val img = InputImage.fromBitmap(bitmap, 0)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(img)
                .addOnSuccessListener { result -> onDone(result.text) }
                .addOnFailureListener { e -> onDone("") }
        } catch (e: Throwable) {
            onDone("")
        }
    }

    // ---------------- splitting and structuring ----------------

    fun splitIntoLessons(text: String, fallbackTitle: String): List<Pair<String, String>> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val lines = clean.split("\n")
        val headingRegex = Regex("^(chapter|unit|lesson|topic|section|part|الوحدة|الدرس|الباب|الفصل)\\b.*", RegexOption.IGNORE_CASE)
        val chapters = ArrayList<Pair<String, String>>()
        var curTitle: String? = null
        val cur = StringBuilder()
        for (line in lines) {
            val t = line.trim()
            if (headingRegex.matches(t) && t.length < 90) {
                if (curTitle != null && cur.length > 40) {
                    chapters.add(curTitle to cur.toString().trim())
                    cur.setLength(0)
                }
                curTitle = t
            } else {
                if (cur.length > 2600 && (t.length < 60 || t.endsWith("."))) {
                    chapters.add((curTitle ?: fallbackTitle) to cur.toString().trim())
                    cur.setLength(0)
                }
                cur.append(line).append("\n")
            }
        }
        if (cur.length > 30) chapters.add((curTitle ?: fallbackTitle) to cur.toString().trim())
        if (chapters.isEmpty()) return listOf(fallbackTitle to clean)
        return chapters.mapIndexed { i, (title, body) ->
            val finalTitle = if (title.isBlank() || title == fallbackTitle) "$fallbackTitle ${i + 1}" else title
            finalTitle to body
        }
    }

    private val qNumRegex = Regex("(?m)^\\s*(?:Q\\s*)?(\\d{1,2})[\\.\\)]\\s+")

    fun parseQuestionsFromText(block: String, topic: String, lessonId: String, sourceName: String): List<Question> {
        val out = ArrayList<Question>()
        // Split on numbered question starts
        val matches = qNumRegex.findAll(block).toList()
        val chunks: List<String> = if (matches.size >= 2) {
            matches.mapIndexed { i, m ->
                val start = m.range.first
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else block.length
                block.substring(start, end)
            }
        } else listOf(block)
        var idx = 0
        for (chunk in chunks) {
            val t = chunk.trim()
            if (t.length < 12) continue
            val marksMatch = Regex("\\(\\s*(?:Total[^)]*?=\\s*)?(\\d{1,2})\\s*(?:marks?)?\\s*\\)", RegexOption.IGNORE_CASE)
                .findAll(t).lastOrNull()
            val marks = marksMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 25) ?: 2
            val points = extractPointsFromChunk(t)
            val isMcq = t.contains(" A ") && t.contains(" B ") && t.contains(" C ")
            val q = Question(
                id = "imp-" + lessonId + "-" + (idx++) + "-" + (t.hashCode() and 0xffff),
                topic = topic, lessonId = lessonId, label = "From $sourceName", type = if (isMcq) "mcq" else "written",
                marks = marks, text = t.take(1400), options = emptyList(), answer = "",
                model = points.joinToString(" ") { it.text },
                points = points, sourceName = sourceName
            )
            out.add(q)
        }
        return out
    }

    fun extractPointsFromChunk(chunk: String): List<MarkPoint> {
        val lines = chunk.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        val pts = ArrayList<MarkPoint>()
        for (line in lines) {
            val isBullet = line.startsWith("•") || line.startsWith("-") || line.startsWith("*") || line.startsWith("M1") ||
                line.startsWith("A1") || line.lowercase().contains("must mention") || line.lowercase().contains("accept")
            if (isBullet && line.length > 6) {
                val m = Regex("^[•\\-*]\\s*").replace(line, "")
                val m2 = Regex("^\\(?\\d+\\s*marks?\\)?\\s*", RegexOption.IGNORE_CASE).replace(m, "")
                val txt = m2.trim()
                if (txt.length > 4) {
                    val marks = Regex("(?i)\\((\\d)\\s*marks?\\)").find(line)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                    pts.add(MarkPoint(txt, marks, GradingEngine.keyWordsOf(txt)))
                }
            }
        }
        // explicit bold markers **point** or «point»
        val bold = Regex("\\*\\*([^*]+)\\*\\*|«([^»]+)»").findAll(chunk)
        for (m in bold) {
            val txt = (m.groupValues[1].ifEmpty { m.groupValues[2] }).trim()
            if (txt.length > 3) pts.add(MarkPoint(txt, 1, GradingEngine.keyWordsOf(txt)))
        }
        return pts.distinctBy { it.text }
    }

    /** Parse pasted question bank: blocks with Q: / A: or "Question ..."/"Answer ..." */
    fun parsePastedBank(text: String, subject: String, sourceName: String): SourceDoc {
        val clean = text.trim()
        val lessons = ArrayList<Lesson>()
        val blocks = clean.split(Regex("(?m)(?=^\\s*(Q:|Question\\s*\\d*|س\\s*:|سؤال))"))
            .map { it.trim() }.filter { it.length > 8 }
        val questions = ArrayList<Question>()
        var topicName = subject
        blocks.forEachIndexed { i, b ->
            var qText = b
            var aText = ""
            val ai = Regex("(?m)^\\s*(A:|Answer|ج:|الإجابة)").find(b)?.range?.first ?: -1
            if (ai > 0) {
                qText = b.substring(0, ai).replace(Regex("(?m)^\\s*(Q:|Question|س\\s*:|سؤال)\\s*"), "").trim()
                aText = b.substring(ai).replace(Regex("(?m)^\\s*(A:|Answer|ج:|الإجابة)\\s*"), "").trim()
            } else {
                qText = qText.replace(Regex("(?m)^\\s*(Q:|Question|س\\s*:|سؤال)\\s*"), "").trim()
            }
            if (qText.length < 5) return@forEachIndexed
            val marks = Regex("\\(\\s*(\\d{1,2})\\s*(?:marks?)?\\s*\\)").find(qText)?.groupValues?.get(1)?.toIntOrNull() ?: 2
            val pts = extractPointsFromChunk(aText)
            val model = if (pts.isNotEmpty()) pts.joinToString(" ") { it.text } else aText
            val q = Question(
                id = "paste-" + System.currentTimeMillis() + "-$i", topic = topicName, lessonId = "paste-lesson-$i",
                label = "From $sourceName", type = "written", marks = marks, text = qText,
                model = model, points = pts.ifEmpty { if (aText.isNotBlank()) listOf(MarkPoint(aText, marks, GradingEngine.keyWordsOf(aText))) else emptyList() },
                sourceName = sourceName
            )
            questions.add(q)
            lessons.add(Lesson("paste-lesson-$i", topicName, "Question ${i + 1}", (qText + "\n" + model), listOf(q)))
        }
        if (lessons.isEmpty()) {
            // make a plain lesson from the text
            splitIntoLessons(clean, sourceName).forEachIndexed { i, (title, body) ->
                val lid = "lesson-" + System.currentTimeMillis() + "-$i"
                lessons.add(Lesson(lid, topicName, title, body, parseQuestionsFromText(body, topicName, lid, sourceName)))
            }
        }
        val topic = Topic(topicName.lowercase().replace(" ", "-"), topicName, lessons)
        return SourceDoc("src-" + System.currentTimeMillis(), sourceName, "text", subject, System.currentTimeMillis(), listOf(topic))
    }

    /** Build a full SourceDoc from extracted text (PDF/EPUB/OCR) */
    fun buildSourceFromText(rawText: String, name: String, kind: String, hintSubject: String = ""): SourceDoc {
        val subject = if (hintSubject.isNotBlank()) hintSubject else Text.detectSubject(rawText)
        val srcId = "src-" + System.currentTimeMillis()
        val lessons = ArrayList<Lesson>()
        val byChapter = splitIntoLessons(rawText, name.removeSuffix(".pdf").removeSuffix(".epub"))
        byChapter.forEachIndexed { i, (title, body) ->
            val lid = "$srcId-l$i"
            val qs = parseQuestionsFromText(body, subject, lid, name)
            lessons.add(Lesson(lid, subject, title, body, qs))
        }
        val topic = Topic(subject.lowercase().replace(" ", "-"), subject, lessons)
        return SourceDoc(srcId, name, kind, subject, System.currentTimeMillis(), listOf(topic))
    }
}
