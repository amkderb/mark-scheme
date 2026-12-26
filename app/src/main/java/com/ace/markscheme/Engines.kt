package com.ace.markscheme

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

// ------------------------- GRADING ENGINE -------------------------

object GradingEngine {

    fun grade(question: Question, typedAnswer: String, selectedOption: String): GradeResult {
        if (question.type == "mcq" && question.options.isNotEmpty()) {
            val ans = question.answer.trim().uppercase(Locale.ROOT)
            val chosenRaw = selectedOption.trim()
            val chosen = if (chosenRaw.length == 1 && chosenRaw[0] in 'A'..'Z') chosenRaw
            else if (chosenRaw.length == 1 && chosenRaw[0] in 'a'..'z') chosenRaw.uppercase(Locale.ROOT)
            else letterOfOption(question, chosenRaw)
            val ok = chosen.uppercase(Locale.ROOT).startsWith(ans) && ans.isNotEmpty()
            return GradeResult(
                earned = if (ok) question.marks else 0,
                total = question.marks,
                hits = if (ok) listOf(MarkPoint("Correct option " + ans, question.marks, emptyList())) else emptyList(),
                missed = if (ok) emptyList() else question.points.ifEmpty { listOf(MarkPoint(question.model, question.marks, emptyList())) },
                feedback = if (ok) "Correct. " + question.model else "Not quite. Correct answer: " + correctOptionText(question) + ". " + question.model,
                correct = ok
            )
        }
        return gradeWritten(question, typedAnswer)
    }

    private fun letterOfOption(q: Question, text: String): String {
        val idx = q.options.indexOfFirst { it.equals(text, true) }
        if (idx < 0) return ""
        return ('A' + idx).toString()
    }

    fun correctOptionText(q: Question): String {
        if (q.options.isEmpty()) return q.model
        val letters = "ABCDEFGH"
        if (q.options.size > 1 && q.options.any { it.contains(" | ") }) {
            // combined MCQ question stored with options joined
            val target = q.answer.trim().uppercase(Locale.ROOT).firstOrNull() ?: 'A'
            val parts = q.options[0].split(" | ")
            val i = target - 'A'
            return if (i in parts.indices) parts[i] else q.options[0]
        }
        val i = (q.answer.trim().uppercase(Locale.ROOT).firstOrNull() ?: 'A') - 'A'
        if (i in q.options.indices) {
            val letter = letters.getOrElse(i) { '?' }
            return "$letter. " + q.options[i]
        }
        return q.answer
    }

    fun gradeWritten(question: Question, typedAnswer: String): GradeResult {
        val answer = typedAnswer.trim()
        if (answer.isEmpty()) {
            return GradeResult(0, question.marks, emptyList(), question.points,
                "No answer written. Model answer: " + question.model, false)
        }
        val points = question.points.ifEmpty {
            // build fallback points from model answer for imported questions without mark scheme
            val sents = Text.sentences(question.model).ifEmpty { listOf(question.model) }
            val per = max(1, question.marks / max(1, sents.size))
            sents.take(question.marks).map { MarkPoint(it, per, keyWordsOf(it)) }
        }
        val hits = ArrayList<MarkPoint>()
        val missed = ArrayList<MarkPoint>()
        for (p in points) {
            val matched = matchPoint(answer, p)
            if (matched) hits.add(p) else missed.add(p)
        }
        var earned = hits.sumOf { it.marks }
        var total = points.sumOf { it.marks }
        if (total <= 0) total = question.marks
        if (earned > question.marks) earned = question.marks
        if (total > question.marks && question.marks > 0) {
            // scale down proportionally to the official marks
            earned = (earned.toDouble() * question.marks / total).roundToInt()
            total = question.marks
        }
        val sb = StringBuilder()
        if (missed.isEmpty()) sb.append("Full marks. ")
        else sb.append("You scored $earned/$total. ")
        if (hits.isNotEmpty()) sb.append("Credited: ").append(hits.joinToString("; ") { it.text }).append(". ")
        if (missed.isNotEmpty()) sb.append("Missed: ").append(missed.joinToString("; ") { it.text }).append(". ")
        return GradeResult(earned, total, hits, missed, sb.toString().trim(), earned >= total && total > 0)
    }

