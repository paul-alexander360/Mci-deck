package com.paulalexander.mcideck

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random

// Trainee flow: pick a scene, size up, assess and tag, feedback, results.

private enum class TStep { PICK, SIZEUP, ASSESS, FEEDBACK, RESULTS, REVIEW_LIST, REVIEW }

// One scenario run. Lives only while the Run screen is open.
private class Run(val scene: Scene, val patients: List<Patient>, val learn: Boolean) {
    val grades = patients.map { Triage.grade(it) }
    val tags = mutableStateListOf<Tag?>().apply { repeat(patients.size) { add(null) } }
    val seconds = LongArray(patients.size)
    var index by mutableIntStateOf(0)
    val startedAt = System.currentTimeMillis()
    var patientStartedAt = startedAt
    var endedAt = 0L

    val done: List<Int> get() = patients.indices.filter { tags[it] != null }
    fun correct(i: Int) = tags[i] == grades[i].tag
}

fun tagColor(t: Tag): Color = when (t) {
    Tag.DECEASED -> TagBlack
    Tag.IMMEDIATE -> TagRed
    Tag.DELAYED -> TagYellow
    Tag.MINOR -> TagGreen
}

fun tagText(t: Tag): Color = if (t == Tag.DELAYED) Ink else Color.White

@Composable
fun TraineeFlow(system: String, onHome: () -> Unit, onSaved: (String) -> Unit) {
    var step by remember { mutableStateOf(TStep.PICK) }
    var run by remember { mutableStateOf<Run?>(null) }
    var reviewIndex by remember { mutableIntStateOf(0) }

    // Picker choices are kept here so they survive going back from Size up.
    var sceneChoice by remember { mutableStateOf<Scene?>(Scenes.tourBus) }
    var sceneOpts by remember { mutableStateOf(setOf<SceneOption>()) }
    var count by remember { mutableIntStateOf(24) }
    var learn by remember { mutableStateOf(true) }

    fun finish(r: Run) {
        r.endedAt = System.currentTimeMillis()
        val d = r.done
        if (d.isNotEmpty()) {
            val pct = d.count { r.correct(it) } * 100 / d.size
            onSaved("${r.scene.name} · $pct% · ${d.size} pts · ${if (r.learn) "Learn" else "Drill"}")
        }
        step = TStep.RESULTS
    }

    fun next(r: Run) {
        if (r.index + 1 >= r.patients.size) finish(r)
        else {
            r.index++
            r.patientStartedAt = System.currentTimeMillis()
            step = TStep.ASSESS
        }
    }

    BackHandler {
        val r = run
        when (step) {
            TStep.PICK -> onHome()
            TStep.SIZEUP -> step = TStep.PICK
            TStep.ASSESS, TStep.FEEDBACK -> if (r != null) finish(r)
            TStep.RESULTS -> onHome()
            TStep.REVIEW_LIST -> step = TStep.RESULTS
            TStep.REVIEW -> step = TStep.RESULTS
        }
    }

    val r = run
    if (step == TStep.PICK || r == null) {
        PickScene(
            system = system,
            scene = sceneChoice, onScene = { sceneChoice = it; sceneOpts = emptySet() },
            options = sceneOpts, onOptions = { sceneOpts = it },
            count = count, onCount = { count = it },
            learn = learn, onLearn = { learn = it },
            onBack = onHome,
            onStart = {
                // Random incident: random scene, and each of its options on or off at random.
                val scene = sceneChoice?.with(sceneOpts)
                    ?: Scenes.all[Random.nextInt(Scenes.all.size)].let { s -> s.with(s.options.filter { Random.nextBoolean() }) }
                run = Run(scene, PatientGenerator.generate(scene, count), learn)
                step = TStep.SIZEUP
            }
        )
    } else when (step) {
        TStep.PICK -> {}
        TStep.SIZEUP -> SizeUp(r, onBack = { step = TStep.PICK }, onBegin = {
            r.patientStartedAt = System.currentTimeMillis()
            step = TStep.ASSESS
        })
        TStep.ASSESS -> Assess(r, onEnd = { finish(r) }, onTag = { i, tag ->
            // Ignore a second fast tap, so it can't tag the next patient by accident.
            if (i != r.index || r.tags[i] != null) return@Assess
            r.tags[i] = tag
            r.seconds[i] = (System.currentTimeMillis() - r.patientStartedAt) / 1000
            if (r.learn) step = TStep.FEEDBACK else next(r)
        })
        TStep.FEEDBACK -> Feedback(r, r.index,
            button = if (r.index + 1 >= r.patients.size) "SEE RESULTS" else "NEXT PATIENT ›",
            onButton = { if (step == TStep.FEEDBACK) next(r) })   // a double tap can't skip a patient
        TStep.RESULTS -> Results(r,
            onHome = onHome,
            onReview = { reviewIndex = it; step = TStep.REVIEW },
            onReviewAll = { step = TStep.REVIEW_LIST },
            onNew = { run = null; step = TStep.PICK })
        TStep.REVIEW_LIST -> ReviewList(r, onBack = { step = TStep.RESULTS }, onPick = { reviewIndex = it; step = TStep.REVIEW })
        TStep.REVIEW -> Feedback(r, reviewIndex, button = "BACK TO RESULTS", onButton = { step = TStep.RESULTS })
    }
}

