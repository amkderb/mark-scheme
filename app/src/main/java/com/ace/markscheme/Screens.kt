package com.ace.markscheme

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun readBytes(ctx: Context, uri: Uri): ByteArray? {
    return try {
        ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: null
    } catch (e: Exception) { null }
}

@Composable
fun MsField(value: String, onChange: (String) -> Unit, hint: String, singleLine: Boolean = true, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { MsText(hint, size = 13f, color = Dim) },
        singleLine = singleLine,
        textStyle = androidx.compose.ui.text.TextStyle(
            color = Ink, fontSize = UiCfg.fontSize.sp, fontFamily = family()
        )
    )
}

@Composable
fun LibraryScreen(store: Store, ctx: Context, refresh: () -> Unit) {
    var search by remember { mutableStateOf("") }
    var selectedLesson by remember { mutableStateOf<Pair<SourceDoc, Lesson>?>(null) }
    var expandedTopic by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            message = "Reading PDF..."
            scope.launch {
                val bytes = withContext(Dispatchers.IO) { readBytes(ctx, uri) }
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "import.pdf"
                if (bytes == null) { withContext(Dispatchers.Main) { message = "Could not open that file."; refresh() }; return@launch }
                val text = withContext(Dispatchers.Default) { Importers.pdfText(bytes) }
                if (text.length < 30) { withContext(Dispatchers.Main) { message = "No text found in that PDF (it may be scanned images). Try a photo import."; refresh() }; return@launch }
                val src = withContext(Dispatchers.Default) { Importers.buildSourceFromText(text, name, "pdf") }
                withContext(Dispatchers.Main) {
                    store.addSource(src)
                    message = "Imported ${src.topics.sumOf { it.lessons.size }} lessons from $name"
                    refresh()
                }
            }
        }
    }
    val epubLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) { readBytes(ctx, uri) }
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "import.epub"
                if (bytes == null) { withContext(Dispatchers.Main) { message = "Could not open that file."; refresh() }; return@launch }
                val text = withContext(Dispatchers.Default) {
                    if (name.lowercase().endsWith(".txt")) String(bytes) else Importers.epubText(bytes)
                }
                if (text.length < 30) { withContext(Dispatchers.Main) { message = "No text found in that file."; refresh() }; return@launch }
                val src = withContext(Dispatchers.Default) { Importers.buildSourceFromText(text, name, "epub") }
                withContext(Dispatchers.Main) {
                    store.addSource(src)
                    message = "Imported $name"
                    refresh()
                }
            }
        }
    }
    val imgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp: Bitmap? = withContext(Dispatchers.IO) {
                    try { MediaStore.Images.Media.getBitmap(ctx.contentResolver, uri) } catch (e: Exception) { null }
                }
                if (bmp == null) { withContext(Dispatchers.Main) { message = "Could not open that image."; refresh() }; return@launch }
                Importers.ocr(bmp) { text ->
                    scope.launch {
                        withContext(Dispatchers.Main) {
                            if (text.length < 10) {
                                message = "No readable English text in that photo. You can paste the text instead."
                            } else {
                                val src = withContext(Dispatchers.Default) { Importers.buildSourceFromText(text, "Photo " + System.currentTimeMillis() / 1000, "image") }
                                store.addSource(src)
                                message = "Photo imported (${text.length} characters)."
                            }
                            refresh()
                        }
                    }
                }
            }
        }
    }

    if (selectedLesson != null) {
        LessonScreen(store, ctx, selectedLesson!!.first, selectedLesson!!.second, refresh) { selectedLesson = null }
        return
    }

    var pasteOpen by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var pasteName by remember { mutableStateOf("") }
    val col = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(col)) {
        TopBar("Library")
        MsCard(accent = Green) {
            Column {
                MsText("Add sources", size = 14f, color = Green)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    MsButton("PDF", modifier = Modifier.weight(1f)) { pdfLauncher.launch(arrayOf("application/pdf")) }
                    Spacer(Modifier.width(6.dp))
                    MsButton("EPUB/TXT", modifier = Modifier.weight(1f), primary = false) { epubLauncher.launch(arrayOf("*/*")) }
                    Spacer(Modifier.width(6.dp))
                    MsButton("Photo", modifier = Modifier.weight(1f), primary = false) { imgLauncher.launch("image/*") }
                }
                Spacer(Modifier.height(6.dp))
                MsButton("Paste text or questions", primary = false) { pasteOpen = !pasteOpen }
                if (pasteOpen) {
                    Spacer(Modifier.height(6.dp))
                    MsField(pasteName, { pasteName = it }, "Source name (e.g. Chemistry notes)")
                    Spacer(Modifier.height(4.dp))
                    MsField(pasteText, { pasteText = it }, "Paste notes, or question bank with Q: / A: blocks", singleLine = false)
                    Spacer(Modifier.height(6.dp))
                    MsButton("Save pasted source") {
                        if (pasteText.trim().length > 10) {
                            val nm = pasteName.ifBlank { "Pasted " + System.currentTimeMillis() / 1000 }
                            val src = Importers.parsePastedBank(pasteText, Text.detectSubject(pasteText), nm)
                            store.addSource(src)
                            message = "Saved $nm (${src.topics.sumOf { t -> t.lessons.sumOf { it.questions.size } }} questions)"
                            pasteText = ""; pasteName = ""; pasteOpen = false
                            refresh()
                        }
                    }
                }
                if (message.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    MsText(message, size = 12f, color = Amber)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        MsField(search, { search = it }, "Search all lessons and questions")
        if (search.trim().length >= 2) {
            SectionTitle("Search results")
            val q = search.lowercase()
            var found = 0
            for (s in store.sources) for (t in s.topics) for (l in t.lessons) {
                if (found >= 12) break
                val inLesson = l.title.lowercase().contains(q) || l.text.lowercase().contains(q)
                val hitQs = l.questions.filter { it.text.lowercase().contains(q) || it.model.lowercase().contains(q) }
                if (inLesson || hitQs.isNotEmpty()) {
                    found++
                    MsCard(modifier = Modifier.clickable { selectedLesson = s to l }) {
                        Column {
                            MsText(l.title, size = 14f, color = Green)
                            MsText("${t.name} • ${s.name}", size = 11f, color = Dim)
                            if (hitQs.isNotEmpty()) MsText("${hitQs.size} matching question(s)", size = 11f, color = Amber)
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                }
            }
            if (found == 0) MsText("Nothing matched.", color = Dim)
        }
        SectionTitle("Your sources")
        if (store.sources.isEmpty()) MsText("No sources yet.", color = Dim)
        for (s in store.sources) {
            MsCard(accent = Edge) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            MsText(s.name, size = 14f, color = Green)
                            MsText("${s.subject} • ${s.topics.sumOf { t -> t.lessons.sumOf { it.questions.size } }} questions", size = 11f, color = Dim)
                        }
                        MsText("Remove", size = 12f, color = Danger, modifier = Modifier.clickable {
                            if (s.kind != "builtin") { store.deleteSource(s.id); message = "Removed ${s.name}"; refresh() }
                            else message = "The physics classified is built in and always kept."
                        })
                    }
                    for (t in s.topics) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            MsText(t.name, size = 14f, color = Amber, modifier = Modifier.weight(1f).clickable {
                                expandedTopic = if (expandedTopic == t.id) null else t.id
                            })
                            MsText("Unit PDF", size = 12f, color = Blue, modifier = Modifier.clickable {
                                makeUnitPdf(ctx, t, message = { message = it; refresh() })
                            })
                        }
                        if (expandedTopic == t.id) {
                            for (l in t.lessons) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                        .background(Panel2, RoundedCornerShape(8.dp))
                                        .clickable { selectedLesson = s to l }
                                        .padding(8.dp)
                                ) {
                                    Column {
                                        MsText(l.title, size = 13f, color = Ink)
                                        MsText("${l.questions.size} questions", size = 11f, color = Dim)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}

fun makeUnitPdf(ctx: Context, t: Topic, message: (String) -> Unit) {
    try {
        val blocks = ArrayList<SummaryPdf.Block>()
        for (l in t.lessons) {
            val lines = ArrayList<String>()
            val sents = Text.sentences(l.text)
            sents.take(12).forEach { lines.add(it) }
            l.questions.take(6).forEach { q ->
                lines.add("س: " + q.text)
                lines.add("ج: " + q.model)
            }
            blocks.add(SummaryPdf.Block(l.title, lines))
        }
        val (path, uri) = SummaryPdf.generate(ctx, "${t.name} - Summary", "Mark Scheme • ${t.lessons.size} lessons", blocks)
        message("Summary PDF saved to $path")
    } catch (e: Exception) { message("Could not make the PDF: ${e.message}") }
}

@Composable
fun LessonScreen(store: Store, ctx: Context, src: SourceDoc, lesson: Lesson, refresh: () -> Unit, onBack: () -> Unit) {
    val speaker = remember { Speaker(ctx) }
    var message by remember { mutableStateOf("") }
    var lastPdf by remember { mutableStateOf<Pair<String, Uri?>?>(null) }
    val col = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(col)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MsButton("Back", primary = false) { speaker.stop(); onBack() }
            Spacer(Modifier.width(8.dp))
            MsText(src.name.take(22), size = 12f, color = Dim)
        }
        Spacer(Modifier.height(6.dp))
        MsText(lesson.title, size = 19f, color = Green)
        MsText("${lesson.topic} • ${lesson.questions.size} questions", size = 12f, color = Dim)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MsButton("Read aloud", modifier = Modifier.weight(1f)) { speaker.speak(lesson.text) }
            Spacer(Modifier.width(6.dp))
            MsButton("Stop", modifier = Modifier.weight(0.6f), primary = false) { speaker.stop() }
            Spacer(Modifier.width(6.dp))
            MsButton("Ask Pally", modifier = Modifier.weight(1f), primary = false) {
                store.askPally(ctx, "Mark Scheme help: ${lesson.title}\n${lesson.text.take(1200)}")
            }
        }
        Spacer(Modifier.height(6.dp))
        MsButton("Make summary PDF", primary = false) {
            try {
                val lines = ArrayList<String>()
                Text.sentences(lesson.text).take(14).forEach { lines.add(it) }
                lesson.questions.take(8).forEach { q ->
                    lines.add("س: " + q.text)
                    lines.add("ج: " + q.model)
                }
                val pair = SummaryPdf.generate(ctx, lesson.title, "Mark Scheme • ${lesson.topic}", listOf(SummaryPdf.Block(lesson.title, lines)))
                lastPdf = pair
                message = "Saved to ${pair.first}"
                refresh()
            } catch (e: Exception) { message = "PDF failed: ${e.message}" }
        }
        if (lastPdf != null) {
            Spacer(Modifier.height(6.dp))
            Row {
                MsButton("Share to WhatsApp") { SummaryPdf.sharePdf(ctx, lastPdf!!.first, lastPdf!!.second, "com.whatsapp") }
                Spacer(Modifier.width(6.dp))
                MsButton("Share", primary = false) { SummaryPdf.sharePdf(ctx, lastPdf!!.first, lastPdf!!.second, null) }
            }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            MsText(message, size = 12f, color = Amber)
        }
        Spacer(Modifier.height(8.dp))
        MsCard {
            MsText(lesson.text, size = 14f, color = Ink)
        }
        if (lesson.questions.isNotEmpty()) {
            SectionTitle("Questions in this lesson")
            lesson.questions.forEach { q ->
                MsCard(accent = Edge) {
                    Column {
                        MsText(q.label.ifEmpty { q.topic }, size = 11f, color = Amber)
                        Spacer(Modifier.height(2.dp))
                        MsText(q.text, size = 14f, color = Ink)
                        if (q.options.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            q.options.forEachIndexed { i, opt ->
                                MsText(('A' + i) + ". " + opt, size = 13f, color = Dim)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        MsText("Mark scheme", size = 12f, color = Green)
                        q.points.forEach { p -> MsText("• ${p.text} (${p.marks})", size = 12f, color = Ink) }
                        MsText(q.model, size = 12f, color = Dim)
                        Spacer(Modifier.height(4.dp))
                        Row {
                            MsButton("Practise", primary = false) {
                                store.ensureCardsForQuestion(q)
                                message = "Added to your cards. Open Practice to answer it."
                            }
                            Spacer(Modifier.width(6.dp))
                            MsButton("Ask Pally", primary = false) {
                                store.askPally(ctx, "Explain this ${q.topic} question: ${q.text}\nMark scheme: ${q.model}")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