    fun matchPoint(answer: String, p: MarkPoint): Boolean {
        if (p.keywords.isEmpty()) {
            val modelStems = Text.stems(p.text)
            if (modelStems.isEmpty()) return false
            val aStems = Text.stems(answer)
            val hit = modelStems.count { ms ->
                aStems.any { it == ms || it.contains(ms) || ms.contains(it) && it.length > 3 }
            }
            return hit * 1.0 / modelStems.size >= 0.5
        }
        // point matches when enough of its keywords are present (at least 1 for single-keyword points,
        // most of them for multi-keyword points)
        val need = if (p.keywords.size <= 2) 1 else max(1, (p.keywords.size + 1) / 2)
        var hits = 0
        for (k in p.keywords) if (Text.containsKeyword(answer, k)) hits++
        return hits >= need
    }

    fun keyWordsOf(sentence: String): List<String> {
        val toks = Text.contentTokens(sentence).map { it.lowercase(Locale.ROOT) }.distinct()
        return toks.sortedByDescending { it.length }.take(4)
    }
}

// ------------------------- FSRS STUDY ENGINE -------------------------

object Fsrs {
    private const val DAY_MS = 86_400_000L
    // FSRS-4.5 default weights
    private val w = doubleArrayOf(
        0.4, 0.6, 2.4, 5.8, 4.93, 0.94, 0.86, 0.01, 1.49, 0.14, 0.94, 2.18, 0.05, 0.34, 1.26, 0.29, 2.61
    )
    private const val DECAY = -0.5
    private const val FACTOR = 19.0 / 81.0
    private const val TARGET_R = 0.9

    fun newCard(q: Question, now: Long = System.currentTimeMillis()): CardState = CardState(
        questionId = q.id, lessonId = q.lessonId, topic = q.topic,
        front = q.text, back = q.model.ifEmpty { GradingEngine.correctOptionText(q) },
        due = now, stability = 0.0, difficulty = 0.0, reps = 0, lapses = 0, lastReview = 0, state = 0
    )

    fun retrievability(card: CardState, now: Long): Double {
        if (card.stability <= 0.0) return 0.0
        val elapsedDays = max(0.0, (now - card.lastReview).toDouble() / DAY_MS)
        return (1.0 + FACTOR * elapsedDays / card.stability).pow(DECAY)
    }

    /** grade: 1 Again, 2 Hard, 3 Good, 4 Easy */
    fun review(card: CardState, grade: Int, now: Long): CardState {
        val g = grade.coerceIn(1, 4)
        var s = card.stability
        var d = card.difficulty
        val reps = card.reps + 1
        val lapses = if (g == 1) card.lapses + 1 else card.lapses
        val state = if (g == 1) 2 else 1

        if (card.state == 0 || s <= 0.0) {
            s = w[g - 1]
            d = w[4] - (g - 3) * w[5]
            d = d.coerceIn(1.0, 10.0)
        } else {
            val r = retrievability(card, now)
            val dNew = d - w[6] * (g - 3)
            d = (w[7] * (w[4] - (3 - 3) * w[5]) + (1 - w[7]) * dNew).coerceIn(1.0, 10.0)
            if (g == 1) {
                s = w[11] * d.pow(-w[12]) * ((s + 1).pow(w[13]) - 1) * exp((1 - r) * w[14])
            } else {
                val hardPenalty = if (g == 2) w[15] else 1.0
                val easyBonus = if (g == 4) w[16] else 1.0
                s = s * (1 + exp(w[8]) * (11 - d) * s.pow(-w[9]) * (exp((1 - r) * w[10]) - 1) * hardPenalty * easyBonus)
            }
            s = s.coerceIn(0.2, 3650.0)
        }
        val intervalDays = max(0.0, (s / FACTOR) * (TARGET_R.pow(1 / DECAY) - 1))
        val due = now + max(1.0, intervalDays).toLong() * DAY_MS
        return card.copy(
            stability = s, difficulty = d, reps = reps, lapses = lapses,
            lastReview = now, due = due, state = state
        )
    }

