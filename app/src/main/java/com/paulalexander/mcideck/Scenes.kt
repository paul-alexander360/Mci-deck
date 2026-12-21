package com.paulalexander.mcideck

import kotlin.math.roundToInt
import kotlin.random.Random

// Incident scenes and the patient generator. Pure Kotlin, no Android.

data class Scene(
    val id: String,
    val name: String,
    val hint: String,
    val place: String,
    val dispatch: String,
    val arrival: String,
    val resources: String,
    val mix: Map<Tag, Double>,       // how many of each tag to expect
    val positions: List<String>,
    val mechanisms: Set<Mechanism>   // only injuries with one of these are used here
)

object Scenes {
    val busRollover = Scene(
        id = "bus",
        name = "Charter bus rollover",
        hint = "Passengers thrown and trapped",
        place = "Hwy 9 at Mill Creek",
        dispatch = "Bus vs. guardrail, vehicle on its side in the ditch. Caller reports \"lots of people hurt.\" Fire en route.",
        arrival = "Bus on passenger side. Driver out and walking. Passengers exiting through the roof hatch. Several still inside. No fire, no fuel leak.",
        resources = "You and your partner are first in. 3 more ambulances 12 min out. Trauma center 35 min by ground.",
        mix = mapOf(Tag.MINOR to 0.38, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.26, Tag.DECEASED to 0.06),
        positions = listOf(
            "Sitting in the aisle near row 6", "Lying against the windows on the low side",
            "Wedged between two seats", "Lying in the ditch beside the bus",
            "Sitting on the grass by the roof hatch", "Near the rear emergency door",
            "Pinned under a seat back", "Leaning against the front wheel"
        ),
        mechanisms = setOf(Mechanism.VEHICLE, Mechanism.BLUNT, Mechanism.CRUSH, Mechanism.PENETRATING)
    )

    val officeCollapse = Scene(
        id = "office",
        name = "Office building collapse",
        hint = "Crush, dust, trapped patients",
        place = "400 block of Commerce St",
        dispatch = "Partial collapse of a three-story office building during work hours. Multiple callers, people trapped.",
        arrival = "East wall and part of the second floor are down. Heavy dust. Workers walking out the front. Fire has the gas shut off.",
        resources = "You are the second unit in. Fire has two engines and a truck on scene. 4 ambulances 10 min out. Trauma center 20 min.",
        mix = mapOf(Tag.MINOR to 0.34, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.26, Tag.DECEASED to 0.10),
        positions = listOf(
            "Under a desk near the collapsed wall", "Partly covered by ceiling tiles",
            "Sitting in the stairwell", "Lying in the parking lot by the front door",
            "In a hallway full of dust", "Beside a fallen bookshelf",
            "Near the break room, legs under debris", "Leaning on a car outside"
        ),
        mechanisms = setOf(Mechanism.FALL, Mechanism.BLUNT, Mechanism.CRUSH, Mechanism.PENETRATING)
    )

    val bleachers = Scene(
        id = "stadium",
        name = "Stadium bleacher failure",
        hint = "Falls, fractures, crowd",
        place = "County fairgrounds arena",
        dispatch = "Section of grandstand bleachers collapsed during an evening concert. Crowd of about 600.",
        arrival = "Middle section folded down, roughly 15 feet. People climbing out of the frame. Crowd moving onto the arena floor. Lights still on.",
        resources = "You are first in. Event security on scene. 3 ambulances and an engine 8 min out. Trauma center 25 min.",
        mix = mapOf(Tag.MINOR to 0.40, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.24, Tag.DECEASED to 0.06),
        positions = listOf(
            "At the base of the collapsed section", "Lying across two bleacher boards",
            "Under the frame near the stairs", "Sitting in the arena dirt",
            "On the grass behind the bleachers", "Tangled in the railing",
            "Near the concession stand", "Lying by the stage barrier"
        ),
        mechanisms = setOf(Mechanism.FALL, Mechanism.BLUNT, Mechanism.CRUSH)
    )

