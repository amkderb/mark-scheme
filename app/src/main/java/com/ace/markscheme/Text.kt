package com.ace.markscheme

import java.text.Normalizer
import java.util.Locale

object Text {
    private val diacritics = Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val nonWord = Regex("[^\\p{L}\\p{N}\\s]")
    private val spaces = Regex("\\s+")

    private val stop = setOf(
        "a", "an", "the", "is", "are", "was", "were", "be", "been", "being", "of", "to", "in", "on", "at",
        "for", "and", "or", "by", "with", "that", "this", "it", "its", "as", "from", "which", "what",
        "why", "how", "when", "who", "do", "does", "did", "can", "could", "should", "would", "will",
        "explain", "state", "describe", "give", "calculate", "find", "use", "using", "your", "you",
        "are", "they", "their", "there", "then", "than", "so", "if", "not", "no", "yes", "into", "about",
        "في", "من", "على", "إلى", "الى", "عن", "أن", "ان", "هو", "هي", "هذا", "هذه", "التي", "الذي",
        "ما", "ماذا", "كيف", "لماذا", "متى", "شرح", "اذكر", "صف", "احسب", "وضح", "بين"
    )

    fun normalize(s: String): String {
        if (s.isEmpty()) return ""
        var t = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        t = diacritics.replace(t, "")
        t = t.replace('\u0623', '\u0627').replace('\u0625', '\u0627').replace('\u0622', '\u0627')
            .replace('\u0649', '\u064A').replace('\u0629', '\u0647').replace('\u0626', '\u064A')
            .replace('\u0624', '\u0648')
        t = t.replace("×", "x").replace("÷", "/").replace("–", "-").replace("—", "-")
        return t
    }

    fun tokens(s: String): List<String> {
        val n = normalize(s)
        val cleaned = nonWord.replace(n, " ")
        return spaces.replace(cleaned.trim(), " ").split(" ").filter { it.isNotEmpty() }
    }

    fun contentTokens(s: String): List<String> = tokens(s).filter { it.length > 1 && !stop.contains(it) }

    fun stem(w: String): String {
        var t = w
        if (t.length > 4 && t.endsWith("ies")) t = t.dropLast(3) + "y"
        if (t.length > 4 && (t.endsWith("ing") || t.endsWith("ion"))) t = t.dropLast(3)
        if (t.length > 3 && (t.endsWith("s") || t.endsWith("es"))) t = t.dropLast(if (t.endsWith("es")) 2 else 1)
        if (t.length > 4 && t.endsWith("ed")) t = t.dropLast(2)
        if (t.startsWith("ال") && t.length > 4) t = t.substring(2)
        if (t.endsWith("ات") && t.length > 4) t = t.dropLast(2)
        if (t.endsWith("ين") && t.length > 4) t = t.dropLast(2)
        return t
    }

    fun stems(s: String): Set<String> = contentTokens(s).map { stem(it) }.filter { it.isNotEmpty() }.toSet()