    fun isDue(card: CardState, now: Long): Boolean = card.due <= now

    fun todayList(cards: List<CardState>, now: Long, limit: Int = 30): List<CardState> {
        val due = cards.filter { it.reps > 0 && isDue(it, now) }.sortedBy { it.due }
        val fresh = cards.filter { it.reps == 0 }
        return (due + fresh).take(limit)
    }

    // ---------- exam planner ----------

    fun parseDate(s: String): Long? {
        return try {
            val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            f.parse(s)?.time
        } catch (e: Exception) { null }
    }

    fun daysBetween(now: Long, dateMs: Long): Int {
        val a = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        val b = Calendar.getInstance().apply { timeInMillis = dateMs; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        return ((b.timeInMillis - a.timeInMillis) / DAY_MS).toInt()
    }

    /** Plan for today: nearest exam first, due cards first, rebuilds every day on its own. */
    fun planToday(cards: List<CardState>, exams: List<ExamDate>, now: Long, limit: Int = 25): List<CardState> {
        val upcoming = exams.mapNotNull { e ->
            val t = parseDate(e.date); if (t != null && daysBetween(now, t) >= 0) e to t else null
        }.sortedBy { it.second }
        val due = cards.filter { it.reps > 0 && isDue(it, now) }.sortedBy { it.due }
        val fresh = cards.filter { it.reps == 0 }
        val out = ArrayList<CardState>()
        out.addAll(due)
        // weight fresh cards toward the subject with the nearest exam
        val nearest = upcoming.firstOrNull()?.first?.subject
        val priorityFresh = if (nearest != null) fresh.filter { it.topic.contains(nearest, true) || nearest.isEmpty() } else fresh
        out.addAll(priorityFresh)
        out.addAll(fresh)
        return out.distinctBy { it.questionId }.take(limit)
    }

    fun streak(attempts: List<Attempt>, now: Long): Int {
        if (attempts.isEmpty()) return 0
        val cal = Calendar.getInstance()
        val days = attempts.map { a ->
            cal.timeInMillis = a.at
            "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
        }.toSet()
        var s = 0
        val c = Calendar.getInstance()
        c.timeInMillis = now
        while (true) {
            val key = "${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}"
            if (days.contains(key)) s++ else if (s == 0) {
                // allow today to be still empty
                c.add(Calendar.DAY_OF_YEAR, -1)
                val key2 = "${c.get(Calendar.YEAR)}-${c.get(Calendar.DAY_OF_YEAR)}"
                if (days.contains(key2)) { s++; continue } else break
            } else break
            c.add(Calendar.DAY_OF_YEAR, -1)
        }
        return s
    }

    /** heat map: accuracy per topic from attempts (0..1), with count */
    fun heatByTopic(attempts: List<Attempt>): Map<String, Pair<Double, Int>> {
        val by = attempts.groupBy { it.topic.ifEmpty { "General" } }
        return by.mapValues { (_, list) ->
            val earned = list.sumOf { it.earned }
            val total = list.sumOf { it.total }
            (if (total > 0) earned.toDouble() / total else 0.0) to list.size
        }
    }

    fun heatByLesson(attempts: List<Attempt>, questions: List<Question>): Map<String, Pair<Double, Int>> {
        val qById = questions.associateBy { it.id }
        val by = attempts.groupBy { qById[it.questionId]?.lessonId ?: it.topic }
        return by.mapValues { (_, list) ->
            val earned = list.sumOf { it.earned }
            val total = list.sumOf { it.total }
            (if (total > 0) earned.toDouble() / total else 0.0) to list.size
        }
    }

    fun predictedGrade(percent: Double): String = when {
        percent >= 90 -> "9"
        percent >= 80 -> "8"
        percent >= 70 -> "7"
        percent >= 60 -> "6"
        percent >= 50 -> "5"
        percent >= 40 -> "4"
        percent >= 30 -> "3"
        percent >= 20 -> "2"
        else -> "1"
    }
}

// ------------------------- LOCAL AI TUTOR -------------------------

data class TutorHit(
    val source: String = "",
    val topic: String = "",
    val lessonTitle: String = "",
    val lessonId: String = "",
    val score: Double = 0.0,
    val snippet: String = "",
    val questionId: String = ""
)

object Tutor {
    private data class Doc(
        val source: String, val topic: String, val lessonId: String,
        val title: String, val text: String, val tokens: List<String>, val stems: Map<String, Int>
    )