// ---------- 1. Pick a scene ----------

@Composable
private fun PickScene(
    system: String,
    scene: Scene?, onScene: (Scene?) -> Unit,
    options: Set<SceneOption>, onOptions: (Set<SceneOption>) -> Unit,
    count: Int, onCount: (Int) -> Unit,
    learn: Boolean, onLearn: (Boolean) -> Unit,
    onBack: () -> Unit, onStart: () -> Unit
) {
    var custom by remember { mutableStateOf(count !in listOf(10, 24, 50)) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Run a scenario", null, "HOME", onBack, right = { SystemChip(system) })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionLabel("Incident")
            for (s in Scenes.all) {
                SceneRow(s.name, s.hint, scene == s) { onScene(s) }
                if (scene == s) SceneOptions(s, options, onOptions)
            }
            SceneRow("Random incident", "Surprise me", scene == null) { onScene(null) }

            SectionLabel("Patients")
            Segmented(
                listOf("10", "24", "50", "Custom"),
                selected = if (custom) 3 else listOf(10, 24, 50).indexOf(count)
            ) { i ->
                if (i == 3) custom = true else { custom = false; onCount(listOf(10, 24, 50)[i]) }
            }
            if (custom) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SquareButton("−5", Color.White, Ink) { onCount((count - 5).coerceAtLeast(5)) }
                    SquareButton("−1", Color.White, Ink) { onCount((count - 1).coerceAtLeast(5)) }
                    Text("$count", color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                        fontSize = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.width(56.dp))
                    SquareButton("+1", Color.White, Ink) { onCount((count + 1).coerceAtMost(100)) }
                    SquareButton("+5", Color.White, Ink) { onCount((count + 5).coerceAtMost(100)) }
                }
            }

            SectionLabel("Grading")
            Segmented(listOf("Learn", "Drill"), selected = if (learn) 0 else 1) { onLearn(it == 0) }
            Text(
                "Learn shows the answer after each patient. Drill grades you at the end, timed.",
                color = Muted, fontSize = 12.sp, lineHeight = 16.sp
            )
            if (system != "START") {
                Text(
                    "$system grading is coming in a later update. This run uses START.",
                    color = Ink, fontSize = 12.sp, lineHeight = 16.sp,
                    modifier = Modifier.fillMaxWidth().background(Color(0xFFFFF4CC)).border(BorderStroke(1.dp, Ink)).padding(10.dp)
                )
            }
        }
        BigButton("START SCENE", Modifier.padding(14.dp), onStart)
    }
}

@Composable
fun SystemChip(system: String) {
    Text(
        system, color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
        modifier = Modifier.border(BorderStroke(1.5.dp, Color.White)).padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
fun SceneRow(name: String, hint: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(Color.White)
            .border(BorderStroke(1.5.dp, Ink)).clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(if (selected) TagRed else Color.White))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(name.uppercase(), color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
            Text(hint, color = Muted, fontSize = 12.sp)
        }
        Box(
            Modifier.padding(end = 14.dp).size(10.dp)
                .background(if (selected) Ink else Color.White)
                .border(BorderStroke(1.dp, if (selected) Ink else Line))
        )
    }
}

