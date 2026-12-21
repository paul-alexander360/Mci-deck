package com.paulalexander.mcideck

// Triage rules. Pure Kotlin, no Android, so it can be unit tested.

enum class Tag(val label: String, val rank: Int) {
    // rank = priority. Higher means sicker. Deceased is lowest because it gets no care now.
    DECEASED("Deceased", 0),
    MINOR("Minor", 1),
    DELAYED("Delayed", 2),
    IMMEDIATE("Immediate", 3)
}

enum class Avpu(val label: String) {
    ALERT("Alert"),
    VOICE("Responds to voice"),
    PAIN_APPROPRIATE("Pain, localizes or withdraws"),
    PAIN_INAPPROPRIATE("Pain, posturing or no purpose"),
    UNRESPONSIVE("Unresponsive")
}

// Everything a rescuer could find on this patient. The trainee reveals these one at a time.
data class Vitals(
    val walks: Boolean,
    val breathing: Boolean,
    val breathesAfterAirway: Boolean = false,
    val pulseWhenApneic: Boolean = false,      // JumpSTART: pulse check on a child who isn't breathing
    val breathesAfterRescue: Boolean = false,  // JumpSTART: 5 rescue breaths
    val respRate: Int,
    val radialPulse: Boolean,
    val capRefillSec: Double,
    val followsCommands: Boolean,
    val avpu: Avpu
)

// A spot on the body figure. x, y, rx, ry are in the figure's own drawing units,
// x for the patient's RIGHT side. Left side is mirrored. back = drawn on the back view.
enum class Spot(val back: Boolean, val x: Float, val y: Float, val rx: Float, val ry: Float, val sided: Boolean) {
    HEAD(false, 640f, 70f, 30f, 38f, false),
    CHEST(false, 640f, 255f, 55f, 26f, false),
    CHEST_SIDE(false, 607f, 262f, 26f, 30f, true),
    SHOULDER(false, 568f, 215f, 18f, 16f, true),
    ABDOMEN(false, 640f, 345f, 42f, 22f, false),
    PELVIS(false, 640f, 405f, 52f, 14f, false),
    HIP(false, 598f, 410f, 18f, 16f, true),
    UPPER_ARM(false, 562f, 285f, 12f, 30f, true),
    FOREARM(false, 540f, 370f, 12f, 30f, true),
    HAND(false, 518f, 440f, 15f, 18f, true),
    THIGH(false, 607f, 500f, 18f, 40f, true),
    LOWER_LEG(false, 605f, 655f, 13f, 32f, true),
    ANKLE(false, 610f, 735f, 12f, 12f, true),
    HEAD_BACK(true, 640f, 890f, 32f, 34f, false),
    UPPER_BACK(true, 640f, 1050f, 55f, 30f, false),
    LOWER_BACK(true, 640f, 1185f, 42f, 22f, false)
}

// How an injury is drawn on the body figure (Paul's colors).
enum class Mark {
    BURN,         // red shading
    CHEMICAL,     // green shading
    BLUNT,        // blue shading: fractures, cuts, crush and other blunt injuries
    PENETRATING   // red circle, not filled: gunshot, stab, impaled object
}

data class Injury(val spot: Spot, val left: Boolean = false, val number: Int = 1, val mark: Mark = Mark.BLUNT)

// The figure's centre line, used to mirror a spot to the other side.
const val BODY_MIDLINE = 640f

// Where an injury sits on its view, in the figure's drawing units.
// Spot x is for the patient's right. On the front view the patient's right is on the
// viewer's left; on the back view it is on the viewer's right.
fun Injury.drawX(): Float {
    val onViewerLeft = if (spot.back) left else !left
    return if (!spot.sided || onViewerLeft) spot.x else 2 * BODY_MIDLINE - spot.x
}

