package com.ace.markscheme

import org.json.JSONArray
import org.json.JSONObject

data class MarkPoint(
    val text: String = "",
    val marks: Int = 1,
    val keywords: List<String> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().put("text", text).put("marks", marks)
        .put("keywords", JSONArray(keywords))
    companion object {
        fun fromJson(o: JSONObject): MarkPoint {
            val kw = mutableListOf<String>()
            val a = o.optJSONArray("keywords") ?: JSONArray()
            for (i in 0 until a.length()) kw.add(a.optString(i))
            return MarkPoint(o.optString("text"), o.optInt("marks", 1), kw)
        }
    }
}

data class Question(
    val id: String = "",
    val topic: String = "",
    val lessonId: String = "",
    val label: String = "",
    val type: String = "written",
    val marks: Int = 1,
    val text: String = "",
    val options: List<String> = emptyList(),
    val answer: String = "",
    val model: String = "",
    val points: List<MarkPoint> = emptyList(),
    val isExamStyle: Boolean = false,
    val sourceName: String = ""
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id); o.put("topic", topic); o.put("lessonId", lessonId)
        o.put("label", label); o.put("type", type); o.put("marks", marks)
        o.put("text", text); o.put("options", JSONArray(options))
        o.put("answer", answer); o.put("model", model)
        val pa = JSONArray(); points.forEach { pa.put(it.toJson()) }
        o.put("points", pa); o.put("isExamStyle", isExamStyle); o.put("sourceName", sourceName)
        return o
    }
    companion object {
        fun fromJson(o: JSONObject, defaultTopic: String = "", defaultLesson: String = "", source: String = ""): Question {
            val opts = mutableListOf<String>()
            val oa = o.optJSONArray("options") ?: JSONArray()
            for (i in 0 until oa.length()) opts.add(oa.optString(i))
            val pts = mutableListOf<MarkPoint>()
            val pa = o.optJSONArray("points") ?: JSONArray()
            for (i in 0 until pa.length()) pts.add(MarkPoint.fromJson(pa.getJSONObject(i)))
            return Question(
                id = o.optString("id"), topic = o.optString("topic", defaultTopic),
                lessonId = o.optString("lessonId", defaultLesson), label = o.optString("label"),
                type = o.optString("type", "written"), marks = o.optInt("marks", 1),
                text = o.optString("text"), options = opts, answer = o.optString("answer"),
                model = o.optString("model"), points = pts,
                isExamStyle = o.optBoolean("isExamStyle", false),
                sourceName = o.optString("sourceName", source)
            )
        }
    }
}

data class Lesson(
    val id: String = "",
    val topic: String = "",
    val title: String = "",
    val text: String = "",
    val questions: List<Question> = emptyList()
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id); o.put("topic", topic); o.put("title", title); o.put("text", text)
        val qa = JSONArray(); questions.forEach { qa.put(it.toJson()) }
        o.put("questions", qa)
        return o
    }
    companion object {
        fun fromJson(o: JSONObject, topic: String = "", source: String = ""): Lesson {
            val qs = mutableListOf<Question>()
            val qa = o.optJSONArray("questions") ?: JSONArray()
            for (i in 0 until qa.length()) qs.add(Question.fromJson(qa.getJSONObject(i), topic, o.optString("id"), source))
            return Lesson(o.optString("id"), o.optString("topic", topic), o.optString("title"), o.optString("text"), qs)
        }
    }
}

data class Topic(
    val id: String = "",
    val name: String = "",
    val lessons: List<Lesson> = emptyList()
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id); o.put("name", name)
        val la = JSONArray(); lessons.forEach { la.put(it.toJson()) }
        o.put("lessons", la)
        return o
    }
    companion object {
        fun fromJson(o: JSONObject, source: String = ""): Topic {
            val ls = mutableListOf<Lesson>()
            val la = o.optJSONArray("lessons") ?: JSONArray()
            for (i in 0 until la.length()) ls.add(Lesson.fromJson(la.getJSONObject(i), o.optString("id"), source))
            return Topic(o.optString("id"), o.optString("name"), ls)
        }
    }
}

data class SourceDoc(
    val id: String = "",
    val name: String = "",
    val kind: String = "pdf",
    val subject: String = "Physics",
    val addedAt: Long = 0L,
    val topics: List<Topic> = emptyList()
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id); o.put("name", name); o.put("kind", kind); o.put("subject", subject); o.put("addedAt", addedAt)
        val ta = JSONArray(); topics.forEach { ta.put(it.toJson()) }
        o.put("topics", ta)
        return o
    }
    companion object {
        fun fromJson(o: JSONObject): SourceDoc {
            val ts = mutableListOf<Topic>()
            val ta = o.optJSONArray("topics") ?: JSONArray()
            for (i in 0 until ta.length()) ts.add(Topic.fromJson(ta.getJSONObject(i), o.optString("name")))
            return SourceDoc(o.optString("id"), o.optString("name"), o.optString("kind", "pdf"),
                o.optString("subject", "Physics"), o.optLong("addedAt"), ts)
        }
    }
}

data class CardState(
    val questionId: String = "",
    val lessonId: String = "",
    val topic: String = "",
    val front: String = "",
    val back: String = "",
    val due: Long = 0L,
    val stability: Double = 0.0,
    val difficulty: Double = 0.0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastReview: Long = 0L,
    val state: Int = 0
) {
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("questionId", questionId); o.put("lessonId", lessonId); o.put("topic", topic)
        o.put("front", front); o.put("back", back); o.put("due", due)
        o.put("stability", stability); o.put("difficulty", difficulty)
        o.put("reps", reps); o.put("lapses", lapses); o.put("lastReview", lastReview); o.put("state", state)
        return o
    }
    companion object {
        fun fromJson(o: JSONObject): CardState = CardState(
            o.optString("questionId"), o.optString("lessonId"), o.optString("topic"),
            o.optString("front"), o.optString("back"), o.optLong("due"),
            o.optDouble("stability", 0.0), o.optDouble("difficulty", 0.0),
            o.optInt("reps"), o.optInt("lapses"), o.optLong("lastReview"), o.optInt("state")
        )
    }
}

data class GradeResult(
    val earned: Int = 0,
    val total: Int = 0,
    val hits: List<MarkPoint> = emptyList(),
    val missed: List<MarkPoint> = emptyList(),
    val feedback: String = "",
    val correct: Boolean = false
)

data class Attempt(
    val at: Long = 0L,
    val questionId: String = "",
    val topic: String = "",
    val earned: Int = 0,
    val total: Int = 0
)

data class ExamDate(val subject: String = "", val date: String = "")

data class MockResult(
    val at: Long = 0L,
    val name: String = "",
    val earned: Int = 0,
    val total: Int = 100,
    val minutes: Int = 0,
    val perQuestion: List<String> = emptyList(),
    val reviseIds: List<String> = emptyList()
)