    private var docs: List<Doc> = emptyList()
    private var idf: Map<String, Double> = emptyMap()
    private var allQuestions: List<Question> = emptyList()
    private var builtKey: String = ""

    fun index(sources: List<SourceDoc>) {
        val key = sources.joinToString("|") { it.id + it.addedAt } + "#" + sources.sumOf { s -> s.topics.sumOf { t -> t.lessons.size } }
        if (key == builtKey && docs.isNotEmpty()) return
        val d = ArrayList<Doc>()
        val qs = ArrayList<Question>()
        for (s in sources) for (t in s.topics) for (l in t.lessons) {
            val toks = Text.contentTokens(l.title + " " + l.text)
            val counts = HashMap<String, Int>()
            toks.forEach { val st = Text.stem(it); counts[st] = (counts[st] ?: 0) + 1 }
            d.add(Doc(s.name, t.name, l.id, l.title, l.text, toks, counts))
            qs.addAll(l.questions.ifEmpty { emptyList() })
            if (l.questions.isEmpty()) {
                // fall back: questions stored at source level? none
            }
        }
        // also gather any questions attached directly
        for (s in sources) for (t in s.topics) for (l in t.lessons) qs.addAll(l.questions)
        docs = d
        allQuestions = qs.distinctBy { it.id }
        val df = HashMap<String, Int>()
        for (doc in d) for (st in doc.stems.keys) df[st] = (df[st] ?: 0) + 1
        val n = max(1, d.size)
        idf = df.mapValues { (_, v) -> kotlin.math.ln(1.0 + (n - v + 0.5) / (v + 0.5)) }
        builtKey = key
    }

    fun search(query: String, limit: Int = 3): List<TutorHit> {
        val qStems = Text.stems(query)
        if (qStems.isEmpty() || docs.isEmpty()) return emptyList()
        val qSyn = qStems.mapNotNull { Text.synOf(it) }.toSet()
        val scored = ArrayList<TutorHit>()
        for (doc in docs) {
            var score = 0.0
            val docLen = max(1, doc.tokens.size)
            for (qs in qStems) {
                val tf = doc.stems[qs] ?: 0
                if (tf > 0) score += (idf[qs] ?: 0.5) * (tf * 2.5 / (tf + 1.5 * docLen / 100.0 + 0.5))
            }
            // synonym expansion
            for (ds in doc.stems.keys) {
                val dSyn = Text.synOf(ds)
                if (dSyn != null && qSyn.contains(dSyn)) score += (idf[ds] ?: 0.5) * 0.6
            }
            // title match bonus
            val titleStems = Text.stems(doc.title)
            score += titleStems.count { qStems.contains(it) } * 0.8
            if (score > 0.3) {
                val snippet = bestSentences(doc.text, qStems, 3)
                scored.add(TutorHit(doc.source, doc.topic, doc.title, doc.lessonId, score, snippet))
            }
        }
        return scored.sortedByDescending { it.score }.take(limit)
    }