// Extra detail for printed instructor sheets.
data class Details(
    val hr: Int?,            // null = no pulse
    val sbp: Int?, val dbp: Int?,
    val spo2: Int?,
    val gcs: Int,
    val skin: String,
    val weightKg: Int,
    val allergies: String,
    val meds: String,
    val injuryLines: List<String>,
    val moulage: String,
    val rolePlay: String
)

data class Patient(
    val number: Int,
    val male: Boolean,
    val age: Int,
    val seen: String,       // "What you see"
    val why: String,        // "Why it matters" teaching point
    val vitals: Vitals,
    val injuries: List<Injury> = emptyList(),
    val details: Details? = null
) {
    val isChild: Boolean get() = age in 1..8
    val ageText: String get() = if (age < 1) "infant" else "about $age yrs"
}

// One line of the algorithm, as shown on the feedback screen.
data class Step(val question: String, val answer: String, val result: Tag?)

data class Grade(val tag: Tag, val steps: List<Step>, val system: String) {
    // 0-based index of the step that decided the tag
    val decidingStep: Int get() = steps.indexOfFirst { it.result != null }
}

object Triage {
    // Children 1 to 8 use JumpSTART when the chosen system is START.
    fun grade(p: Patient): Grade = if (p.isChild) jumpStart(p) else start(p)

    fun start(p: Patient): Grade {
        val v = p.vitals
        val steps = mutableListOf<Step>()
        fun done(t: Tag) = Grade(t, steps + allStartSteps.drop(steps.size).map { Step(it, "", null) }, "START")

        if (v.walks) { steps += Step(Q_WALK, "Yes", Tag.MINOR); return done(Tag.MINOR) }
        steps += Step(Q_WALK, "No", null)

        if (!v.breathing) {
            return if (v.breathesAfterAirway) {
                steps += Step(Q_BREATH, "Only after airway opened", Tag.IMMEDIATE); done(Tag.IMMEDIATE)
            } else {
                steps += Step(Q_BREATH, "No, even after airway opened", Tag.DECEASED); done(Tag.DECEASED)
            }
        }
        steps += Step(Q_BREATH, "Yes", null)

        if (v.respRate > 30) { steps += Step(Q_RATE, "${v.respRate}, over 30", Tag.IMMEDIATE); return done(Tag.IMMEDIATE) }
        steps += Step(Q_RATE, "${v.respRate}, 30 or under", null)

        if (!v.radialPulse || v.capRefillSec > 2.0) {
            steps += Step(Q_PERF, perfText(v), Tag.IMMEDIATE); return done(Tag.IMMEDIATE)
        }
        steps += Step(Q_PERF, perfText(v), null)

        if (!v.followsCommands) { steps += Step(Q_MENTAL, "No", Tag.IMMEDIATE); return done(Tag.IMMEDIATE) }
        steps += Step(Q_MENTAL, "Yes, so Delayed", Tag.DELAYED)
        return done(Tag.DELAYED)
    }