// Toggles for a scene's options (fire, chemical release ...), shown under the selected scene.
@Composable
fun SceneOptions(scene: Scene, on: Set<SceneOption>, onChange: (Set<SceneOption>) -> Unit) {
    if (scene.options.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(start = 18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("ADD TO THIS SCENE", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        for (o in scene.options) {
            val checked = o in on
            Row(
                Modifier.fillMaxWidth().background(Color.White).border(BorderStroke(1.dp, Ink))
                    .clickable { onChange(if (checked) on - o else on + o) }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier.size(16.dp).background(if (checked) Ink else Color.White).border(BorderStroke(1.5.dp, Ink)),
                    contentAlignment = Alignment.Center
                ) { if (checked) Text("✓", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                Text(o.label, color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(Color.White).border(BorderStroke(1.5.dp, Ink))) {
        options.forEachIndexed { i, label ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Ink))
            Text(
                label, color = if (i == selected) Color.White else Ink,
                fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).background(if (i == selected) Ink else Color.White)
                    .clickable { onPick(i) }.padding(vertical = 10.dp)
            )
        }
    }
}

@Composable
fun BigButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        label, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().background(Ink).clickable { onClick() }.padding(vertical = 14.dp)
    )
}

@Composable
private fun OutlineButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        label, color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp,
        textAlign = TextAlign.Center,
        modifier = modifier.background(Color.White).border(BorderStroke(1.5.dp, Ink)).clickable { onClick() }.padding(vertical = 13.dp)
    )
}

// ---------- 2. Size up ----------

@Composable
private fun SizeUp(r: Run, onBack: () -> Unit, onBegin: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar(r.scene.name, "${r.scene.place} · ${r.patients.size} patients", "SCENES", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InfoCard("Dispatch", r.scene.dispatch)
            InfoCard("On arrival", r.scene.arrival)
            InfoCard("Resources", r.scene.resources)
            InfoCard(
                "Your job",
                "Triage every patient with START. Read what you see and the 4 checks, then pick a tag.",
                dashed = true
            )
        }
        BigButton("BEGIN TRIAGE", Modifier.padding(14.dp), onBegin)
    }
}

@Composable
private fun InfoCard(label: String, body: String, dashed: Boolean = false) {
    val frame = if (dashed) Modifier.dashedBorder(Ink, 1.5.dp) else Modifier.background(Color.White).border(BorderStroke(1.5.dp, Ink))
    Column(Modifier.fillMaxWidth().then(frame).padding(12.dp)) {
        MonoLabel(label)
        Text(body, color = Ink, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun MonoLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), color = Color(0xFF6A727A), fontFamily = FontFamily.Monospace, fontSize = 10.sp, letterSpacing = 1.5.sp, modifier = modifier)
}

fun Modifier.dashedBorder(color: Color, width: Dp): Modifier = drawBehind {
    val w = width.toPx()
    drawRect(
        color = color,
        topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
    )
}

// ---------- 3. Assess and tag ----------