    private fun bestSentences(text: String, qStems: Set<String>, maxN: Int): String {
        val sents = Text.sentences(text)
        val ranked = sents.map { s ->
            val st = Text.stems(s)
            val overlap = st.count { qStems.contains(it) }
            val synOverlap = st.count { ss -> Text.synOf(ss)?.let { qStems.mapNotNull { q -> Text.synOf(q) }.contains(it) } == true }
            Triple(s, overlap * 2 + synOverlap, s.length)
        }.filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(maxN)
            .map { it.first }
        if (ranked.isEmpty()) return sents.take(maxN).joinToString(" ")
        return ranked.joinToString(" ")
    }

    /** Best matching question for a query (for worked-answer lookup) */
    fun bestQuestion(query: String, topicHint: String = ""): Question? {
        if (allQuestions.isEmpty()) return null
        val qStems = Text.stems(query)
        if (qStems.isEmpty()) return null
        var best: Question? = null
        var bestScore = 0.0
        for (q in allQuestions) {
            val st = Text.stems(q.text + " " + q.label + " " + q.topic)
            var sc = st.count { qStems.contains(it) }.toDouble()
            sc += Text.stems(q.model).count { qStems.contains(it) } * 0.25
            if (topicHint.isNotBlank() && q.topic.equals(topicHint, true)) sc += 1.5
            if (sc > bestScore) { bestScore = sc; best = q }
        }
        return if (bestScore >= 2.0) best else null
    }

    /** Answer a free-text question using retrieval over every indexed lesson and mark scheme */
    fun ask(query: String): String {
        val hits = search(query, 2)
        val bestQ = bestQuestion(query)
        val sb = StringBuilder()
        if (bestQ != null) {
            sb.append("Worked answer (${bestQ.topic} - ${bestQ.label.ifEmpty { "classified question" }}):\n")
            sb.append(bestQ.model).append("\n")
            if (bestQ.points.isNotEmpty()) {
                sb.append("Mark scheme points:\n")
                bestQ.points.forEach { sb.append("- ").append(it.text).append(" (").append(it.marks).append(" mark").append(if (it.marks > 1) "s" else "").append(")\n") }
            }
            sb.append("\n")
        }
        if (hits.isEmpty()) {
            if (bestQ == null) {
                sb.append("I could not find that in your sources. Try different words, import a source that covers it, or use Ask Pally for a deeper answer.")
            }
        } else {
            sb.append("From your sources:\n")
            hits.forEach { h ->
                sb.append("${h.topic} - ${h.lessonTitle} (${h.source}):\n${h.snippet}\n\n")
            }
        }
        return sb.toString().trim()
    }

    fun explain(q: Question): String {
        val sb = StringBuilder()
        if (q.options.isNotEmpty()) {
            sb.append("Correct answer: ").append(GradingEngine.correctOptionText(q)).append("\n\n")
        }
        sb.append("Model answer: ").append(q.model).append("\n")
        if (q.points.isNotEmpty()) {
            sb.append("\nMark scheme:\n")
            q.points.forEach { p -> sb.append("- ").append(p.text).append(" (").append(p.marks).append(")\n") }
        }
        val stems = Text.stems(q.text + " " + q.topic)
        val related = docs.filter { d -> d.topic == q.topic && d.lessonId != q.lessonId }
            .map { d -> d to d.stems.keys.count { stems.contains(it) } }
            .sortedByDescending { it.second }.firstOrNull()?.first
        if (related != null) {
            sb.append("\nRelated lesson: ").append(related.title).append(" - ")
                .append(Text.sentences(related.text).take(2).joinToString(" ")).append("\n")
        }
        return sb.toString().trim()
    }

    fun questionsFor(topic: String, n: Int = 5, seed: Int = 0): List<Question> {
        val pool = allQuestions.filter { topic.isBlank() || it.topic.equals(topic, true) || it.topic.contains(topic, true) }
        val src = pool.ifEmpty { allQuestions }
        return src.shuffled(Random(seed + (seed == 0).let { if (it) System.currentTimeMillis().toInt() else 0 })).take(n)
    }