    fun jumpStart(p: Patient): Grade {
        val v = p.vitals
        val steps = mutableListOf<Step>()
        fun done(t: Tag) = Grade(t, steps + allJumpSteps.drop(steps.size).map { Step(it, "", null) }, "JumpSTART")

        if (v.walks) { steps += Step(Q_WALK, "Yes", Tag.MINOR); return done(Tag.MINOR) }
        steps += Step(Q_WALK, "No", null)

        if (!v.breathing) {
            val r = when {
                v.breathesAfterAirway -> Step(Q_BREATH_KID, "Only after airway opened", Tag.IMMEDIATE)
                !v.pulseWhenApneic -> Step(Q_BREATH_KID, "No, and no pulse", Tag.DECEASED)
                v.breathesAfterRescue -> Step(Q_BREATH_KID, "Pulse, breathing after 5 rescue breaths", Tag.IMMEDIATE)
                else -> Step(Q_BREATH_KID, "Pulse, still no breathing after 5 rescue breaths", Tag.DECEASED)
            }
            steps += r; return done(r.result!!)
        }
        steps += Step(Q_BREATH_KID, "Yes", null)

        if (v.respRate < 15 || v.respRate > 45) {
            steps += Step(Q_RATE_KID, "${v.respRate}, outside 15 to 45", Tag.IMMEDIATE); return done(Tag.IMMEDIATE)
        }
        steps += Step(Q_RATE_KID, "${v.respRate}, within 15 to 45", null)

        if (!v.radialPulse) { steps += Step(Q_PULSE_KID, "No", Tag.IMMEDIATE); return done(Tag.IMMEDIATE) }
        steps += Step(Q_PULSE_KID, "Yes", null)

        if (v.avpu == Avpu.PAIN_INAPPROPRIATE || v.avpu == Avpu.UNRESPONSIVE) {
            steps += Step(Q_AVPU, v.avpu.label, Tag.IMMEDIATE); return done(Tag.IMMEDIATE)
        }
        steps += Step(Q_AVPU, "${v.avpu.label}, so Delayed", Tag.DELAYED)
        return done(Tag.DELAYED)
    }

    private fun perfText(v: Vitals): String {
        val pulse = if (v.radialPulse) "radial present" else "no radial"
        return "$pulse, refill ${fmtSec(v.capRefillSec)}"
    }

    fun fmtSec(s: Double): String = if (s % 1.0 == 0.0) "${s.toInt()} s" else "$s s"

    const val Q_WALK = "Walking?"
    const val Q_BREATH = "Breathing? (open airway if not)"
    const val Q_RATE = "Resp rate over 30?"
    const val Q_PERF = "Radial pulse / cap refill over 2 s?"
    const val Q_MENTAL = "Follows simple commands?"
    const val Q_BREATH_KID = "Breathing? (airway, pulse, 5 rescue breaths)"
    const val Q_RATE_KID = "Resp rate under 15 or over 45?"
    const val Q_PULSE_KID = "Palpable peripheral pulse?"
    const val Q_AVPU = "AVPU: P inappropriate or U?"

    private val allStartSteps = listOf(Q_WALK, Q_BREATH, Q_RATE, Q_PERF, Q_MENTAL)
    private val allJumpSteps = listOf(Q_WALK, Q_BREATH_KID, Q_RATE_KID, Q_PULSE_KID, Q_AVPU)
}

// The four triage checks a rescuer does, with the answer for this patient.
data class Check(val label: String, val answer: String)

fun Patient.checks(): List<Check> {
    val v = vitals
    val yn = { b: Boolean -> if (b) "YES" else "NO" }
    val breathing = when {
        v.breathing -> "YES · ${v.respRate}"
        v.breathesAfterAirway -> "NO · AIRWAY OPENED: BREATHING ${v.respRate}"
        !isChild -> "NO · AIRWAY OPENED: NONE"
        !v.pulseWhenApneic -> "NO · NO PULSE"
        v.breathesAfterRescue -> "NO · PULSE · 5 BREATHS: BREATHING ${v.respRate}"
        else -> "NO · PULSE · 5 BREATHS: NONE"
    }
    // Not breathing even after airway (and rescue breaths): no circulation to measure.
    val noLife = !v.breathing && !v.breathesAfterAirway && !v.breathesAfterRescue
    return if (isChild) listOf(
        Check("Walk?", yn(v.walks)),
        Check("Breathing · rate", breathing),
        Check("Peripheral pulse", yn(v.radialPulse)),
        Check("AVPU", v.avpu.label.uppercase())
    ) else listOf(
        Check("Walk?", yn(v.walks)),
        Check("Breathing · rate", breathing),
        Check("Radial · cap refill", if (noLife) "NO · NO REFILL" else "${yn(v.radialPulse)} · ${Triage.fmtSec(v.capRefillSec)}"),
        Check("Follows commands", yn(v.followsCommands))
    )
}
