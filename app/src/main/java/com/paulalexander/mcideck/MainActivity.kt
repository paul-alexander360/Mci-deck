package com.paulalexander.mcideck

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Colors for style A (Incident Command)
val Ink = Color(0xFF15191D)
val Page = Color(0xFFEEF0F2)
val Muted = Color(0xFF5D656D)
val Line = Color(0xFFC9CED3)
val TagBlack = Color(0xFF1B1B1B)
val TagRed = Color(0xFFC8312B)
val TagYellow = Color(0xFFE9B824)
val TagGreen = Color(0xFF2F8A4A)

enum class Screen { HOME, SETTINGS, RUN, BUILD, ERROR }

// Small settings store. Triage system defaults to START.
class Prefs(context: Context) {
    private val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var triageSystem: String
        get() = p.getString("triage_system", "START") ?: "START"
        set(v) { p.edit().putString("triage_system", v).apply() }

    // Last 5 finished scenarios, newest first, for the home screen.
    var recent: List<String>
        get() = (p.getString("recent", "") ?: "").split("\n").filter { it.isNotBlank() }
        set(v) { p.edit().putString("recent", v.take(5).joinToString("\n")).apply() }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        enableEdgeToEdge()
        val prefs = Prefs(this)
        setContent { App(prefs) }
    }
}

@Composable
fun App(prefs: Prefs) {
    val context = LocalContext.current
    // After a crash, open straight to the error report.
    var screen by remember { mutableStateOf(if (CrashLog.hasUnseen(context)) Screen.ERROR else Screen.HOME) }
    var system by remember { mutableStateOf(prefs.triageSystem) }
    var recent by remember { mutableStateOf(prefs.recent) }

    BackHandler(enabled = screen != Screen.HOME) {
        screen = if (screen == Screen.ERROR) Screen.SETTINGS else Screen.HOME
    }

    // Insets handled once here so the top bar and ad space are never covered.
    Column(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .background(Page)
    ) {
        Box(Modifier.weight(1f)) {
            when (screen) {
                Screen.HOME -> HomeScreen(
                    system = system,
                    recent = recent,
                    onRun = { screen = Screen.RUN },
                    onBuild = { screen = Screen.BUILD },
                    onSettings = { screen = Screen.SETTINGS },
                    // Closes the app and takes it off the recent apps list.
                    onClose = { (context as? android.app.Activity)?.finishAndRemoveTask() }
                )
                Screen.SETTINGS -> SettingsScreen(
                    system = system,
                    onPick = { system = it; prefs.triageSystem = it },
                    onErrors = { screen = Screen.ERROR },
                    onBack = { screen = Screen.HOME }
                )
                Screen.ERROR -> ErrorReportScreen(onBack = { screen = Screen.SETTINGS })
                Screen.RUN -> TraineeFlow(
                    system = system,
                    onHome = { screen = Screen.HOME },
                    onSaved = { line ->
                        val date = java.text.SimpleDateFormat("MMM d", java.util.Locale.US).format(java.util.Date())
                        recent = listOf("$date · $line") + recent
                        prefs.recent = recent
                    }
                )
                Screen.BUILD -> BuildDeckScreen(system = system, onBack = { screen = Screen.HOME })
            }
        }
        AdSpace()
    }
}

@Composable
fun TopBar(title: String, subtitle: String?, left: String?, onLeft: (() -> Unit)?, right: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().background(Ink).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 14.dp)) {
        if (left != null && onLeft != null) {
            Text(
                "‹ $left",
                color = Color.White,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                modifier = Modifier.clickable { onLeft() }.padding(bottom = 6.dp)
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) {
                if (title == "MCI DECK") {
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = Color.White)) { append("MCI ") }
                            withStyle(SpanStyle(color = TagYellow)) { append("DECK") }
                        },
                        fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp
                    )
                } else {
                    Text(title.uppercase(), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
            }
            right()
        }
        if (subtitle != null) {
            Text(subtitle, color = Color(0xFFAAB1B8), fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
    TagStripe()
}

@Composable
fun TagStripe() {
    Row(Modifier.fillMaxWidth().height(6.dp)) {
        Box(Modifier.weight(1f).fillMaxHeight().background(Color.White))
        Box(Modifier.weight(1f).fillMaxHeight().background(TagRed))
        Box(Modifier.weight(1f).fillMaxHeight().background(TagYellow))
        Box(Modifier.weight(1f).fillMaxHeight().background(TagGreen))
    }
}

@Composable
fun HomeScreen(system: String, recent: List<String>, onRun: () -> Unit, onBuild: () -> Unit, onSettings: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar(
            title = "MCI DECK",
            subtitle = "Triage training and patient builder",
            left = null, onLeft = null,
            right = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        system,
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .border(BorderStroke(1.5.dp, Color.White))
                            .clickable { onSettings() }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        "⚙",
                        color = Color.White,
                        fontSize = 22.sp,
                        modifier = Modifier.clickable { onSettings() }.padding(start = 12.dp)
                    )
                }
            }
        )
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ActionCard(TagRed, "Run a scenario", null, "Get a scene, triage every patient, see your score and what you missed.", onRun)
            ActionCard(TagBlack, "Build a patient deck", "INSTRUCTOR", "Pick the incident, patient count and colors. Print the sheets.", onBuild)
            SectionLabel("Recent")
            if (recent.isEmpty()) {
                Text("No scenarios yet. Run one and it will show here.", color = Muted, fontSize = 14.sp)
            } else {
                for (line in recent) {
                    Text(line, color = Ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "CLOSE APP",
                color = Ink,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.5.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .border(BorderStroke(1.5.dp, Ink))
                    .clickable { onClose() }
                    .padding(vertical = 12.dp)
            )
        }
    }
}

