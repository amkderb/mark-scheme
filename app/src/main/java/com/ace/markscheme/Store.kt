package com.ace.markscheme

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

class Store(val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("mark_scheme", Context.MODE_PRIVATE)
    private val dataFile = File(ctx.filesDir, "store.json")

    var sources: MutableList<SourceDoc> = mutableListOf()
    var cards: MutableList<CardState> = mutableListOf()
    var attempts: MutableList<Attempt> = mutableListOf()
    var mocks: MutableList<MockResult> = mutableListOf()
    var exams: MutableList<ExamDate> = mutableListOf()

    var fontSize: Float = 16f
    var boldText: Boolean = true
    var serifText: Boolean = true
    var dailyGoal: Int = 10
    var reminderOn: Boolean = false
    var reminderHour: Int = 18
    var reminderMinute: Int = 0
    var soundRead: Boolean = true
    var aiOnline: Boolean = true

    init {
        load()
    }

    // ------------- loading -------------

    fun load() {
        fontSize = prefs.getFloat("fontSize", 16f)
        boldText = prefs.getBoolean("boldText", true)
        serifText = prefs.getBoolean("serifText", true)
        dailyGoal = prefs.getInt("dailyGoal", 10)
        reminderOn = prefs.getBoolean("reminderOn", false)
        reminderHour = prefs.getInt("reminderHour", 18)
        reminderMinute = prefs.getInt("reminderMinute", 0)
        soundRead = prefs.getBoolean("soundRead", true)
        aiOnline = prefs.getBoolean("aiOnline", true)
        val f = dataFile
        if (!f.exists()) {
            seedBuiltin()
            return
        }
        try {
            val root = JSONObject(f.readText())
            val sa = root.optJSONArray("sources") ?: JSONArray()
            sources = (0 until sa.length()).map { SourceDoc.fromJson(sa.getJSONObject(it)) }.toMutableList()
            val ca = root.optJSONArray("cards") ?: JSONArray()
            cards = (0 until ca.length()).map { CardState.fromJson(ca.getJSONObject(it)) }.toMutableList()
            val aa = root.optJSONArray("attempts") ?: JSONArray()
            attempts = (0 until aa.length()).map {
                val o = aa.getJSONObject(it)
                Attempt(o.optLong("at"), o.optString("questionId"), o.optString("topic"), o.optInt("earned"), o.optInt("total"))
            }.toMutableList()
            val ma = root.optJSONArray("mocks") ?: JSONArray()
            mocks = (0 until ma.length()).map {
                val o = ma.getJSONObject(it)
                val per = mutableListOf<String>()
                val pa = o.optJSONArray("perQuestion") ?: JSONArray()
                for (i in 0 until pa.length()) per.add(pa.optString(i))
                val rev = mutableListOf<String>()
                val ra = o.optJSONArray("reviseIds") ?: JSONArray()
                for (i in 0 until ra.length()) rev.add(ra.optString(i))
                MockResult(o.optLong("at"), o.optString("name"), o.optInt("earned"), o.optInt("total", 100), o.optInt("minutes"), per, rev)
            }.toMutableList()
            val ea = root.optJSONArray("exams") ?: JSONArray()
            exams = (0 until ea.length()).map {
                val o = ea.getJSONObject(it)
                ExamDate(o.optString("subject"), o.optString("date"))
            }.toMutableList()
        } catch (e: Exception) {
            seedBuiltin()
        }
        if (exams.isEmpty()) seedExams()
        if (sources.isEmpty()) seedBuiltin()
    }

    private fun seedExams() {
        exams = mutableListOf(
            ExamDate("Religion", "2027-01-14"),
            ExamDate("Arabic", "2027-01-16"),
            ExamDate("Social", "2027-01-17"),
            ExamDate("Mock 1", "2027-01-20"),
            ExamDate("Mock 1 ends", "2027-01-27")
        )
        save()
    }

    private fun seedBuiltin() {
        try {
            val text = ctx.assets.open("physics_classified.json").bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val topics = ArrayList<Topic>()
            val ta = root.optJSONArray("topics") ?: JSONArray()
            val srcName = root.optString("book", "Physics Classified")
            for (i in 0 until ta.length()) {
                val t = Topic.fromJson(ta.getJSONObject(i), srcName)
                topics.add(t)
            }
            val existing = sources.find { it.id == "physics-classified" }
            if (existing == null) {
                sources.add(0, SourceDoc("physics-classified", srcName, "builtin", "Physics", 0L, topics))
            }
            if (exams.isEmpty()) seedExams()
            save()
        } catch (e: Exception) {
            // leave empty; user can import
        }
    }

    fun save() {
        try {
            val root = JSONObject()
            val sa = JSONArray(); sources.forEach { sa.put(it.toJson()) }
            root.put("sources", sa)
            val ca = JSONArray(); cards.forEach { ca.put(it.toJson()) }
            root.put("cards", ca)
            val aa = JSONArray(); attempts.forEach {
                aa.put(JSONObject().put("at", it.at).put("questionId", it.questionId).put("topic", it.topic).put("earned", it.earned).put("total", it.total))
            }
            root.put("attempts", aa)
            val ma = JSONArray(); mocks.forEach {
                ma.put(JSONObject().put("at", it.at).put("name", it.name).put("earned", it.earned).put("total", it.total)
                    .put("minutes", it.minutes).put("perQuestion", JSONArray(it.perQuestion)).put("reviseIds", JSONArray(it.reviseIds)))
            }
            root.put("mocks", ma)
            val ea = JSONArray(); exams.forEach {
                ea.put(JSONObject().put("subject", it.subject).put("date", it.date))
            }
            root.put("exams", ea)
            dataFile.writeText(root.toString())
        } catch (e: Exception) { }
        prefs.edit()
            .putFloat("fontSize", fontSize)
            .putBoolean("boldText", boldText)
            .putBoolean("serifText", serifText)
            .putInt("dailyGoal", dailyGoal)
            .putBoolean("reminderOn", reminderOn)
            .putInt("reminderHour", reminderHour)
            .putInt("reminderMinute", reminderMinute)
            .putBoolean("soundRead", soundRead)
            .putBoolean("aiOnline", aiOnline)
            .apply()
    }

    // ------------- queries -------------

    fun allQuestions(): List<Question> {
        val out = ArrayList<Question>()
        for (s in sources) for (t in s.topics) for (l in t.lessons) out.addAll(l.questions)
        return out
    }

    fun allLessons(): List<Pair<String, Lesson>> {
        val out = ArrayList<Pair<String, Lesson>>()
        for (s in sources) for (t in s.topics) for (l in t.lessons) out.add(l.id to l)
        return out
    }

    fun topicNames(): List<String> {
        val names = ArrayList<String>()
        for (s in sources) for (t in s.topics) if (!names.contains(t.name)) names.add(t.name)
        return names
    }

    fun lessonTitle(id: String): String {
        for (s in sources) for (t in s.topics) for (l in t.lessons) if (l.id == id) return l.title
        return id
    }

    fun sourceNameForLesson(id: String): String {
        for (s in sources) for (t in s.topics) for (l in t.lessons) if (l.id == id) return s.name
        return ""
    }

    // ------------- mutations -------------

    fun addSource(src: SourceDoc) {
        sources.add(src)
        ensureCardsFor(src)
        save()
    }

    fun deleteSource(id: String) {
        val s = sources.find { it.id == id } ?: return
        val lessonIds = s.topics.flatMap { it.lessons }.map { it.id }.toSet()
        sources.remove(s)
        cards.removeAll { lessonIds.contains(it.lessonId) }
        save()
    }

    private fun ensureCardsFor(src: SourceDoc) {
        val existing = cards.map { it.questionId }.toSet()
        for (t in src.topics) for (l in t.lessons) for (q in l.questions) {
            if (!existing.contains(q.id)) cards.add(Fsrs.newCard(q))
        }
    }

    fun ensureCardsForQuestion(q: Question) {
        if (cards.none { it.questionId == q.id }) {
            cards.add(Fsrs.newCard(q))
            save()
        }
    }

    fun recordAttempt(q: Question, res: GradeResult) {
        attempts.add(Attempt(System.currentTimeMillis(), q.id, q.topic, res.earned, res.total))
        save()
    }

    fun reviewCard(questionId: String, grade: Int): CardState? {
        val idx = cards.indexOfFirst { it.questionId == questionId }
        if (idx < 0) return null
        val updated = Fsrs.review(cards[idx], grade, System.currentTimeMillis())
        cards[idx] = updated
        save()
        return updated
    }

    fun addAttemptForMissed(q: Question, awarded: Int, total: Int) {
        attempts.add(Attempt(System.currentTimeMillis(), q.id, q.topic, awarded, total))
        val idx = cards.indexOfFirst { it.questionId == q.id }
        if (idx >= 0) {
            cards[idx] = Fsrs.review(cards[idx], 1, System.currentTimeMillis())
        } else {
            var card = Fsrs.newCard(q)
            card = Fsrs.review(card, 1, System.currentTimeMillis())
            cards.add(card)
        }
        save()
    }

    fun todayAttempts(now: Long = System.currentTimeMillis()): List<Attempt> {
        val c = Calendar.getInstance(); c.timeInMillis = now
        val dayStart = c.apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        return attempts.filter { it.at >= dayStart }
    }

    fun exportBackup(): String {
        val root = JSONObject()
        val sa = JSONArray(); sources.forEach { sa.put(it.toJson()) }
        root.put("sources", sa)
        val ca = JSONArray(); cards.forEach { ca.put(it.toJson()) }
        root.put("cards", ca)
        val aa = JSONArray(); attempts.forEach {
            aa.put(JSONObject().put("at", it.at).put("questionId", it.questionId).put("topic", it.topic).put("earned", it.earned).put("total", it.total))
        }
        root.put("attempts", aa)
        val ea = JSONArray(); exams.forEach { ea.put(JSONObject().put("subject", it.subject).put("date", it.date)) }
        root.put("exams", ea)
        val ma = JSONArray(); mocks.forEach {
            ma.put(JSONObject().put("at", it.at).put("name", it.name).put("earned", it.earned).put("total", it.total)
                .put("minutes", it.minutes).put("perQuestion", JSONArray(it.perQuestion)).put("reviseIds", JSONArray(it.reviseIds)))
        }
        root.put("mocks", ma)
        root.put("dailyGoal", dailyGoal)
        root.put("fontSize", fontSize)
        root.put("aiOnline", aiOnline)
        return root.toString(1)
    }

    fun importBackup(json: String): Boolean {
        return try {
            val root = JSONObject(json)
            val sa = root.optJSONArray("sources") ?: JSONArray()
            if (sa.length() > 0) sources = (0 until sa.length()).map { SourceDoc.fromJson(sa.getJSONObject(it)) }.toMutableList()
            val ca = root.optJSONArray("cards") ?: JSONArray()
            if (ca.length() > 0) cards = (0 until ca.length()).map { CardState.fromJson(ca.getJSONObject(it)) }.toMutableList()
            val aa = root.optJSONArray("attempts") ?: JSONArray()
            if (aa.length() > 0) attempts = (0 until aa.length()).map {
                val o = aa.getJSONObject(it)
                Attempt(o.optLong("at"), o.optString("questionId"), o.optString("topic"), o.optInt("earned"), o.optInt("total"))
            }.toMutableList()
            val ea = root.optJSONArray("exams") ?: JSONArray()
            if (ea.length() > 0) exams = (0 until ea.length()).map {
                val o = ea.getJSONObject(it)
                ExamDate(o.optString("subject"), o.optString("date"))
            }.toMutableList()
            dailyGoal = root.optInt("dailyGoal", dailyGoal)
            fontSize = root.optDouble("fontSize", fontSize.toDouble()).toFloat()
            aiOnline = root.optBoolean("aiOnline", aiOnline)
            save()
            true
        } catch (e: Exception) { false }
    }
}