    val plantExplosion = Scene(
        id = "plant",
        name = "Chemical plant explosion",
        hint = "Burns, chemical exposure, blast",
        place = "Riverside Chemical, 2200 Industrial Pkwy",
        dispatch = "Explosion and fire at a chemical plant during shift change. Workers reporting burns and a strong chemical smell.",
        arrival = "Fire is knocking down a small fire in the mixing building. Hazmat has set a decon line upwind. Workers gathered in the lot, some soaked with chemicals.",
        resources = "You are first in at the triage area past decon. Hazmat and two engines on scene. 4 ambulances 10 min out. Burn center 40 min by ground.",
        mix = mapOf(Tag.MINOR to 0.40, Tag.DELAYED to 0.28, Tag.IMMEDIATE to 0.24, Tag.DECEASED to 0.08),
        positions = listOf(
            "Sitting at the end of the decon line", "Lying on the grass upwind of the building",
            "Leaning against a truck in the lot", "Near the loading dock",
            "Brought out of the mixing building by fire", "Sitting on the curb by the gate",
            "Lying by the guard shack", "Standing by the emergency shower"
        ),
        mechanisms = setOf(Mechanism.BURN, Mechanism.BLAST, Mechanism.CHEMICAL, Mechanism.FALL, Mechanism.BLUNT, Mechanism.PENETRATING)
    )

    val all = listOf(busRollover, officeCollapse, bleachers, plantExplosion)
}

private class Pick(val rng: Random) {
    fun <T> one(list: List<T>): T = list[rng.nextInt(list.size)]
    fun int(a: Int, b: Int) = rng.nextInt(a, b + 1)
    fun chance(p: Double) = rng.nextDouble() < p
}

object PatientGenerator {

    fun generate(scene: Scene, count: Int, seed: Long = System.nanoTime()): List<Patient> =
        generate(scene, tagCounts(scene, count).toMap(), seed)

    // Exact number of patients for each tag (instructor decks).
    fun generate(scene: Scene, counts: Map<Tag, Int>, seed: Long = System.nanoTime()): List<Patient> {
        val pick = Pick(Random(seed))
        val tags = counts.flatMap { (t, n) -> List(n) { t } }.shuffled(pick.rng)
        return tags.mapIndexed { i, tag -> makePatient(scene, i + 1, tag, pick) }
    }

    // Exact counts per tag, rounded so they add up to the total.
    fun tagCounts(scene: Scene, count: Int): List<Pair<Tag, Int>> {
        val order = listOf(Tag.MINOR, Tag.DELAYED, Tag.IMMEDIATE, Tag.DECEASED)
        val raw = order.map { scene.mix[it] ?: 0.0 }
        val sum = raw.sum()
        val counts = raw.map { (it / sum * count).roundToInt() }.toMutableList()
        // Fix rounding: adjust the biggest group.
        var diff = count - counts.sum()
        while (diff != 0) {
            val i = counts.indices.maxBy { counts[it] }
            if (diff > 0) { counts[i]++; diff-- } else { counts[i]--; diff++ }
        }
        return order.zip(counts)
    }

    // One injury on one patient: which library entry, which side, and which of its
    // possible effects actually happened.
    private class Hurt(val def: InjuryDef, val left: Boolean, val effects: Set<Effect>)

    // Effects an extra injury may add without changing the patient's tag.
    private fun allowedExtra(tag: Tag): Set<Effect> = when (tag) {
        Tag.MINOR -> emptySet()
        Tag.DELAYED -> setOf(Effect.WALKING)
        Tag.IMMEDIATE -> setOf(Effect.WALKING, Effect.BREATHING, Effect.PERFUSION, Effect.MENTAL)
        Tag.DECEASED -> emptySet()
    }

    // Picks the injuries. The first injury puts the patient in the target tag; the
    // rest are extra findings that can't change it. START then grades the patient.
    // Body areas that can only have one injury each. Pelvis and hip count as one area
    // (Paul: never both on the same patient), and so do the chest and the side of the chest.
    private fun area(spot: Spot): String = when (spot) {
        Spot.PELVIS, Spot.HIP -> "pelvis"
        Spot.CHEST, Spot.CHEST_SIDE -> "chest"
        else -> spot.name
    }

    // Injuries that can happen at this scene: they share a mechanism with it.
    fun injuriesFor(scene: Scene): List<InjuryDef> =
        InjuryLibrary.all.filter { d -> d.mechanisms.any { it in scene.mechanisms } }