    fun allTopics(): List<String> = docs.map { it.topic }.distinct()
    fun allQuestions(): List<Question> = allQuestions

    /** Whole bank: questions in the classified set that match the query best */
    fun topQuestions(query: String, limit: Int = 4): List<Question> {
        if (allQuestions.isEmpty()) return emptyList()
        val qStems = Text.stems(query)
        if (qStems.isEmpty()) return emptyList()
        return allQuestions.map { q -> q to Text.stems(q.text).count { qStems.contains(it) } }
            .filter { it.second >= 2 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }
    }

    /** Retrieval context for the online smart AI: best classified question, mark points and source passages. */
    fun contextFor(query: String, maxChars: Int = 8000): String {
        val sb = StringBuilder()
        val bq = bestQuestion(query)
        if (bq != null) {
            sb.append("Classified question (").append(bq.topic).append(", ").append(bq.marks).append(" marks): ")
                .append(bq.text).append("\n")
            if (bq.model.isNotBlank()) sb.append("Worked answer: ").append(bq.model).append("\n")
            if (bq.points.isNotEmpty()) sb.append("Mark scheme points: ")
                .append(bq.points.joinToString("; ") { it.text + " (" + it.marks + ")" }).append("\n")
            sb.append("\n")
        }
        val hits = search(query, 3)
        for (h in hits) {
            sb.append("Source passage (").append(h.topic).append(" - ").append(h.lessonTitle).append("):\n")
                .append(h.snippet).append("\n\n")
        }
        val extra = topQuestions(query, 4)
        for (q in extra) {
            if (bq != null && q.id == bq.id) continue
            sb.append("Related classified question (").append(q.topic).append(", ").append(q.marks).append(" marks): ")
                .append(q.text).append("\n")
        }
        return sb.toString().trim().let { if (it.length > maxChars) it.substring(0, maxChars) else it }
    }

    /** The lesson notes for a topic, for explaining a question. */
    fun lessonTextFor(topic: String, maxChars: Int = 4000): String {
        val out = docs.filter { it.topic.equals(topic, true) }.joinToString("\n\n") { it.text.take(1800) }
        return out.let { if (it.length > maxChars) it.substring(0, maxChars) else it }
    }
}

// ------------------------- EXAM-STYLE QUESTION GENERATOR -------------------------

object QuestionGen {
    private val rnd = Random(System.currentTimeMillis())

