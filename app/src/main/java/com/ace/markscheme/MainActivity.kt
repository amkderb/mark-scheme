package com.ace.markscheme

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(applicationContext)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Green, onPrimary = Bg, background = Bg, onBackground = Ink,
                    surface = Panel, onSurface = Ink
                )
            ) {
                MsApp(store)
            }
        }
    }
}

fun Store.recordGrade(q: Question, res: GradeResult) {
    attempts.add(Attempt(System.currentTimeMillis(), q.id, q.topic, res.earned, res.total))
    if (res.missed.isNotEmpty() || !res.correct) {
        val idx = cards.indexOfFirst { it.questionId == q.id }
        if (idx >= 0) cards[idx] = Fsrs.review(cards[idx], 1, System.currentTimeMillis())
        else {
            var c = Fsrs.newCard(q)
            c = Fsrs.review(c, 1, System.currentTimeMillis())
            cards.add(c)
        }
    }
    save()
}

fun Store.askPally(ctx: android.content.Context, text: String) {
    try {
        val url = "https://wa.me/12132856642?text=" + android.net.Uri.encode(text.take(3000))
        val i = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    } catch (e: Exception) { }
}

@Composable
fun MsApp(store: Store) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    val refresh: () -> Unit = { tick++ }
    UiCfg.fontSize = store.fontSize
    UiCfg.bold = store.boldText
    UiCfg.serif = store.serifText
    Tutor.index(store.sources)

    Box(modifier = Modifier.fillMaxSize().background(Bg)) {
        // read tick so every screen recomposes after a change
        val unused = tick
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    showSettings -> SettingsScreen(store, ctx, refresh) { showSettings = false; refresh() }
                    tab == 0 -> HomeScreen(store, ctx, refresh, goTab = { tab = it }, openSettings = { showSettings = true })
                    tab == 1 -> LibraryScreen(store, ctx, refresh)
                    tab == 2 -> TutorScreen(store, ctx, refresh)
                    tab == 3 -> PracticeScreen(store, ctx, refresh)
                    else -> ExamsScreen(store, ctx, refresh)
                }
            }
            if (!showSettings) BottomBar(tab) { tab = it }
        }
    }
}