    private fun pickInjuries(scene: Scene, tag: Tag, pick: Pick): List<Hurt> {
        val lib = injuriesFor(scene)
        val first: Hurt = when (tag) {
            Tag.MINOR -> Hurt(pick.one(lib.filter { !it.major }), pick.chance(0.5), emptySet())
            Tag.DELAYED -> Hurt(pick.one(lib.filter { Effect.WALKING in it.can && it.always.all { e -> e == Effect.WALKING } }),
                pick.chance(0.5), setOf(Effect.WALKING))
            Tag.IMMEDIATE -> {
                val crit = pick.one(listOf(Effect.BREATHING, Effect.PERFUSION, Effect.PERFUSION, Effect.MENTAL, Effect.AIRWAY))
                val red = setOf(Effect.WALKING, Effect.BREATHING, Effect.PERFUSION, Effect.MENTAL, crit)
                val def = pick.one(lib.filter { crit in it.can && red.containsAll(it.always) })
                Hurt(def, pick.chance(0.5), def.always + crit)
            }
            Tag.DECEASED -> Hurt(pick.one(lib.filter { Effect.DEATH in it.can }), pick.chance(0.5), setOf(Effect.DEATH))
        }
        val out = mutableListOf(first)
        val extras = when (pick.rng.nextDouble()) {
            in 0.0..0.45 -> 0
            in 0.45..0.85 -> 1
            else -> 2
        }
        val ok = allowedExtra(tag)
        repeat(extras) {
            // Minor patients only get minor extras. Others can get majors whose effects stay in bounds.
            val pool = lib.filter { d ->
                (tag != Tag.MINOR || !d.major) &&
                    (tag == Tag.DECEASED || ok.containsAll(d.always)) &&
                    out.none { area(it.def.spot) == area(d.spot) } &&
                    out.none { it.def.type == d.type && it.def.spot == d.spot }
            }
            if (pool.isEmpty()) return@repeat
            val def = pick.one(pool)
            val fx = if (tag == Tag.DECEASED) emptySet()
                else def.always + def.can.intersect(ok).filter { pick.chance(0.5) }
            out += Hurt(def, pick.chance(0.5), fx)
        }
        return out
    }

    private fun makePatient(scene: Scene, number: Int, tag: Tag, pick: Pick): Patient {
        val age = pick.int(18, 80)   // adults only (Paul, 2026-12-21)
        val male = pick.chance(0.5)
        val he = if (male) "he" else "she"
        val his = if (male) "his" else "her"
        val him = if (male) "him" else "her"
        fun words(t: String, left: Boolean): String {
            val side = if (left) "left" else "right"
            return fill(t, he, his, him).replace("{side}", side).replace("{Side}", side.replaceFirstChar { it.uppercase() })
        }

        val hurts = pickInjuries(scene, tag, pick)
        val fx = hurts.flatMap { it.effects }.toSet()
        val vitals = vitalsFor(tag, fx, pick)

        val seen = buildString {
            append(pick.one(scene.positions)).append(". ")
            append(hurts.joinToString(" ") { words(it.def.seen, it.left) })
            cue(tag, fx, pick)?.let { append(" ").append(fill(it, he, his, him)) }
        }
        val injuries = hurts.mapIndexed { i, h -> Injury(h.def.spot, h.left, number = i + 1) }
        val lines = hurts.map { h -> (if (h.def.major) "Major: " else "Minor: ") + words(h.def.name, h.left) }
        val moulage = hurts.joinToString(" ") { words(it.def.moulage, it.left) }

        val draft = Patient(number, male, age, seen, "", vitals, injuries)
        val grade = Triage.grade(draft)
        val why = whyText(grade, hurts, ::words)
        val details = detailsFor(tag, fx, pick).copy(
            injuryLines = lines,
            moulage = moulage,
            rolePlay = fill(pick.one(decidingEffect(grade)?.let { rolePlay.getValue(it) } ?: minorRolePlay), he, his, him)
        )
        return draft.copy(why = fill(why, he, his, him), details = details)
    }