@Composable
fun ActionCard(edge: Color, title: String, badge: String?, body: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(Color.White)
            .border(BorderStroke(1.5.dp, Ink))
            .clickable { onClick() }
    ) {
        Box(Modifier.width(10.dp).fillMaxHeight().background(edge))
        Column(Modifier.weight(1f).padding(start = 14.dp, top = 16.dp, bottom = 16.dp, end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title.uppercase(), color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                if (badge != null) {
                    Text(
                        badge,
                        color = TagYellow,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(start = 8.dp).background(Ink).padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(body, color = Color(0xFF4B535B), fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 5.dp))
        }
        Text("›", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterVertically).padding(end = 16.dp))
    }
}

@Composable
fun SectionLabel(text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(text.uppercase(), color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Box(Modifier.fillMaxWidth().padding(top = 5.dp).height(1.5.dp).background(Ink))
    }
}

@Composable
fun SettingsScreen(system: String, onPick: (String) -> Unit, onErrors: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar("Settings", null, "HOME", onBack)
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel("Triage system")
            Text("Used to grade scenarios and to build patient decks.", color = Muted, fontSize = 13.sp)
            ChoiceRow("START", "Simple Triage and Rapid Treatment. Walk, breathing, perfusion, mental status.", system == "START") { onPick("START") }
            ChoiceRow("SALT", "Sort, Assess, Lifesaving interventions, Treatment. Adds gray (Expectant).", system == "SALT") { onPick("SALT") }
            Spacer(Modifier.height(14.dp))
            SectionLabel("Support")
            UpdateRow()
            ChoiceRowPlain("Error report", "If the app ever crashes, the details are saved here to copy or share.", onErrors)
            Spacer(Modifier.height(24.dp))
            Text(
                "MCI Deck version ${BuildConfig.VERSION_NAME}",
                color = Muted,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            )
        }
    }
}

@Composable
fun ChoiceRow(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White)
            .border(BorderStroke(if (selected) 2.5.dp else 1.5.dp, Ink))
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(18.dp).border(BorderStroke(2.dp, Ink)).padding(3.dp)
        ) {
            if (selected) Box(Modifier.fillMaxSize().background(Ink))
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Black)
            Text(body, color = Muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
    }
}

@Composable
fun ChoiceRowPlain(title: String, body: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color.White)
            .border(BorderStroke(1.5.dp, Ink))
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Black)
            Text(body, color = Muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Text("›", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
fun ErrorReportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var report by remember { mutableStateOf(CrashLog.read(context)) }
    var copied by remember { mutableStateOf(false) }
    val crashedLastTime = remember { CrashLog.hasUnseen(context) }
    remember { CrashLog.markSeen(context); true }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopBar("Error report", null, "SETTINGS", onBack)
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val current = report
            if (current == null) {
                Text("No errors recorded.", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("If MCI Deck ever closes by itself, the details will be saved here.", color = Muted, fontSize = 13.sp)
            } else {
                Text(
                    if (crashedLastTime) "MCI Deck closed unexpectedly last time." else "Last saved error",
                    color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                Text("Tap COPY and paste it to Claude, or SHARE to send it.", color = Muted, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SquareButton(if (copied) "COPIED" else "COPY", Ink, Color.White) {
                        CrashLog.copy(context, current); copied = true
                    }
                    SquareButton("SHARE", Ink, Color.White) { CrashLog.share(context, current) }
                    SquareButton("CLEAR", Color.White, Ink) { CrashLog.clear(context); report = null }
                }
                Text(
                    current,
                    color = Ink,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .border(BorderStroke(1.5.dp, Ink))
                        .padding(12.dp)
                )
            }
            // Test builds only: a button to check that error tracking works.
            if (BuildConfig.DEBUG) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "TEST BUILD: TAP TO CRASH THE APP ON PURPOSE",
                    color = TagRed,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .border(BorderStroke(1.5.dp, TagRed))
                        .clickable { throw RuntimeException("Test crash from the Error report screen") }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun SquareButton(label: String, fill: Color, text: Color, onClick: () -> Unit) {
    Text(
        label,
        color = text,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        letterSpacing = 1.sp,
        modifier = Modifier
            .background(fill)
            .border(BorderStroke(1.5.dp, Ink))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    )
}

// Placeholder for the AdMob banner, added in a later update.
@Composable
fun AdSpace() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(Color(0xFFDFE2E5))
            .border(BorderStroke(1.dp, Ink)),
        contentAlignment = Alignment.Center
    ) {
        Text("AD SPACE", color = Color(0xFF7A828A), fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 2.sp)
    }
}
