package com.ace.markscheme

import android.content.Context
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// ------------------------------ TUTOR ------------------------------

@Composable
fun TutorScreen(store: Store, ctx: Context, refresh: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var topic by remember { mutableStateOf("") }
    var quiz by remember { mutableStateOf<List<Question>>(emptyList()) }
    var showAnswers by remember { mutableStateOf(false) }
    val topics = store.topicNames()
    val col = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(col)) {
        TopBar("AI Tutor")
        MsText("Offline tutor over your sources: physics classified and anything you imported. No account, no cloud.", size = 12f, color = Dim)
        Spacer(Modifier.height(8.dp))
        MsField(query, { query = it }, "Ask anything, e.g. what is half-life?")
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            MsButton("Ask", modifier = Modifier.weight(1f)) {
                if (query.isNotBlank()) {
                    busy = true
                    answer = Tutor.ask(query)
                    busy = false
                }
            }
            Spacer(Modifier.width(6.dp))
            MsButton("Ask Pally", modifier = Modifier.weight(1f), primary = false) {
                store.askPally(ctx, "Mark Scheme tutor question: $query")
            }
        }
        if (answer.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            MsCard(accent = Green) {
                Column {
                    MsText("Answer", size = 12f, color = Green)
                    Spacer(Modifier.height(4.dp))
                    MsText(answer, size = 14f, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    Row {
                        MsButton("Read aloud", primary = false) {
                            val sp = Speaker(ctx)
                            sp.speak(answer)
                        }
                        Spacer(Modifier.width(6.dp))
                        MsButton("Clear", primary = false) { answer = ""; query = "" }
                    }
                }
            }
        }
        SectionTitle("Quiz me from the classified")
        Row(modifier = Modifier.fillMaxWidth()) {
            MsChip("All topics", selected = topic.isEmpty()) { topic = "" }
        }
        Spacer(Modifier.height(4.dp))
        for (t in topics.chunked(3)) {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                t.forEach { name ->
                    MsChip(name, selected = topic == name) { topic = name }
                    Spacer(Modifier.width(6.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row {
            MsButton("5 questions") {
                quiz = Tutor.questionsFor(topic, 5)
                showAnswers = false
            }
            Spacer(Modifier.width(6.dp))
            MsButton("Exam-style", primary = false) {
                val t = topic.ifBlank { topics.firstOrNull() ?: "Physics" }
                quiz = QuestionGen.generateSet(t, 3)
                showAnswers = false
            }
        }
        if (quiz.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                MsText("${quiz.size} questions ready", size = 12f, color = Dim, modifier = Modifier.weight(1f))
                MsButton(if (showAnswers) "Hide answers" else "Show answers", primary = false) { showAnswers = !showAnswers }
            }
            quiz.forEachIndexed { i, q ->
                MsCard(accent = Edge, modifier = Modifier.padding(top = 6.dp)) {
                    Column {
                        MsText("Q${i + 1} • ${q.topic} • ${q.marks} mark${if (q.marks == 1) "" else "s"}", size = 11f, color = Amber)
                        Spacer(Modifier.height(2.dp))
                        MsText(q.text, size = 14f, color = Ink)
                        if (q.options.isNotEmpty() && q.options.size <= 5 && q.options.all { !it.contains(" | ") }) {
                            q.options.forEachIndexed { oi, opt -> MsText(('A' + oi) + ". " + opt, size = 12f, color = Dim) }
                        }
                        if (showAnswers) {
                            Spacer(Modifier.height(4.dp))
                            MsText(q.model, size = 13f, color = Green)
                            q.points.forEach { p -> MsText("• ${p.text} (${p.marks})", size = 12f, color = Dim) }
                        } else {
                            Spacer(Modifier.height(4.dp))
                            MsText("Tap Show answers when you have tried it.", size = 11f, color = Dim)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ------------------------------ PRACTICE ------------------------------

@Composable
fun PracticeScreen(store: Store, ctx: Context, refresh: () -> Unit) {
    var mode by remember { mutableStateOf("Grade") }
    val col = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(col)) {
        TopBar("Practice")
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("Grade", "Cards", "Drill", "Stats").forEach { m ->
                MsChip(m, selected = mode == m) { mode = m }
                Spacer(Modifier.width(5.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        when (mode) {
            "Grade" -> GradePane(store, ctx, refresh)
            "Cards" -> CardsPane(store, refresh)
            "Drill" -> DrillPane(store, ctx, refresh)
            else -> StatsPane(store)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun QuestionAnswerBox(store: Store, ctx: Context, q: Question, refresh: () -> Unit, onGraded: () -> Unit = {}) {
    var typed by remember(q.id) { mutableStateOf("") }
    var selected by remember(q.id) { mutableStateOf("") }
    var result by remember(q.id) { mutableStateOf<GradeResult?>(null) }
    Column {
        MsText(q.topic + " • " + q.marks + " mark" + (if (q.marks == 1) "" else "s") + (if (q.isExamStyle) " • exam-style" else ""), size = 11f, color = Amber)
        Spacer(Modifier.height(3.dp))
        MsText(q.text, size = 15f, color = Ink)
        Spacer(Modifier.height(8.dp))
        val opts: List<String> = if (q.options.size == 1 && q.options[0].contains(" | ")) q.options[0].split(" | ") else q.options
        val isMcq = q.type == "mcq" && opts.isNotEmpty()
        if (isMcq) {
            opts.forEachIndexed { i, opt ->
                val letter = ('A' + i).toString()
                val sel = selected == letter
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    .background(if (sel) Green else Panel2, RoundedCornerShape(8.dp))
                    .border(1.dp, if (sel) Green else Edge, RoundedCornerShape(8.dp))
                    .clickable { if (result == null) selected = letter }
                    .padding(10.dp)) {
                    MsText("$letter. $opt", size = 13f, color = if (sel) Bg else Ink)
                }
            }
        } else {
            MsField(typed, { typed = it }, "Type your answer like an exam script", singleLine = false)
        }
        Spacer(Modifier.height(6.dp))
        if (result == null) {
            Row {
                MsButton("Mark my answer") {
                    val res = GradingEngine.grade(q, typed, selected)
                    result = res
                    store.recordGrade(q, res)
                    onGraded()
                    refresh()
                }
                Spacer(Modifier.width(6.dp))
                MsButton("Ask Pally", primary = false) {
                    store.askPally(ctx, "Mark Scheme: I answered this ${q.topic} question: ${q.text}\nMy answer: ${typed.ifBlank { selected }}")
                }
            }
        } else {
            val r = result!!
            MsCard(accent = if (r.correct) Green else Amber) {
                Column {
                    MsText("${r.earned} / ${r.total} marks", size = 18f, color = if (r.correct) Green else Amber)
                    Spacer(Modifier.height(4.dp))
                    if (r.hits.isNotEmpty()) {
                        MsText("Credited", size = 12f, color = Green)
                        r.hits.forEach { p -> MsText("✓ ${p.text} (${p.marks})", size = 13f, color = Ink) }
                    }
                    if (r.missed.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        MsText("Missed — added to your cards", size = 12f, color = Amber)
                        r.missed.forEach { p -> MsText("✗ ${p.text} (${p.marks})", size = 13f, color = Ink) }
                    }
                    Spacer(Modifier.height(6.dp))
                    MsText("Your answer", size = 12f, color = Dim)
                    MsText(if (typed.isNotBlank()) typed else if (selected.isNotBlank()) "Option $selected" else "(empty)", size = 13f, color = Ink)
                    Spacer(Modifier.height(6.dp))
                    MsText("Model answer", size = 12f, color = Green)
                    MsText(q.model, size = 13f, color = Ink)
                    Spacer(Modifier.height(4.dp))
                    MsText(r.feedback, size = 12f, color = Dim)
                }
            }
        }
    }
}

@Composable
fun GradePane(store: Store, ctx: Context, refresh: () -> Unit) {
    var topic by remember { mutableStateOf("") }
    var q by remember { mutableStateOf<Question?>(null) }
    val topics = store.topicNames()
    MsText("Pick a topic or go random, answer, and it is marked like an examiner against the mark scheme.", size = 12f, color = Dim)
    Spacer(Modifier.height(6.dp))
    for (row in (listOf("") + topics).chunked(3)) {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            row.forEach { t ->
                MsChip(t.ifEmpty { "Any topic" }, selected = topic == t) { topic = t; q = null }
                Spacer(Modifier.width(5.dp))
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    Row {
        MsButton("New question") {
            val list = Tutor.questionsFor(topic, 12)
            q = if (list.isNotEmpty()) list[(Math.random() * list.size).toInt()] else null
            if (q == null) q = QuestionGen.generate(topic.ifBlank { "Physics" })
            store.ensureCardsForQuestion(q!!)
            refresh()
        }
        Spacer(Modifier.width(6.dp))
        MsButton("Exam-style", primary = false) {
            q = QuestionGen.generate(topic.ifBlank { "Physics" })
            store.ensureCardsForQuestion(q!!)
            refresh()
        }
    }
    Spacer(Modifier.height(8.dp))
    q?.let { question ->
        MsCard(accent = Edge) { QuestionAnswerBox(store, ctx, question, refresh) }
    } ?: MsText("Tap New question to start.", color = Dim)
}

@Composable
fun CardsPane(store: Store, refresh: () -> Unit) {
    val now = System.currentTimeMillis()
    val plan = Fsrs.planToday(store.cards, store.exams, now, 40)
    var idx by remember { mutableStateOf(0) }
    var showBack by remember { mutableStateOf(false) }
    if (plan.isEmpty()) {
        MsText("No cards yet. Answer questions in Grade and missed points become cards.", color = Dim)
        return
    }
    val safe = idx.coerceIn(0, plan.size - 1)
    val card = plan[safe]
    MsText("Card ${safe + 1} of ${plan.size} • ${card.topic}", size = 12f, color = Dim)
    Spacer(Modifier.height(6.dp))
    MsCard(accent = Green) {
        Column {
            MsText(card.front, size = 15f, color = Ink)
            if (showBack) {
                Spacer(Modifier.height(8.dp))
                MsText("Answer", size = 12f, color = Green)
                MsText(card.back, size = 14f, color = Ink)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    if (!showBack) {
        MsButton("Show answer") { showBack = true }
    } else {
        MsText("How did you do? (FSRS schedules the next review)", size = 12f, color = Dim)
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MsButton("Again", primary = false) { store.reviewCard(card.questionId, 1); showBack = false; idx++; refresh() }
            MsButton("Hard", primary = false) { store.reviewCard(card.questionId, 2); showBack = false; idx++; refresh() }
            MsButton("Good") { store.reviewCard(card.questionId, 3); showBack = false; idx++; refresh() }
            MsButton("Easy", primary = false) { store.reviewCard(card.questionId, 4); showBack = false; idx++; refresh() }
        }
    }
    Spacer(Modifier.height(8.dp))
    MsText("Due now: ${store.cards.count { it.reps > 0 && Fsrs.isDue(it, now) }} • New: ${store.cards.count { it.reps == 0 }}", size = 12f, color = Dim)
}

@Composable
fun DrillPane(store: Store, ctx: Context, refresh: () -> Unit) {
    var endAt by remember { mutableStateOf(0L) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var questions by remember { mutableStateOf<List<Question>>(emptyList()) }
    var qIndex by remember { mutableStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    var earned by remember { mutableStateOf(0) }
    var total by remember { mutableStateOf(0) }
    LaunchedEffect(endAt) {
        while (endAt > 0 && System.currentTimeMillis() < endAt) {
            delay(500)
            now = System.currentTimeMillis()
        }
        if (endAt > 0 && System.currentTimeMillis() >= endAt) finished = true
    }
    if (endAt == 0L) {
        MsText("A 10-minute drill gives you a mixed run of questions from your weakest topics and everywhere else.", size = 12f, color = Dim)
        Spacer(Modifier.height(8.dp))
        MsButton("Start 10-minute drill") {
            val bank = store.allQuestions().shuffled()
            questions = bank.take(25)
            qIndex = 0; earned = 0; total = 0; finished = false
            endAt = System.currentTimeMillis() + 10 * 60 * 1000L
            now = System.currentTimeMillis()
        }
    } else if (finished) {
        MsCard(accent = Green) {
            Column {
                MsText("Drill finished", size = 18f, color = Green)
                MsText("Score: $earned / $total marks in 10 minutes", size = 14f, color = Ink)
                Spacer(Modifier.height(6.dp))
                MsButton("New drill") { endAt = 0L; finished = false }
            }
        }
    } else {
        val left = ((endAt - now) / 1000).coerceAtLeast(0)
        MsText("Time left: ${left / 60}:${String.format("%02d", left % 60)} • Score $earned/$total", size = 13f, color = Amber)
        Spacer(Modifier.height(6.dp))
        if (questions.isEmpty() || qIndex >= questions.size) {
            MsText("Out of questions. Total $earned/$total", color = Green)
        } else {
            val q = questions[qIndex]
            MsCard(accent = Edge) {
                Column {
                    QuestionAnswerBox(store, ctx, q, refresh) { }
                    Spacer(Modifier.height(6.dp))
                    MsButton("Next question", primary = false) {
                        val recent = store.attempts.lastOrNull()
                        if (recent != null && recent.questionId == q.id) { earned += recent.earned; total += recent.total }
                        qIndex++
                        refresh()
                    }
                }
            }
        }
    }
}

@Composable
fun StatsPane(store: Store) {
    val now = System.currentTimeMillis()
    MsCard(accent = Green) {
        Column {
            MsText("Streak: ${Fsrs.streak(store.attempts, now)} days", size = 16f, color = Green)
            MsText("Attempts: ${store.attempts.size} • Cards: ${store.cards.size}", size = 13f, color = Ink)
            val earned = store.attempts.sumOf { it.earned }
            val total = store.attempts.sumOf { it.total }
            MsText("Overall: $earned / $total (${if (total > 0) (earned * 100 / total) else 0}%)", size = 13f, color = Ink)
        }
    }
    SectionTitle("Weak-topic heatmap")
    val heat = Fsrs.heatByTopic(store.attempts)
    if (heat.isEmpty()) MsText("Answer some questions to see your heatmap.", color = Dim)
    heat.entries.sortedBy { it.value.first }.forEach { (topic, v) ->
        val acc = v.first
        val color = when {
            acc >= 0.8 -> Green
            acc >= 0.5 -> Amber
            else -> Danger
        }
        Column(modifier = Modifier.padding(vertical = 3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MsText(topic, size = 13f, color = Ink, modifier = Modifier.weight(1f))
                MsText("${(acc * 100).roundToInt()}% (${v.second})", size = 12f, color = color)
            }
            Box(modifier = Modifier.fillMaxWidth().height(8.dp).background(Panel2, RoundedCornerShape(4.dp))) {
                Box(modifier = Modifier.fillMaxWidth(acc.toFloat().coerceIn(0.02f, 1f)).height(8.dp).background(color, RoundedCornerShape(4.dp)))
            }
        }
    }
    SectionTitle("Weakest lessons")
    val byLesson = Fsrs.heatByLesson(store.attempts, store.allQuestions())
    byLesson.entries.sortedBy { it.value.first }.take(5).forEach { (lid, v) ->
        MsText("${store.lessonTitle(lid)} — ${(v.first * 100).roundToInt()}% (${v.second})", size = 12f, color = if (v.first < 0.5) Danger else Amber)
    }
}

// ------------------------------ EXAMS ------------------------------

@Composable
fun ExamsScreen(store: Store, ctx: Context, refresh: () -> Unit) {
    var topic by remember { mutableStateOf("") }
    var count by remember { mutableStateOf(5) }
    var minutes by remember { mutableStateOf(10) }
    var runner by remember { mutableStateOf<List<Question>>(emptyList()) }
    var running by remember { mutableStateOf(false) }
    var qIdx by remember { mutableStateOf(0) }
    var answers by remember { mutableStateOf<MutableMap<String, String>>(mutableMapOf()) }
    var selections by remember { mutableStateOf<MutableMap<String, String>>(mutableMapOf()) }
    var startAt by remember { mutableStateOf(0L) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var results by remember { mutableStateOf<MockResult?>(null) }
    var newSubject by remember { mutableStateOf("") }
    var newDate by remember { mutableStateOf("") }
    val topics = store.topicNames()
    LaunchedEffect(running) {
        while (running) {
            delay(500)
            now = System.currentTimeMillis()
        }
    }
    val col = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(col)) {
        TopBar("Exams & Mock papers")
        if (running && runner.isNotEmpty()) {
            val elapsed = ((now - startAt) / 1000).toInt()
            val left = (minutes * 60 - elapsed).coerceAtLeast(0)
            MsCard(accent = Amber) {
                Column {
                    MsText("Mock in progress • ${left / 60}:${String.format("%02d", left % 60)} left", size = 14f, color = Amber)
                    MsText("Question ${qIdx + 1} of ${runner.size}", size = 12f, color = Dim)
                }
            }
            if (qIdx < runner.size) {
                val q = runner[qIdx]
                Spacer(Modifier.height(8.dp))
                val isMcq = q.type == "mcq" && q.options.isNotEmpty()
                MsCard(accent = Edge) {
                    Column {
                        MsText(q.topic + " • " + q.marks + " marks", size = 11f, color = Amber)
                        Spacer(Modifier.height(3.dp))
                        MsText(q.text, size = 15f, color = Ink)
                        Spacer(Modifier.height(6.dp))
                        val mopts: List<String> = if (q.options.size == 1 && q.options[0].contains(" | ")) q.options[0].split(" | ") else q.options
                        val mmcq = q.type == "mcq" && mopts.isNotEmpty()
                        if (mmcq) {
                            mopts.forEachIndexed { i, opt ->
                                val letter = ('A' + i).toString()
                                val sel = selections[q.id] == letter
                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                    .background(if (sel) Green else Panel2, RoundedCornerShape(8.dp))
                                    .border(1.dp, if (sel) Green else Edge, RoundedCornerShape(8.dp))
                                    .clickable { val m = selections.toMutableMap(); m[q.id] = letter; selections = m }
                                    .padding(9.dp)) {
                                    MsText("$letter. $opt", size = 13f, color = if (sel) Bg else Ink)
                                }
                            }
                        } else {
                            MsField(answers[q.id] ?: "", { v ->
                                val m = answers.toMutableMap(); m[q.id] = v; answers = m
                            }, if (mmcq) "Choose A, B, C or D" else "Your answer", singleLine = false)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    MsButton(if (qIdx == runner.size - 1) "Finish paper" else "Next question") {
                        if (qIdx == runner.size - 1) {
                            val res = finishMock(store, runner, answers, selections, startAt, minutes)
                            results = res
                            running = false
                            refresh()
                        } else qIdx++
                    }
                    Spacer(Modifier.width(6.dp))
                    MsButton("Hand in now", primary = false) {
                        val res = finishMock(store, runner, answers, selections, startAt, minutes)
                        results = res
                        running = false
                        refresh()
                    }
                }
            }
            return@Column
        }
        if (results != null) {
            val r = results!!
            MsCard(accent = Green) {
                Column {
                    MsText("${r.name}: ${r.earned} / ${r.total} marks", size = 17f, color = Green)
                    val pct = if (r.total > 0) r.earned * 100.0 / r.total else 0.0
                    MsText("${pct.roundToInt()}% • predicted grade ${Fsrs.predictedGrade(pct)}", size = 14f, color = Amber)
                    MsText("Finished in ${r.minutes} min • ${r.perQuestion.take(6).joinToString(" | ")}", size = 11f, color = Dim)
                    if (r.reviseIds.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        MsText("Revise these (added to your cards):", size = 12f, color = Green)
                        r.reviseIds.take(8).forEach { id ->
                            store.allQuestions().find { it.id == id }?.let { q ->
                                MsText("• ${q.topic}: ${q.text.take(90)}", size = 12f, color = Ink)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    MsButton("New mock") { results = null; runner = emptyList(); answers = mutableMapOf(); selections = mutableMapOf() }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        SectionTitle("Build a mock paper")
        Row(modifier = Modifier.fillMaxWidth()) {
            MsChip("All topics", selected = topic.isEmpty()) { topic = "" }
        }
        Spacer(Modifier.height(4.dp))
        for (t in topics.chunked(3)) {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                t.forEach { name ->
                    MsChip(name, selected = topic == name) { topic = name }
                    Spacer(Modifier.width(5.dp))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MsText("Questions: $count", modifier = Modifier.weight(1f), size = 13f)
            MsButton("-", primary = false) { count = (count - 1).coerceAtLeast(1) }
            Spacer(Modifier.width(6.dp))
            MsButton("+", primary = false) { count = (count + 1).coerceAtMost(30) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MsText("Minutes: $minutes", modifier = Modifier.weight(1f), size = 13f)
            MsButton("-", primary = false) { minutes = (minutes - 5).coerceAtLeast(5) }
            Spacer(Modifier.width(6.dp))
            MsButton("+", primary = false) { minutes = (minutes + 5).coerceAtMost(120) }
        }
        Spacer(Modifier.height(6.dp))
        MsButton("Start mock") {
            val pool = Tutor.questionsFor(topic, 40)
            val picked = if (pool.size >= count) pool.take(count) else pool + QuestionGen.generateSet(topic.ifBlank { "Physics" }, count - pool.size)
            if (picked.isNotEmpty()) {
                runner = picked
                qIdx = 0; answers = mutableMapOf(); selections = mutableMapOf()
                startAt = System.currentTimeMillis(); now = startAt
                running = true; results = null
            }
        }
        SectionTitle("Exam dates")
        store.exams.forEach { e ->
            val t = Fsrs.parseDate(e.date)
            val d = if (t != null) Fsrs.daysBetween(System.currentTimeMillis(), t) else -1
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                MsText("${e.subject} — ${e.date}" + if (d >= 0) " (in $d d)" else "", modifier = Modifier.weight(1f), size = 13f, color = Ink)
                MsText("Remove", size = 12f, color = Danger, modifier = Modifier.clickable {
                    store.exams.remove(e); store.save(); refresh()
                })
            }
        }
        Spacer(Modifier.height(6.dp))
        Row {
            MsField(newSubject, { newSubject = it }, "Subject", modifier = Modifier.weight(1f))
            Spacer(Modifier.width(6.dp))
            MsField(newDate, { newDate = it }, "YYYY-MM-DD", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
        MsButton("Add exam date", primary = false) {
            if (newSubject.isNotBlank() && Fsrs.parseDate(newDate) != null) {
                store.exams.add(ExamDate(newSubject.trim(), newDate.trim()))
                store.save()
                newSubject = ""; newDate = ""
                refresh()
            }
        }
        if (store.mocks.isNotEmpty()) {
            SectionTitle("Past mocks")
            store.mocks.reversed().take(5).forEach { m ->
                MsText("${m.name}: ${m.earned}/${m.total} (${if (m.total > 0) m.earned * 100 / m.total else 0}%) • ${m.minutes} min", size = 12f, color = Dim)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

fun finishMock(store: Store, qs: List<Question>, answers: Map<String, String>, selections: Map<String, String>, startAt: Long, minutesAllowed: Int): MockResult {
    var earned = 0
    var total = 0
    val per = ArrayList<String>()
    val revise = ArrayList<String>()
    for (q in qs) {
        val res = GradingEngine.grade(q, answers[q.id] ?: "", selections[q.id] ?: "")
        earned += res.earned
        total += res.total
        per.add("${res.earned}/${res.total}")
        store.recordGrade(q, res)
        if (res.earned < res.total) revise.add(q.id)
    }
    val spent = ((System.currentTimeMillis() - startAt) / 60000).toInt().coerceAtLeast(1)
    val mr = MockResult(System.currentTimeMillis(), "Mock paper", earned, total, spent.coerceAtMost(minutesAllowed), per, revise)
    store.mocks.add(mr)
    store.save()
    return mr
}