@Composable
fun BottomBar(tab: Int, onPick: (Int) -> Unit) {
    val items = listOf("Today", "Library", "Tutor", "Practice", "Exams")
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            .background(Panel, RoundedCornerShape(14.dp)).border(1.dp, Edge, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { i, name ->
            Box(
                modifier = Modifier.weight(1f)
                    .background(if (tab == i) Green else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable { onPick(i) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                MsText(name, size = 12f, color = if (tab == i) Bg else Ink, align = TextAlign.Center)
            }
        }
    }
}

@Composable
fun HomeScreen(store: Store, ctx: android.content.Context, refresh: () -> Unit, goTab: (Int) -> Unit, openSettings: () -> Unit) {
    val now = System.currentTimeMillis()
    val today = store.todayAttempts(now)
    val goal = store.dailyGoal
    val streak = Fsrs.streak(store.attempts, now)
    val dueCards = store.cards.count { it.reps > 0 && Fsrs.isDue(it, now) }
    val plan = Fsrs.planToday(store.cards, store.exams, now, 6)
    val col = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(col)) {
        TopBar("Mark Scheme", onSettings = openSettings)
        MsCard(accent = Green) {
            Column {
                MsText("Today", size = 13f, color = Dim)
                Spacer(Modifier.height(4.dp))
                MsText("Streak: $streak day${if (streak == 1) "" else "s"}", size = 18f, color = Green)
                Spacer(Modifier.height(4.dp))
                MsText("Revised today: ${today.size} / $goal • Cards due: $dueCards", size = 14f, color = Ink)
                Spacer(Modifier.height(8.dp))
                Row {
                    MsButton("Study now") { goTab(3) }
                    Spacer(Modifier.width(8.dp))
                    MsButton("Ask tutor", primary = false) { goTab(2) }
                }
            }
        }
        SectionTitle("Exams ahead")
        val up = store.exams.mapNotNull { e ->
            val t = Fsrs.parseDate(e.date)
            if (t != null) {
                val d = Fsrs.daysBetween(now, t)
                if (d >= 0) Triple(e.subject, e.date, d) else null
            } else null
        }.sortedBy { it.third }
        if (up.isEmpty()) MsText("No exam dates yet. Add them in Exams.", color = Dim)
        up.take(4).forEach { (subj, date, days) ->
            MsCard {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        MsText(subj, size = 15f, color = Ink)
                        MsText(date, size = 12f, color = Dim)
                    }
                    MsText(if (days == 0) "TODAY" else "in $days d", size = 15f, color = if (days <= 7) Amber else Green)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        SectionTitle("Today's revision plan")
        if (plan.isEmpty()) {
            MsText("Nothing scheduled yet. Import a source or start practice.", color = Dim)
        } else {
            plan.forEach { card ->
                MsCard(accent = Edge) {
                    Column {
                        MsText(store.lessonTitle(card.lessonId).ifEmpty { card.topic }, size = 12f, color = Green)
                        Spacer(Modifier.height(2.dp))
                        MsText(card.front, size = 13f, color = Ink, maxLines = 3)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
        SectionTitle("Quick actions")
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MsButton("10-min drill", modifier = Modifier.weight(1f)) { goTab(3) }
            Spacer(Modifier.width(8.dp))
            MsButton("Mock exam", modifier = Modifier.weight(1f), primary = false) { goTab(4) }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun SettingsScreen(store: Store, ctx: android.content.Context, refresh: () -> Unit, onBack: () -> Unit) {
    var backupText by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val col = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(col)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MsButton("Back", primary = false) { onBack() }
            Spacer(Modifier.width(10.dp))
            MsText("Settings", size = 20f, color = Green)
        }
        SectionTitle("Reading")
        MsText("Text size: ${store.fontSize.toInt()}", size = 14f)
        androidx.compose.material3.Slider(
            value = store.fontSize,
            onValueChange = { store.fontSize = it; store.save(); refresh() },
            valueRange = 12f..24f
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            MsText("Bold text", modifier = Modifier.weight(1f), size = 14f)
            androidx.compose.material3.Switch(checked = store.boldText, onCheckedChange = { store.boldText = it; store.save(); refresh() })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MsText("Serif font", modifier = Modifier.weight(1f), size = 14f)
            androidx.compose.material3.Switch(checked = store.serifText, onCheckedChange = { store.serifText = it; store.save(); refresh() })
        }
        SectionTitle("Daily revision reminder")
        Row(verticalAlignment = Alignment.CenterVertically) {
            MsText("Remind me at ${String.format("%02d:%02d", store.reminderHour, store.reminderMinute)}", modifier = Modifier.weight(1f), size = 14f)
            androidx.compose.material3.Switch(checked = store.reminderOn, onCheckedChange = {
                store.reminderOn = it; store.save()
                Reminder.schedule(ctx, store.reminderHour, store.reminderMinute, it)
                if (it && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    try { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) } catch (e: Exception) { }
                }
                refresh()
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            MsText("Hour", modifier = Modifier.weight(1f), size = 14f)
            MsButton("-", primary = false) { store.reminderHour = (store.reminderHour + 23) % 24; store.save(); refresh() }
            Spacer(Modifier.width(8.dp))
            MsButton("+", primary = false) { store.reminderHour = (store.reminderHour + 1) % 24; store.save(); refresh() }
        }
        SectionTitle("Daily goal")
        Row(verticalAlignment = Alignment.CenterVertically) {
            MsText("Questions a day: ${store.dailyGoal}", modifier = Modifier.weight(1f), size = 14f)
            MsButton("-", primary = false) { store.dailyGoal = (store.dailyGoal - 1).coerceAtLeast(1); store.save(); refresh() }
            Spacer(Modifier.width(8.dp))
            MsButton("+", primary = false) { store.dailyGoal = (store.dailyGoal + 1).coerceAtMost(100); store.save(); refresh() }
        }
        SectionTitle("Smart AI (online)")
        Row(verticalAlignment = Alignment.CenterVertically) {
            MsText("Smart AI answers", modifier = Modifier.weight(1f), size = 14f)
            androidx.compose.material3.Switch(checked = store.aiOnline, onCheckedChange = { store.aiOnline = it; store.save(); refresh() })
        }
        MsText("Adds a real online examiner AI to the tutor, the AI quiz, explanations and the \"why did I lose marks\" feedback. Free limit: one question every 45 s, 100 a day. When it is off, offline, or the limit is hit, the offline tutor answers instead.", size = 12f, color = Dim)
        val aiLeft = SmartAi.remainingToday(ctx)
        val aiCd = SmartAi.cooldownLeft(ctx)
        MsText("Smart AI today: $aiLeft of ${SmartAi.DAILY_LIMIT} left" + (if (aiCd > 0) " • next question in ${aiCd}s" else " • ready now"), size = 12f, color = if (aiCd > 0) Amber else Dim)
        SectionTitle("Backup")
        MsButton("Export backup text") {
            backupText = store.exportBackup()
            try {
                val f = java.io.File(ctx.filesDir, "markscheme-backup.json")
                f.writeText(backupText)
            } catch (e: Exception) { }
            message = "Backup created (${backupText.length} chars). Copy or share it below."
            refresh()
        }
        if (backupText.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            MsCard {
                MsText(backupText.take(600) + if (backupText.length > 600) " ..." else "", size = 11f, color = Dim)
            }
            Spacer(Modifier.height(6.dp))
            Row {
                MsButton("Share backup") {
                    try {
                        val f = java.io.File(ctx.filesDir, "markscheme-backup.json")
                        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "com.ace.markscheme.files", f)
                        val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "application/json"
                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        ctx.startActivity(android.content.Intent.createChooser(i, "Share backup"))
                    } catch (e: Exception) { message = "Could not share backup."; refresh() }
                }
                Spacer(Modifier.width(8.dp))
                MsButton("Import this text", primary = false) {
                    if (store.importBackup(backupText)) message = "Backup imported." else message = "That backup text is not valid."
                    refresh()
                }
            }
        }
        if (message.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            MsText(message, size = 13f, color = Amber)
        }
        SectionTitle("About")
        MsText("Mark Scheme v${BuildConfig.VERSION_NAME} • offline, no account, no ads. Physics classified preloaded.", size = 13f, color = Dim)
        MsText("Build ${BuildConfig.GIT_SHA.take(7)}", size = 11f, color = Dim)
        Spacer(Modifier.height(24.dp))
    }
}