    // physics / general synonym groups; any group member matches any other
    val synonymGroups: List<List<String>> = listOf(
        listOf("speed", "velocity", "rapid", "fast"),
        listOf("voltage", "potential difference", "pd", "p.d", "volt", "volts"),
        listOf("current", "amps", "ampere", "amperes", "a"),
        listOf("resistance", "ohm", "ohms", "resistor"),
        listOf("half-life", "halflife", "half life", "halflives"),
        listOf("mass", "weight", "kg"),
        listOf("volume", "capacity"),
        listOf("density", "dense"),
        listOf("radiation", "radioactive", "emission", "emit", "emits", "emitted"),
        listOf("electron", "electrons", "beta"),
        listOf("proton", "protons", "atomic number", "positive"),
        listOf("neutron", "neutrons", "neutral"),
        listOf("nucleus", "nuclei", "nuclear"),
        listOf("isotope", "isotopes"),
        listOf("momentum", "moment"),
        listOf("force", "forces", "newton", "newtons", "n"),
        listOf("energy", "energies", "joule", "joules"),
        listOf("frequency", "frequencies", "hertz", "hz", "pitch"),
        listOf("wavelength", "wavelengths"),
        listOf("amplitude", "loudness", "louder"),
        listOf("transverse", "perpendicular", "right-angle", "right angle"),
        listOf("longitudinal", "parallel"),
        listOf("ultraviolet", "uv"),
        listOf("infrared", "infra-red", "ir", "thermal"),
        listOf("microwave", "microwaves"),
        listOf("gamma", "gamma-ray", "gamma rays", "gammas"),
        listOf("stopped", "absorbed", "blocked", "block", "absorb"),
        listOf("penetrate", "penetrates", "penetrating", "pass", "passes", "through"),
        listOf("increase", "increases", "increased", "rise", "rises", "risen", "higher", "more"),
        listOf("decrease", "decreases", "decreased", "fall", "falls", "lower", "less", "drop"),
        listOf("cancer", "tumour", "tumor", "mutation", "mutate", "dna"),
        listOf("ionise", "ionises", "ionising", "ionizing", "ionisation", "ionization"),
        listOf("pressure", "pascal", "pascals", "pa"),
        listOf("area", "areas"),
        listOf("particle", "particles"),
        listOf("collide", "collides", "collision", "collisions", "hit", "hits"),
        listOf("kinetic", "movement", "moving"),
        listOf("bond", "bonds", "forces between"),
        listOf("graph", "gradient", "slope", "curve"),
        listOf("subtract", "subtracting", "minus", "deduct"),
        listOf("background", "background radiation"),
        listOf("rock", "rocks", "soil", "granite", "stone"),
        listOf("cosmic", "space", "rays from space"),
        listOf("parallel", "across"),
        listOf("series", "in series"),
        listOf("mass number", "nucleon number", "nucleons"),
        listOf("thermistor", "thermistors"),
        listOf("amplitude", "height"),
        listOf("period", "time period", "t"),
        listOf("element", "elements"),
        listOf("same", "equal", "identical"),
        listOf("different", "differs", "difference", "unlike"),
        listOf("اكبر", "أكبر", "اكثر", "أكثر", "يزيد", "تزيد"),
        listOf("اقل", "أقل", "ينقص", "تقل", "اصغر", "أصغر"),
        listOf("كتلة", "الكتلة", "وزن"),
        listOf("حجم", "الحجم"),
        listOf("كثافة", "الكثافة"),
        listOf("سرعة", "السرعة"),
        listOf("قوة", "القوة"),
        listOf("طاقة", "الطاقة"),
        listOf("ضغط", "الضغط"),
        listOf("مساحة", "المساحة"),
        listOf("جهد", "الجهد", "فولت"),
        listOf("تيار", "التيار", "امبير", "أمبير"),
        listOf("مقاومة", "المقاومة", "اوم", "أوم"),
        listOf("ذرة", "الذرة", "نواة", "النواة"),
        listOf("بروتون", "بروتونات", "نيوترون", "نيوترونات", "الكترون", "إلكترون", "الكترونات", "إلكترونات"),
        listOf("نظائر", "النظائر", "نظير"),
        listOf("عمر النصف", "نصف العمر", "عمر النصف"),
        listOf("اشعاع", "إشعاع", "إشعاعي", "اشعاعي", "النشاط الإشعاعي"),
        listOf("موجة", "موجة", "موجات", "الموجات", "الطول الموجي", "التردد"),
        listOf("طول موجي", "الطول الموجي", "تردد", "التردد"),
        listOf("جسيم", "جسيمات", "الجسيمات"),
        listOf("درجة الحرارة", "الحرارة", "حرارة", "ساخن", "سخونة"),
        listOf("صلب", "سائل", "غاز", "الغاز", "الصلبة", "السائلة", "الغازية"),
        listOf("ذوبان", "انصهار", "تبخر", "غليان", "تسامي"),
        listOf("يذوب", "ينصهر", "يتبخر", "يغلي"),
        listOf("احتراق", "حرق", "احترق"),
        listOf("ضوء", "الضوء", "صوت", "الصوت"),
        listOf("عدسة", "انعكاس", "انكسار"),
        listOf("مغناطيس", "مغناطيسي", "المغناطيس"),
        listOf("دائرة", "الدائرة", "سلسلة", "توازي")
    )