    fun generate(topic: String): Question {
        val id = "gen-" + System.currentTimeMillis()
        fun n2(a: Double, b: Double) = ((a + rnd.nextDouble() * (b - a)) * 10).roundToInt() / 10.0
        return when {
            topic.contains("wave", true) -> {
                val f = rnd.nextInt(20, 200).toDouble()
                val lambda = n2(0.5, 6.0)
                val v = f * lambda
                Question(id = id, topic = "Waves", label = "Exam-style generator", type = "calc", marks = 3,
                    text = "A wave has frequency ${f.toInt()} Hz and wavelength $lambda m. State the equation linking wave speed, frequency and wavelength and calculate the wave speed.",
                    model = "v = f x wavelength = ${f.toInt()} x $lambda = ${"%.1f".format(v)} m/s.",
                    points = listOf(
                        MarkPoint("v = f x wavelength", 1, listOf("f", "wavelength")),
                        MarkPoint("Substitutes ${f.toInt()} and $lambda", 1, listOf(f.toInt().toString(), lambda.toString())),
                        MarkPoint("${"%.1f".format(v)} m/s", 1, listOf("%.0f".format(v), "%.1f".format(v), "%.2f".format(v)))
                    ))
            }
            topic.contains("density", true) -> {
                val m = rnd.nextInt(20, 400).toDouble()
                val v = rnd.nextInt(2, 70).toDouble()
                val d = m / v
                Question(id = id, topic = "Density", label = "Exam-style generator", type = "calc", marks = 3,
                    text = "A metal block has mass ${m.toInt()} g and volume ${v.toInt()} cm3. State the equation linking density, mass and volume and calculate the density of the block.",
                    model = "density = mass / volume = ${m.toInt()} / ${v.toInt()} = ${"%.2f".format(d)} g/cm3.",
                    points = listOf(
                        MarkPoint("density = mass / volume", 1, listOf("mass", "volume")),
                        MarkPoint("${m.toInt()} / ${v.toInt()}", 1, listOf(m.toInt().toString(), v.toInt().toString())),
                        MarkPoint("${"%.2f".format(d)} g/cm3", 1, listOf("%.1f".format(d), "%.2f".format(d), "%.0f".format(d)))
                    ))
            }
            topic.contains("pressure", true) -> {
                val f = rnd.nextInt(20, 600).toDouble()
                val a = n2(0.02, 0.5)
                val p = f / a
                Question(id = id, topic = "Pressure", label = "Exam-style generator", type = "calc", marks = 3,
                    text = "A force of ${f.toInt()} N acts on an area of $a m2. State the equation for pressure and calculate the pressure in pascals.",
                    model = "pressure = force / area = ${f.toInt()} / $a = ${"%.0f".format(p)} Pa.",
                    points = listOf(
                        MarkPoint("pressure = force / area", 1, listOf("force", "area")),
                        MarkPoint("${f.toInt()} / $a", 1, listOf(f.toInt().toString(), a.toString())),
                        MarkPoint("${"%.0f".format(p)} Pa", 1, listOf("%.0f".format(p), "%.0f".format(p / 1000) + "000"))
                    ))
            }
            topic.contains("electric", true) -> {
                val i = n2(0.2, 2.5)
                val r = rnd.nextInt(3, 40).toDouble()
                val v = i * r
                Question(id = id, topic = "Electricity", label = "Exam-style generator", type = "calc", marks = 3,
                    text = "A current of $i A flows through a resistor of $r ohms. State the equation linking voltage, current and resistance and calculate the voltage across the resistor.",
                    model = "V = I x R = $i x $r = ${"%.1f".format(v)} V.",
                    points = listOf(
                        MarkPoint("V = I x R", 1, listOf("v", "current", "resistance")),
                        MarkPoint("$i x $r", 1, listOf(i.toString(), r.toInt().toString())),
                        MarkPoint("${"%.1f".format(v)} V", 1, listOf("%.1f".format(v), "%.0f".format(v)))
                    ))
            }
            topic.contains("mechanics", true) || topic.contains("motion", true) -> {
                val m = n2(0.2, 5.0)
                val v = n2(2.0, 12.0)
                val p = m * v
                Question(id = id, topic = "Mechanics", label = "Exam-style generator", type = "calc", marks = 3,
                    text = "An object of mass $m kg moves at $v m/s. State the equation linking momentum, mass and velocity and calculate its momentum.",
                    model = "p = m x v = $m x $v = ${"%.2f".format(p)} kg m/s.",
                    points = listOf(
                        MarkPoint("p = m x v", 1, listOf("mass", "velocity", "momentum")),
                        MarkPoint("$m x $v", 1, listOf(m.toString(), v.toString())),
                        MarkPoint("${"%.2f".format(p)} kg m/s", 1, listOf("%.2f".format(p), "%.1f".format(p), "%.0f".format(p)))
                    ))
            }
            else -> {
                val q = Tutor.questionsFor(topic, 1).firstOrNull()
                q ?: Question(id = id, topic = topic.ifEmpty { "Physics" }, label = "Exam-style generator", type = "written", marks = 2,
                    text = "Explain one key idea from $topic in your own words.",
                    model = "Any correct explanation with the key physics term and a reason.",
                    points = listOf(MarkPoint("Correct key idea", 1, listOf("because", "so")), MarkPoint("Reason given", 1, listOf("because", "so", "therefore"))))
            }
        }
    }

    fun generateSet(topic: String, n: Int): List<Question> = (1..n).map { generate(topic) }
}