    // Vitals that match the effects. START only looks at these.
    private fun vitalsFor(tag: Tag, fx: Set<Effect>, pick: Pick): Vitals {
        var v = Vitals(
            walks = tag == Tag.MINOR, breathing = true, respRate = pick.int(14, 26),
            radialPulse = true, capRefillSec = pick.one(listOf(1.0, 1.5, 2.0)),
            followsCommands = true, avpu = Avpu.ALERT
        )
        if (Effect.BREATHING in fx) v = v.copy(respRate = pick.int(32, 44))
        if (Effect.PERFUSION in fx) v = if (pick.chance(0.5)) v.copy(radialPulse = false, capRefillSec = pick.one(listOf(3.0, 4.0, 5.0)))
            else v.copy(capRefillSec = pick.one(listOf(3.0, 4.0)))
        if (Effect.MENTAL in fx) v = v.copy(followsCommands = false, avpu = pick.one(listOf(Avpu.VOICE, Avpu.PAIN_APPROPRIATE, Avpu.UNRESPONSIVE)))
        if (Effect.AIRWAY in fx) v = v.copy(breathing = false, breathesAfterAirway = true, respRate = pick.int(8, 24),
            followsCommands = false, avpu = Avpu.UNRESPONSIVE)
        if (Effect.DEATH in fx) v = v.copy(breathing = false, breathesAfterAirway = false, respRate = 0, radialPulse = false,
            capRefillSec = 5.0, followsCommands = false, avpu = Avpu.UNRESPONSIVE)
        return v
    }

    // One sentence about how the patient looks overall, so the picture matches the checks.
    private fun cue(tag: Tag, fx: Set<Effect>, pick: Pick): String? = when {
        Effect.DEATH in fx -> "Not moving. No chest rise."
        Effect.AIRWAY in fx -> pick.one(listOf("Not moving, no sound, lips dusky.", "Limp, head flopped forward, no chest rise."))
        else -> listOfNotNull(
            if (Effect.BREATHING in fx) pick.one(listOf("Short, fast breaths, can only say a few words.", "Breathing hard and fast.")) else null,
            if (Effect.PERFUSION in fx) pick.one(listOf("Pale, sweaty, skin cool.", "Gray and restless.")) else null,
            if (Effect.MENTAL in fx) pick.one(listOf("Confused, keeps asking what happened.", "Mumbling, doesn't answer questions.", "Eyes closed, moans when touched.")) else null,
            if (tag == Tag.DELAYED) pick.one(listOf("Can't get up.", "Won't try to stand. Talking clearly.", "Alert and scared, stays down.")) else null,
            if (tag == Tag.MINOR) pick.one(listOf("Upset but moving around.", "Talking, looking around.", "Calm, asking what to do.")) else null
        ).joinToString(" ").ifEmpty { null }
    }

    // The START step that decided the tag, as an effect.
    private fun decidingEffect(g: Grade): Effect? = when (g.decidingStep) {
        0 -> null
        1 -> if (g.tag == Tag.DECEASED) Effect.DEATH else Effect.AIRWAY
        2 -> Effect.BREATHING
        3 -> Effect.PERFUSION
        4 -> if (g.tag == Tag.IMMEDIATE) Effect.MENTAL else Effect.WALKING
        else -> null
    }

    private fun whyText(g: Grade, hurts: List<Hurt>, words: (String, Boolean) -> String): String {
        val e = decidingEffect(g)
        val cause = hurts.firstOrNull { e != null && e in it.effects }?.let { words(it.def.name, it.left) }
        return when (e) {
            null -> "Walked when asked. In START that makes {him} Minor for now" +
                (if (hurts.isNotEmpty()) ", even with the ${words(hurts[0].def.name, hurts[0].left)}" else "") + ". Re-check later."
            Effect.WALKING -> "Can't walk" + (cause?.let { " because of the $it" } ?: "") +
                ", but breathing, pulse and mental status are all normal. That is Delayed."
            Effect.BREATHING -> "Breathing over 30" + (cause?.let { " from the $it" } ?: "") +
                ". That alone is Immediate. You don't need to check the pulse."
            Effect.PERFUSION -> "The " + (cause ?: "injury") + " is causing shock: no radial pulse or refill over 2 seconds. That is Immediate."
            Effect.MENTAL -> "Can't follow a simple command" + (cause?.let { " after the $it" } ?: "") + ". That is Immediate."
            Effect.AIRWAY -> "Not breathing until the airway was opened" + (cause?.let { " (${it})" } ?: "") + ". Anyone who needs that is Immediate."
            Effect.DEATH -> "No breathing even after the airway is opened" + (cause?.let { " (${it})" } ?: "") + ". In START that is Deceased (Expectant). Move on."
        }
    }