    private val synIndex: Map<String, String> by lazy {
        val m = HashMap<String, String>()
        synonymGroups.forEachIndexed { idx, group ->
            val canonical = "g$idx"
            group.forEach { term ->
                tokens(term).forEach { tok -> m[stem(tok)] = canonical }
                val whole = stem(normalize(term).trim())
                if (whole.isNotEmpty()) m[whole] = canonical
            }
        }
        m
    }

    fun synOf(w: String): String? = synIndex[stem(w)] ?: synIndex[w.trim()]

    fun containsKeyword(answer: String, keyword: String): Boolean {
        val a = normalize(answer)
        val k = normalize(keyword).trim()
        if (k.isEmpty()) return false
        if (k.length <= 2 || k.all { it.isDigit() || it == '.' || it == ',' }) {
            return Regex("(^|[^0-9])" + Regex.escape(k) + "([^0-9]|$)").containsMatchIn(a)
        }
        if (a.contains(k)) return true
        val kStems = stems(k)
        if (kStems.isEmpty()) return false
        val aStems = stems(a)
        if (kStems.all { ks -> aStems.any { it == ks || it.contains(ks) || ks.contains(it) } }) return true
        // synonyms
        val kSyn = kStems.mapNotNull { synOf(it) }
        if (kSyn.isNotEmpty()) {
            val aSyn = aStems.mapNotNull { synOf(it) }
            val aHas = kSyn.all { ks -> aSyn.contains(ks) || aStems.any { it == ks } }
            if (aHas) return true
        }
        // lenient stem match for numeric/symbol tokens
        if (kStems.any { ks -> aStems.any { it.startsWith(ks) && ks.length >= 4 } }) return true
        return false
    }

    fun sentences(s: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        for (ch in s) {
            cur.append(ch)
            if (ch == '.' || ch == '!' || ch == '?' || ch == '\n' || ch == '؟' || ch == '۔') {
                val t = cur.toString().trim()
                if (t.length > 2) out.add(t)
                cur.clear()
            }
        }
        val t = cur.toString().trim()
        if (t.length > 2) out.add(t)
        return out
    }

    fun isArabic(s: String): Boolean {
        var arabic = 0
        var latin = 0
        for (c in s) {
            if (c in '\u0600'..'\u06FF') arabic++
            else if (c in 'a'..'z' || c in 'A'..'Z') latin++
        }
        return arabic > latin
    }

    fun detectSubject(s: String): String {
        val n = normalize(s)
        val scores = LinkedHashMap<String, Int>()
        val map = mapOf(
            "Physics" to listOf("force", "velocity", "wave", "circuit", "voltage", "density", "pressure", "momentum", "radioactive", "half-life", "energy", "thermal", "electric"),
            "Chemistry" to listOf("atom", "molecule", "reaction", "acid", "alkali", "bond", "ion", "periodic", "compound", "mole", "electrolysis"),
            "Biology" to listOf("cell", "enzyme", "photosynthesis", "respiration", "dna", "gene", "blood", "organ", "plant", "ecosystem"),
            "Maths" to listOf("equation", "algebra", "theorem", "triangle", "probability", "vector", "quadratic", "integral", "graph of"),
            "Religion" to listOf("allah", "quran", "prophet", "salah", "zakat", "hadith", "islam", "سورة", "الله", "القرآن", "النبي", "الصلاة"),
            "Arabic" to listOf("نحو", "بلاغة", "قصيدة", "شاعر", "إعراب", "اعراب", "مفردات", "قراءة"),
            "Social" to listOf("history", "geography", "map", "civilisation", "population", "trade", "revolution", "تاريخ", "جغرافيا"),
            "French" to listOf("bonjour", "merci", "verbe", "phrase", "le ", "la ", "les "),
            "English" to listOf("grammar", "poem", "novel", "essay", "metaphor", "simile")
        )
        map.forEach { (subj, words) ->
            var sc = 0
            words.forEach { w -> if (n.contains(w)) sc++ }
            if (sc > 0) scores[subj] = sc
        }
        return scores.maxByOrNull { it.value }?.key ?: "General"
    }
}
