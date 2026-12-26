package com.ace.markscheme

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

/**
 * Smart AI for Mark Scheme: a real online LLM (Pollinations "openai-fast", keyless, free tier)
 * that reads the question, gets the matching classified passages injected as context and answers
 * step by step like an examiner. Falls back to the offline tutor whenever the network or the
 * free quota says no.
 *
 * Limits of the free endpoint: one request at a time, at least 45 s apart, 100 a day per IP,
 * 16000 chars of prompt, 1500 tokens of reply. 402 = over the quota (Retry-After), 503 = busy.
 */
data class AiReply(
    val ok: Boolean = false,
    val text: String = "",
    val error: String = "",       // cooldown | limit | busy | offline | http | empty | parse
    val waitSec: Int = 0
)

object SmartAi {
    private const val ENDPOINT = "https://text.pollinations.ai/openai"
    private const val MODEL = "openai-fast"
    const val MIN_INTERVAL_MS = 45_000L
    const val DAILY_LIMIT = 100
    private const val PROMPT_LIMIT = 15_000

    private var lastCallAt = 0L
    private var dayKey = ""
    private var dayCount = 0
    private var loaded = false

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("mark_scheme_ai", Context.MODE_PRIVATE)

    private fun ensure(ctx: Context) {
        if (loaded) return
        val p = prefs(ctx)
        lastCallAt = p.getLong("lastCallAt", 0L)
        dayKey = p.getString("dayKey", "") ?: ""
        dayCount = p.getInt("dayCount", 0)
        loaded = true
    }

    private fun today(): String {
        val c = Calendar.getInstance()
        return c.get(Calendar.YEAR).toString() + "-" + c.get(Calendar.DAY_OF_YEAR)
    }

    /** Seconds still to wait before the next smart AI request is allowed. */
    fun cooldownLeft(ctx: Context, now: Long = System.currentTimeMillis()): Int {
        ensure(ctx)
        val left = MIN_INTERVAL_MS - (now - lastCallAt)
        return if (left > 0) ((left + 999) / 1000).toInt() else 0
    }

    fun remainingToday(ctx: Context): Int {
        ensure(ctx)
        if (dayKey != today()) return DAILY_LIMIT
        return (DAILY_LIMIT - dayCount).coerceAtLeast(0)
    }

    private fun markCall(ctx: Context) {
        ensure(ctx)
        lastCallAt = System.currentTimeMillis()
        if (dayKey != today()) { dayKey = today(); dayCount = 0 }
        dayCount += 1
        prefs(ctx).edit()
            .putLong("lastCallAt", lastCallAt)
            .putString("dayKey", dayKey)
            .putInt("dayCount", dayCount)
            .apply()
    }

    // ------------------------- prompts -------------------------

    private fun systemPrompt(): String = (
        "You are Mark Scheme, an expert Pearson Edexcel IGCSE Physics (4PH1) examiner and tutor for a Year 9 student. " +
        "Answer in clear, simple English. Use only correct IGCSE physics: the equations on the Edexcel formula sheet, " +
        "SI units, and the command words (state, describe, explain, calculate, suggest). " +
        "When solving an exam question: show the equation, substitution, answer with unit, then list the mark scheme points " +
        "with marks in brackets like (1). Be concise: no waffle, no long introductions. " +
        "If the supplied classified passages contain the question, use them as the ground truth and say which topic it is from. " +
        "Never invent mark scheme points that are not physics."
    )

    private fun clip(s: String, max: Int): String = if (s.length <= max) s else s.substring(0, max)

    private fun messages(userPrompt: String, context: String): List<Pair<String, String>> {
        val ctx = clip(context, 6000)
        val body = if (ctx.isBlank()) userPrompt else
            "Classified passages from the student's book (use these first):\n$ctx\n\nStudent question: $userPrompt"
        return listOf("system" to systemPrompt(), "user" to clip(body, PROMPT_LIMIT))
    }

    // ------------------------- transport -------------------------

    private data class HttpResult(val code: Int, val body: String, val retryAfter: Int)