    // Vital signs and history for printed sheets (no BP or SpO2 shown: no equipment in MCI triage).
    private fun detailsFor(tag: Tag, fx: Set<Effect>, pick: Pick): Details {
        var hr = pick.int(78, 104)
        var gcs = 15
        var skin = pick.one(listOf("Normal", "Warm, dry"))
        if (tag == Tag.DELAYED) hr = pick.int(92, 115)
        if (Effect.BREATHING in fx) { hr = pick.int(112, 132); skin = "Pale, sweaty" }
        if (Effect.PERFUSION in fx) { hr = pick.int(124, 146); skin = "Pale, cool, clammy" }
        if (Effect.MENTAL in fx) gcs = pick.int(7, 12)
        if (Effect.AIRWAY in fx) { hr = pick.int(50, 70); gcs = pick.int(3, 6); skin = "Dusky" }
        val dead = Effect.DEATH in fx
        if (dead) { gcs = 3; skin = "Pale, cold" }
        val weight = pick.int(55, 110)
        val allergies = pick.one(listOf("None known", "None known", "None known", "None known", "Penicillin", "Sulfa", "Latex", "Bee stings", "Peanuts"))
        val meds = pick.one(listOf("None", "None", "Lisinopril", "Metformin", "Albuterol inhaler", "Apixaban (blood thinner)", "Atorvastatin"))
        return Details(
            hr = if (dead) null else hr, sbp = null, dbp = null, spo2 = null, gcs = gcs, skin = skin,
            weightKg = weight, allergies = allergies, meds = meds,
            injuryLines = emptyList(), moulage = "", rolePlay = ""
        )
    }

    private fun fill(s: String, he: String, his: String, him: String): String =
        s.replace("{He}", he.replaceFirstChar { it.uppercase() })
            .replace("{His}", his.replaceFirstChar { it.uppercase() })
            .replace("{he}", he).replace("{his}", his).replace("{him}", him)

    private val minorRolePlay = listOf(
        "\"It stings!\" Upset but walks to the collection point when told.",
        "Wants to help others. Walks fine. Keeps asking where to go.",
        "\"Is everyone okay? Can I call my family?\" Walks when asked."
    )

    // What the role player says and does, by the finding that decides the tag.
    private val rolePlay: Map<Effect, List<String>> = mapOf(
        Effect.WALKING to listOf(
            "\"I can't get up, it hurts too much.\" Answers every question, squeezes hands on command.",
            "Scared. Will not try to stand. Calms down when someone stays with you.",
            "\"Please don't move me.\" Talks clearly, knows where you are.",
            "\"Is everyone okay? Can I call my family?\" Follows every instruction."
        ),
        Effect.BREATHING to listOf(
            "Speak only 2 or 3 words at a time. Breathe fast. Grab your ribs when you breathe in.",
            "\"Can't... breathe.\" Sit up, lean forward, look scared."
        ),
        Effect.PERFUSION to listOf(
            "Anxious, answers questions. Gets quieter if not treated in 10 min.",
            "Restless and thirsty. \"I feel cold.\" Slow to answer after 5 min.",
            "\"Am I going to die?\" Keeps trying to sit up, then feels dizzy."
        ),
        Effect.MENTAL to listOf(
            "Ask \"What happened?\" over and over. Don't follow commands. Don't squeeze hands.",
            "Mumble words that don't make sense. Pull away from pain, don't open your eyes to voice."
        ),
        Effect.AIRWAY to listOf(
            "Unresponsive. Hold your breath until the airway is opened, then breathe slowly with a snoring sound."
        ),
        Effect.DEATH to listOf(
            "Manikin, or a role player who stays completely still and does not breathe when the airway is opened."
        )
    )
}