@Composable
private fun Assess(r: Run, onEnd: () -> Unit, onTag: (Int, Tag) -> Unit) {
    val i = r.index
    val p = r.patients[i]

    Column(Modifier.fillMaxSize()) {
        // Header: patient number, timer, progress
        Column(Modifier.fillMaxWidth().background(Ink).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)) {
            Text(
                "‹ END SCENE", color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp, modifier = Modifier.clickable { onEnd() }.padding(bottom = 6.dp)
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("PATIENT %02d".format(p.number), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                    Text("${if (p.male) "Male" else "Female"} · ${p.ageText}", color = Color(0xFFAAB1B8), fontSize = 13.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    SceneClock(r.startedAt)
                    Text("${i + 1} of ${r.patients.size}", color = Color(0xFFAAB1B8), fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(4.dp).background(Color(0xFF3A4047))) {
            val f = (i.toFloat() / r.patients.size).coerceIn(0f, 1f)
            if (f > 0f) Box(Modifier.weight(f).fillMaxHeight().background(TagYellow))
            if (f < 1f) Box(Modifier.weight(1f - f).fillMaxHeight())
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SeenCard(p, "What you see", figureWidth = 80.dp, textSize = 15)
            val checks = p.checks()
            for (row in 0..1) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (col in 0..1) {
                        CheckBox(checks[row * 2 + col], Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
        MonoLabel("Tap a strip to tag", Modifier.padding(start = 14.dp, bottom = 6.dp))
        TagStrips { tag -> onTag(i, tag) }
    }
}

// The running scene timer. Kept in its own small piece so only the clock redraws
// each second, not the whole patient screen.
@Composable
private fun SceneClock(startedAt: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val elapsed = (now - startedAt) / 1000
    Text("%02d:%02d".format(elapsed / 60, elapsed % 60), color = TagYellow, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
}

// Body figure (front, plus back when an injury is on the back) beside the description.
@Composable
private fun SeenCard(p: Patient, label: String, figureWidth: Dp, textSize: Int) {
    Row(
        Modifier.fillMaxWidth().background(Color.White).border(BorderStroke(1.5.dp, Ink)).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BodyFigure(p.injuries, back = false, modifier = Modifier.width(figureWidth))
        if (p.injuries.any { it.spot.back }) {
            BodyFigure(p.injuries, back = true, modifier = Modifier.width(figureWidth))
        }
        Column(Modifier.weight(1f).padding(start = 4.dp, top = 2.dp)) {
            MonoLabel(label)
            Text(p.seen, color = Ink, fontSize = textSize.sp, lineHeight = (textSize + 6).sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun CheckBox(c: Check, modifier: Modifier) {
    Column(
        modifier.heightIn(min = 56.dp).background(Color.White).border(BorderStroke(1.5.dp, Ink))
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        MonoLabel(c.label)
        Text(c.answer, color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

// The four stacked strips, laid out like the bottom of a paper triage tag.
@Composable
private fun TagStrips(onTag: (Tag) -> Unit) {
    val strips = listOf(
        Triple(Tag.DECEASED, Color(0xFF161616), Color.White),
        Triple(Tag.IMMEDIATE, Color(0xFFC9413B), Color(0xFF161616)),
        Triple(Tag.DELAYED, Color(0xFFF1D23C), Color(0xFF161616)),
        Triple(Tag.MINOR, Color(0xFF3C9A48), Color(0xFF161616))
    )
    Column(Modifier.fillMaxWidth()) {
        strips.forEachIndexed { n, (tag, bg, fg) ->
            Box(
                Modifier.fillMaxWidth().height(48.dp).background(bg).clickable { onTag(tag) }
                    .drawBehind {
                        if (n > 0) drawLine(
                            Color.White.copy(alpha = 0.55f),
                            androidx.compose.ui.geometry.Offset(0f, 0f),
                            androidx.compose.ui.geometry.Offset(size.width, 0f),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(tag.label.uppercase(), color = fg, fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 5.sp)
            }
        }
    }
}

// ---------- 4. Feedback ----------

@Composable
private fun Feedback(r: Run, i: Int, button: String, onButton: () -> Unit) {
    val p = r.patients[i]
    val g = r.grades[i]
    val tagged = r.tags[i]
    val right = tagged == g.tag
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(tagColor(g.tag)).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
            val sub = if (tagged == null) "PATIENT %02d · NOT TAGGED".format(p.number)
            else "PATIENT %02d · YOU TAGGED %s".format(p.number, tagged.label.uppercase())
            Text(sub, color = tagText(g.tag).copy(alpha = 0.85f), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 1.sp)
            Text(
                if (right) "CORRECT: ${g.tag.label.uppercase()}" else "SHOULD BE ${g.tag.label.uppercase()}",
                color = tagText(g.tag), fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        TagStripe()
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.fillMaxWidth().background(Color.White).border(BorderStroke(1.5.dp, Ink))) {
                MonoLabel("${g.system}, step by step", Modifier.padding(start = 10.dp, top = 10.dp, bottom = 4.dp))
                val hit = g.decidingStep
                g.steps.forEachIndexed { n, s ->
                    StepRow(n + 1, s, when {
                        n < hit -> 0
                        n == hit -> 1
                        else -> 2
                    }, g.tag)
                }
            }
            Column(Modifier.fillMaxWidth().background(Color.White).border(BorderStroke(1.5.dp, Ink)).padding(12.dp)) {
                MonoLabel("Why it matters")
                Text(p.why, color = Ink, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
            }
            SeenCard(p, "What you saw", figureWidth = 56.dp, textSize = 13)
        }
        BigButton(button, Modifier.padding(14.dp), onButton)
    }
}

// state: 0 = passed, 1 = deciding step, 2 = not reached
@Composable
private fun StepRow(n: Int, s: Step, state: Int, tag: Tag) {
    val bg = if (state == 1) tagColor(tag).copy(alpha = 0.14f) else Color.White
    val fg = if (state == 2) Color(0xFF9AA1A8) else Ink
    Row(
        Modifier.fillMaxWidth().background(bg).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val boxBg = when (state) { 0 -> Ink; 1 -> tagColor(tag); else -> Color.White }
        val boxFg = when (state) { 0 -> Color.White; 1 -> tagText(tag); else -> Color(0xFF9AA1A8) }
        Box(
            Modifier.size(20.dp).background(boxBg).border(BorderStroke(1.5.dp, if (state == 2) Color(0xFFC0C5CA) else boxBg)),
            contentAlignment = Alignment.Center
        ) { Text("$n", color = boxFg, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 11.sp) }
        Column(Modifier.padding(start = 10.dp)) {
            Text(s.question, color = fg, fontSize = 13.sp, fontWeight = if (state == 1) FontWeight.Bold else FontWeight.Normal)
            if (s.answer.isNotEmpty()) {
                val result = s.result?.let { " → ${it.label}" } ?: ""
                Text(s.answer + result, color = fg, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

// ---------- 5. Results ----------

@Composable
private fun Results(r: Run, onHome: () -> Unit, onReview: (Int) -> Unit, onReviewAll: () -> Unit, onNew: () -> Unit) {
    val done = r.done
    val correct = done.count { r.correct(it) }
    val under = done.count { r.tags[it]!!.rank < r.grades[it].tag.rank }
    val over = done.count { r.tags[it]!!.rank > r.grades[it].tag.rank }
    val total = ((if (r.endedAt > 0) r.endedAt else System.currentTimeMillis()) - r.startedAt) / 1000
    Column(Modifier.fillMaxSize()) {
        TopBar("Scene complete", "${r.scene.name} · ${if (r.learn) "Learn" else "Drill"} mode", "HOME", onHome)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (done.isEmpty()) {
                Text("No patients were tagged.", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${correct * 100 / done.size}%", color = Ink, fontSize = 60.sp, fontWeight = FontWeight.Black, lineHeight = 60.sp)
                    Column(Modifier.padding(start = 12.dp, bottom = 8.dp)) {
                        Text("$correct of ${done.size} correct", color = Color(0xFF4B535B), fontSize = 13.sp)
                        Text("%d:%02d total · %d s per patient".format(total / 60, total % 60, total / done.size), color = Color(0xFF4B535B), fontSize = 13.sp)
                    }
                }
                if (done.size < r.patients.size) {
                    Text("Ended early: ${r.patients.size - done.size} patients not tagged.", color = Muted, fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("UNDER-TRIAGED $under")
                    Chip("OVER-TRIAGED $over")
                }
                Column(Modifier.fillMaxWidth().background(Color.White).border(BorderStroke(1.5.dp, Ink)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (t in listOf(Tag.IMMEDIATE, Tag.DELAYED, Tag.MINOR, Tag.DECEASED)) {
                        val of = done.filter { r.grades[it].tag == t }
                        val ok = of.count { r.correct(it) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(14.dp).background(tagColor(t)))
                            Text(t.label.uppercase(), color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                                modifier = Modifier.width(96.dp).padding(start = 8.dp))
                            Row(Modifier.weight(1f).height(12.dp).background(Color(0xFFDFE2E5))) {
                                val f = if (of.isEmpty()) 0f else ok.toFloat() / of.size
                                if (f > 0f) Box(Modifier.weight(f).fillMaxHeight().background(Ink))
                                if (f < 1f) Box(Modifier.weight(1f - f).fillMaxHeight())
                            }
                            Text("$ok/${of.size}", color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                                textAlign = TextAlign.End, modifier = Modifier.width(48.dp))
                        }
                    }
                }
                val missed = done.filter { !r.correct(it) }
                SectionLabel("Missed")
                if (missed.isEmpty()) Text("None. Every tag was right.", color = Muted, fontSize = 13.sp)
                for (i in missed) PatientLine(r, i) { onReview(i) }
            }
        }
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("REVIEW ALL", Modifier.weight(1f), onReviewAll)
            BigButton("NEW SCENE", Modifier.weight(1f), onNew)
        }
    }
}

@Composable
private fun Chip(text: String) {
    Text(text, color = Ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 11.sp,
        modifier = Modifier.background(Color.White).border(BorderStroke(1.5.dp, Ink)).padding(horizontal = 7.dp, vertical = 3.dp))
}

@Composable
private fun PatientLine(r: Run, i: Int, onClick: () -> Unit) {
    val g = r.grades[i]
    val tagged = r.tags[i]
    val decide = g.steps[g.decidingStep]
    Column(Modifier.fillMaxWidth().clickable { onClick() }) {
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("%02d".format(r.patients[i].number), color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(34.dp))
            Box(Modifier.size(14.dp).background(if (tagged != null) tagColor(tagged) else Color.White).border(BorderStroke(1.dp, Ink)))
            Text("→", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp))
            Box(Modifier.size(14.dp).background(tagColor(g.tag)))
            Text(decide.answer, color = Ink, fontSize = 12.5.sp, modifier = Modifier.weight(1f).padding(start = 10.dp))
            Text("›", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
    }
}

@Composable
private fun ReviewList(r: Run, onBack: () -> Unit, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar("All patients", "${r.scene.name} · tap one to review", "RESULTS", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp)) {
            for (i in r.done) PatientLine(r, i) { onPick(i) }
        }
    }
}