    private fun post(messages: List<Pair<String, String>>, maxTokens: Int): HttpResult {
        var conn: HttpURLConnection? = null
        try {
            val msgs = JSONArray()
            for ((role, content) in messages) {
                msgs.put(JSONObject().put("role", role).put("content", content))
            }
            val payload = JSONObject()
                .put("model", MODEL)
                .put("messages", msgs)
                .put("max_tokens", maxTokens)
                .put("temperature", 0.35)
            val bytes = payload.toString().toByteArray(Charsets.UTF_8)
            val url = URL(ENDPOINT)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 90_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "MarkScheme/1.1 (Android)")
            }
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { r: BufferedReader ->
                val sb = StringBuilder()
                var line = r.readLine()
                while (line != null) { sb.append(line).append('\n'); line = r.readLine() }
                sb.toString()
            } ?: ""
            var retry = conn.getHeaderField("Retry-After")?.trim()?.toIntOrNull() ?: 0
            if (retry == 0) {
                try {
                    val j = JSONObject(body)
                    retry = j.optInt("retry_after", j.optInt("retry-after", 0))
                } catch (e: Exception) { }
            }
            return HttpResult(code, body, retry)
        } catch (e: Exception) {
            return HttpResult(-1, e.message ?: "", 0)
        } finally {
            try { conn?.disconnect() } catch (e: Exception) { }
        }
    }

    private fun parseAnswer(body: String): String {
        try {
            val j = JSONObject(body)
            val choices = j.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val msg = choices.getJSONObject(0).optJSONObject("message")
                val c = msg?.optString("content") ?: ""
                if (c.isNotBlank()) return c.trim()
            }
        } catch (e: Exception) { }
        // some responses are plain text
        val t = body.trim()
        return if (t.length > 40 && !t.startsWith("{")) t else ""
    }

    private fun call(ctx: Context, messages: List<Pair<String, String>>, maxTokens: Int = 1400): AiReply {
        if (dayKey != today()) { dayKey = today(); dayCount = 0 }
        if (remainingToday(ctx) <= 0) return AiReply(false, "", "limit", 3600)
        var res = post(messages, maxTokens)
        if (res.code == -1) return AiReply(false, "", "offline", 0)
        if (res.code == 503) {
            // endpoint is briefly busy: wait once and retry
            try { Thread.sleep(2500) } catch (e: InterruptedException) { }
            res = post(messages, maxTokens)
            if (res.code == -1) return AiReply(false, "", "offline", 0)
        }
        markCall(ctx)
        return when (res.code) {
            200 -> {
                val text = parseAnswer(res.body)
                if (text.isBlank()) AiReply(false, "", "empty", 20)
                else AiReply(true, text, "", 0)
            }
            402, 429 -> AiReply(false, "", "limit", if (res.retryAfter > 0) res.retryAfter else 60)
            503 -> AiReply(false, "", "busy", 15)
            else -> AiReply(false, "", "http", 0)
        }
    }

    private fun precheck(ctx: Context): AiReply? {
        val cd = cooldownLeft(ctx)
        if (cd > 0) return AiReply(false, "", "cooldown", cd)
        if (remainingToday(ctx) <= 0) return AiReply(false, "", "limit", 3600)
        return null
    }

    // ------------------------- public calls -------------------------

    /** Ask anything: answers from the classified book + lesson notes with exam-style mark scheme points. */
    suspend fun ask(ctx: Context, query: String): AiReply = withContext(Dispatchers.IO) {
        precheck(ctx)?.let { return@withContext it }
        val context = try { Tutor.contextFor(query) } catch (e: Exception) { "" }
        call(ctx, messages(query, context), 1400)
    }

    /** Explain a classified question or a graded answer in simpler words. */
    suspend fun explainSimpler(ctx: Context, question: String, previous: String = ""): AiReply = withContext(Dispatchers.IO) {
        precheck(ctx)?.let { return@withContext it }
        val context = try { Tutor.contextFor(question) } catch (e: Exception) { "" }
        val user = "Explain this more simply, like I am 14 and revising, in at most 8 short lines with one everyday example." +
            "\nQuestion: $question" + (if (previous.isNotBlank()) "\nEarlier explanation: ${clip(previous, 2500)}" else "")
        call(ctx, messages(user, context), 700)
    }

    /** AI reads a question, the student's answer and the mark scheme, and explains exactly what lost marks. */
    suspend fun feedback(ctx: Context, q: Question, studentAnswer: String, res: GradeResult): AiReply = withContext(Dispatchers.IO) {
        precheck(ctx)?.let { return@withContext it }
        val sb = StringBuilder()
        sb.append("Question (").append(q.topic).append(", ").append(q.marks).append(" marks): ").append(q.text).append("\n")
        if (q.options.isNotEmpty()) sb.append("Options: ").append(q.options.joinToString(" | ")).append("\n")
        if (q.model.isNotBlank()) sb.append("Model answer: ").append(q.model).append("\n")
        if (q.points.isNotEmpty()) sb.append("Mark scheme: ").append(q.points.joinToString("; ") { it.text + " (" + it.marks + ")" }).append("\n")
        sb.append("Student wrote: ").append(studentAnswer.ifBlank { "(nothing)" }).append("\n")
        sb.append("App auto-mark gave: ").append(res.earned).append("/").append(res.total).append("\n")
        if (res.missed.isNotEmpty()) sb.append("Missed points: ").append(res.missed.joinToString("; ") { it.text }).append("\n")
        val user = sb.toString() + "\nAs the examiner, write three short parts: (1) What earned marks. (2) Exactly which mark scheme points were lost and why. " +
            "(3) The perfect exam wording for the marks that were lost. Max 160 words, no headings other than 1) 2) 3)."
        call(ctx, messages(user, ""), 700)
    }

    /** Explain one question with AI (used from Practice and Library). */
    suspend fun explainQuestion(ctx: Context, q: Question): AiReply = withContext(Dispatchers.IO) {
        precheck(ctx)?.let { return@withContext it }
        val context = try { Tutor.lessonTextFor(q.topic) } catch (e: Exception) { "" }
        val user = "Explain how to answer this exam question and give the mark scheme points with marks: " + q.text +
            (if (q.options.isNotEmpty()) "\nOptions: " + q.options.joinToString(" | ") else "")
        call(ctx, messages(user, context), 800)
    }

    /** AI writes fresh exam-style questions on a topic, returned as ready Question objects. */
    suspend fun quiz(ctx: Context, topic: String, n: Int = 3): AiResult = withContext(Dispatchers.IO) {
        precheck(ctx)?.let { return@withContext AiResult(false, emptyList(), it.error, it.waitSec) }
        val context = try { Tutor.contextFor(if (topic.isBlank()) "physics igcse mixed revision" else topic, 3500) } catch (e: Exception) { "" }
        val user = "Write $n NEW Edexcel IGCSE Physics (4PH1) exam-style questions on: " +
            (if (topic.isBlank()) "a mix of topics from the classified book" else topic) + ". " +
            "Do not copy the supplied questions; use them for style and level only. " +
            "Reply with ONLY a JSON array, no prose, no markdown fences. Each item: " +
            "{\"question\":\"...\",\"marks\":3,\"answer\":\"worked answer with final value and unit\",\"points\":[\"point (1)\",\"point (1)\"]}."
        val r = call(ctx, messages(user, context), 1300)
        if (!r.ok) return@withContext AiResult(false, emptyList(), r.error, r.waitSec)
        val qs = parseQuiz(r.text, topic)
        if (qs.isEmpty()) AiResult(false, emptyList(), "parse", 0) else AiResult(true, qs, "", 0)
    }

    private fun parseQuiz(text: String, topic: String): List<Question> {
        val start = text.indexOf('[')
        val end = text.lastIndexOf(']')
        val out = ArrayList<Question>()
        if (start >= 0 && end > start) {
            try {
                val arr = JSONArray(text.substring(start, end + 1))
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val qText = o.optString("question", o.optString("q", "")).trim()
                    if (qText.length < 12) continue
                    val answer = o.optString("answer", o.optString("a", "")).trim()
                    val marks = o.optInt("marks", 0).let { if (it <= 0) 3 else it }
                    val pts = ArrayList<MarkPoint>()
                    val pa = o.optJSONArray("points")
                    if (pa != null) {
                        for (k in 0 until pa.length()) {
                            val p = pa.optString(k, "").trim()
                            if (p.isNotEmpty()) pts.add(MarkPoint(p, 1, Text.contentTokens(p).take(4)))
                        }
                    }
                    if (pts.isEmpty() && answer.isNotBlank()) pts.add(MarkPoint(answer, marks, Text.contentTokens(answer).take(4)))
                    out.add(
                        Question(
                            id = "ai-" + System.currentTimeMillis() + "-" + i, topic = topic.ifBlank { "Physics" },
                            label = "AI-generated", type = "written", marks = marks, text = qText,
                            model = answer, points = pts, isExamStyle = true, sourceName = "Smart AI"
                        )
                    )
                }
            } catch (e: Exception) { }
        }
        return out
    }

    /** Message to show for a failed online call. */
    fun describeError(r: AiReply): String = when (r.error) {
        "cooldown" -> "Smart AI needs a ${r.waitSec}s pause between questions (free limit). Offline tutor answer shown."
        "limit" -> if (r.waitSec >= 600) "Smart AI daily limit (100) reached. Resets tomorrow. Offline tutor answer shown."
                   else "Smart AI limit reached, try again in ${r.waitSec}s. Offline tutor answer shown."
        "busy" -> "Smart AI is busy right now (503). Offline tutor answer shown."
        "offline" -> "No internet or the AI did not answer. Offline tutor answer shown."
        "empty" -> "Smart AI sent an empty answer. Offline tutor answer shown."
        else -> "Smart AI could not answer just now. Offline tutor answer shown."
    }
}

data class AiResult(val ok: Boolean, val questions: List<Question>, val error: String = "", val waitSec: Int = 0)
