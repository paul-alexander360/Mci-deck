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
    val childShare: Double,          // share of patients aged 1 to 8 (JumpSTART)
    val teenShare: Double,           // share aged 9 to 17
    val mix: Map<Tag, Double>,       // how many of each tag to expect
    val positions: List<String>
)

object Scenes {
    val busRollover = Scene(
        id = "bus",
        name = "School bus rollover",
        hint = "Mostly children · JumpSTART applies",
        place = "Hwy 9 at Mill Creek",
        dispatch = "Bus vs. guardrail, vehicle on its side in the ditch. Caller reports \"lots of kids hurt.\" Fire en route.",
        arrival = "Bus on passenger side. Driver out and walking. Students exiting through the roof hatch. Several still inside. No fire, no fuel leak.",
        resources = "You and your partner are first in. 3 more ambulances 12 min out. Trauma center 35 min by ground.",
        childShare = 0.45, teenShare = 0.45,
        mix = mapOf(Tag.MINOR to 0.38, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.26, Tag.DECEASED to 0.06),
        positions = listOf(
            "Sitting in the aisle near row 6", "Lying against the windows on the low side",
            "Wedged between two seats", "Lying in the ditch beside the bus",
            "Sitting on the grass by the roof hatch", "Near the rear emergency door",
            "Pinned under a seat back", "Leaning against the front wheel"
        )
    )

    val officeCollapse = Scene(
        id = "office",
        name = "Office building collapse",
        hint = "Crush, dust, trapped patients",
        place = "400 block of Commerce St",
        dispatch = "Partial collapse of a three-story office building during work hours. Multiple callers, people trapped.",
        arrival = "East wall and part of the second floor are down. Heavy dust. Workers walking out the front. Fire has the gas shut off.",
        resources = "You are the second unit in. Fire has two engines and a truck on scene. 4 ambulances 10 min out. Trauma center 20 min.",
        childShare = 0.0, teenShare = 0.02,
        mix = mapOf(Tag.MINOR to 0.34, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.26, Tag.DECEASED to 0.10),
        positions = listOf(
            "Under a desk near the collapsed wall", "Partly covered by ceiling tiles",
            "Sitting in the stairwell", "Lying in the parking lot by the front door",
            "In a hallway full of dust", "Beside a fallen bookshelf",
            "Near the break room, legs under debris", "Leaning on a car outside"
        )
    )

    val bleachers = Scene(
        id = "stadium",
        name = "Stadium bleacher failure",
        hint = "Falls, fractures, mixed ages",
        place = "Riverside High football field",
        dispatch = "Section of home bleachers collapsed during a Friday night game. Crowd of about 600.",
        arrival = "Middle section folded down, roughly 15 feet. People climbing out of the frame. Crowd moving onto the field. Lights still on.",
        resources = "You are first in. School resource officer on scene. 3 ambulances and an engine 8 min out. Trauma center 25 min.",
        childShare = 0.18, teenShare = 0.30,
        mix = mapOf(Tag.MINOR to 0.40, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.24, Tag.DECEASED to 0.06),
        positions = listOf(
            "At the base of the collapsed section", "Lying across two bleacher boards",
            "Under the frame near the stairs", "Sitting on the track",
            "On the grass behind the bleachers", "Tangled in the railing",
            "Near the concession stand", "Lying on the sideline"
        )
    )

    val all = listOf(busRollover, officeCollapse, bleachers)
}

private class Pick(val rng: Random) {
    fun <T> one(list: List<T>): T = list[rng.nextInt(list.size)]
    fun int(a: Int, b: Int) = rng.nextInt(a, b + 1)
    fun chance(p: Double) = rng.nextDouble() < p
}

// Kinds of patient, each with the vitals that put them in their tag.
private enum class Kind(val tag: Tag) {
    WALKING(Tag.MINOR),
    STABLE_HURT(Tag.DELAYED),
    AIRWAY(Tag.IMMEDIATE),
    FAST_BREATHING(Tag.IMMEDIATE),
    SHOCK(Tag.IMMEDIATE),
    ALTERED(Tag.IMMEDIATE),
    RESCUE_BREATHS(Tag.IMMEDIATE),   // children only
    APNEIC(Tag.DECEASED)
}

object PatientGenerator {

    fun generate(scene: Scene, count: Int, seed: Long = System.nanoTime()): List<Patient> {
        val pick = Pick(Random(seed))
        val tags = tagCounts(scene, count).flatMap { (t, n) -> List(n) { t } }.shuffled(pick.rng)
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

    private fun makePatient(scene: Scene, number: Int, tag: Tag, pick: Pick): Patient {
        val age = pickAge(scene, pick)
        val child = age in 1..8
        val kind = pickKind(tag, child, pick)
        val male = pick.chance(0.5)
        val vitals = vitalsFor(kind, child, pick)
        val he = if (male) "he" else "she"
        val his = if (male) "his" else "her"
        val him = if (male) "him" else "her"
        val seen = buildString {
            append(pick.one(scene.positions)).append(". ")
            append(fill(pick.one(looks.getValue(kind)), he, his, him))
        }
        val why = if (child) whyKid.getValue(kind) else whyAdult.getValue(kind)
        return Patient(number, male, age, seen, fill(why, he, his, him), vitals)
    }

    private fun pickAge(scene: Scene, pick: Pick): Int {
        val r = pick.rng.nextDouble()
        return when {
            r < scene.childShare -> pick.int(2, 8)
            r < scene.childShare + scene.teenShare -> pick.int(9, 17)
            else -> pick.int(19, 78)
        }
    }

    private fun pickKind(tag: Tag, child: Boolean, pick: Pick): Kind = when (tag) {
        Tag.MINOR -> Kind.WALKING
        Tag.DELAYED -> Kind.STABLE_HURT
        Tag.DECEASED -> Kind.APNEIC
        Tag.IMMEDIATE -> {
            val kinds = mutableListOf(Kind.FAST_BREATHING, Kind.SHOCK, Kind.SHOCK, Kind.ALTERED, Kind.AIRWAY)
            if (child) kinds += Kind.RESCUE_BREATHS
            pick.one(kinds)
        }
    }

    // Vitals that are normal for the age group, then changed to fit the kind.
    private fun vitalsFor(kind: Kind, child: Boolean, pick: Pick): Vitals {
        val normalRate = if (child) pick.int(20, 40) else pick.int(14, 26)
        val base = Vitals(
            walks = false, breathing = true, respRate = normalRate,
            radialPulse = true, capRefillSec = pick.one(listOf(1.0, 1.5, 2.0)),
            followsCommands = true, avpu = pick.one(listOf(Avpu.ALERT, Avpu.ALERT, Avpu.VOICE))
        )
        return when (kind) {
            Kind.WALKING -> base.copy(walks = true)
            Kind.STABLE_HURT -> base
            Kind.FAST_BREATHING ->
                if (child) base.copy(respRate = pick.int(48, 60))
                else base.copy(respRate = pick.int(32, 44))
            Kind.SHOCK ->
                if (child) base.copy(radialPulse = false, capRefillSec = pick.one(listOf(3.0, 4.0)))
                else if (pick.chance(0.5)) base.copy(radialPulse = false, capRefillSec = pick.one(listOf(3.0, 4.0, 5.0)))
                else base.copy(capRefillSec = pick.one(listOf(3.0, 4.0)))
            Kind.ALTERED ->
                if (child) base.copy(followsCommands = false, avpu = pick.one(listOf(Avpu.PAIN_INAPPROPRIATE, Avpu.UNRESPONSIVE)))
                else base.copy(followsCommands = false, avpu = pick.one(listOf(Avpu.VOICE, Avpu.PAIN_APPROPRIATE, Avpu.UNRESPONSIVE)))
            Kind.AIRWAY -> base.copy(
                breathing = false, breathesAfterAirway = true,
                respRate = if (child) pick.int(14, 30) else pick.int(8, 24),
                followsCommands = false, avpu = Avpu.UNRESPONSIVE
            )
            Kind.RESCUE_BREATHS -> base.copy(
                breathing = false, pulseWhenApneic = true, breathesAfterRescue = true,
                respRate = pick.int(10, 20), followsCommands = false, avpu = Avpu.UNRESPONSIVE
            )
            Kind.APNEIC -> {
                val pulse = child && pick.chance(0.4)
                base.copy(
                    breathing = false, pulseWhenApneic = pulse, respRate = 0, radialPulse = false,
                    capRefillSec = 5.0, followsCommands = false, avpu = Avpu.UNRESPONSIVE
                )
            }
        }
    }

    private fun fill(s: String, he: String, his: String, him: String): String {
        val out = s.replace("{He}", he.replaceFirstChar { it.uppercase() })
            .replace("{His}", his.replaceFirstChar { it.uppercase() })
            .replace("{he}", he).replace("{his}", his).replace("{him}", him)
        return out
    }

    private val looks: Map<Kind, List<String>> = mapOf(
        Kind.WALKING to listOf(
            "Crying, holding a scraped forearm.",
            "Small cut on the forehead, bleeding has slowed. Talking to friends.",
            "Holding {his} wrist. Says it hurts but {he} looks around when you call out.",
            "Nosebleed, shirt covered in blood. Calm and talking.",
            "Limping on a twisted ankle, still bearing weight.",
            "Bruised shoulder and scraped palms. Asking for {his} phone."
        ),
        Kind.STABLE_HURT to listOf(
            "Lower leg bent at an odd angle. Gripping {his} thigh, in a lot of pain.",
            "Says {his} back hurts and won't try to move. Talking clearly.",
            "Deep cut on the thigh, bleeding controlled with a shirt.",
            "Swollen, painful hip. Can't put weight on it. Answers every question.",
            "Burns on both forearms from hot metal. Pink, alert, scared.",
            "Both ankles swollen after landing hard. Color is good."
        ),
        Kind.FAST_BREATHING to listOf(
            "Bruising across the chest. Short, quick breaths, can only say a few words.",
            "Struggling to breathe, one side of the chest not rising well.",
            "Sitting bolt upright, leaning forward, breathing hard.",
            "Coughing, gasping, says {his} ribs hurt."
        ),
        Kind.SHOCK to listOf(
            "Pale, sweaty, holding {his} stomach. Right shin bleeding through {his} pants.",
            "Blood pooling under {his} upper arm. Skin cool and gray.",
            "Pelvis hurts, won't move. Lips pale, skin clammy.",
            "Large wound on the thigh soaking through clothes. Restless and pale."
        ),
        Kind.ALTERED to listOf(
            "Large bump on the head. Eyes open, keeps asking what happened.",
            "Mumbling, doesn't answer questions. Blood in {his} hair.",
            "Eyes closed, moans when touched. Scalp cut.",
            "Staring, doesn't squeeze your hand when asked. Bruise behind the ear."
        ),
        Kind.AIRWAY to listOf(
            "Lying face up, not moving. Head flexed forward against the seat.",
            "Not moving, chin on {his} chest. No sound.",
            "Lying in an awkward position, head tipped down. Lips dusky."
        ),
        Kind.RESCUE_BREATHS to listOf(
            "Limp and not moving. Lips blue. No chest movement.",
            "Not moving, gray color, no chest rise."
        ),
        Kind.APNEIC to listOf(
            "Not moving. Obvious severe head injury.",
            "No chest movement. Pale, cold skin, eyes fixed.",
            "Crushed under heavy debris, not moving. No breath sounds."
        )
    )

    private val whyAdult: Map<Kind, String> = mapOf(
        Kind.WALKING to "{He} walked when asked. In START that makes {him} Minor for now. Re-check later.",
        Kind.STABLE_HURT to "Can't walk, but breathing, pulse and mental status are all normal. That is Delayed, even with a painful injury.",
        Kind.FAST_BREATHING to "Breathing over 30 means the body can't keep up. That alone is Immediate. You don't need to check the pulse.",
        Kind.SHOCK to "No radial pulse or a refill over 2 seconds points to shock. That is Immediate.",
        Kind.ALTERED to "Can't follow a simple command, so the brain isn't getting what it needs. That is Immediate.",
        Kind.AIRWAY to "Opening the airway brought breathing back. Anyone who needs that is Immediate.",
        Kind.RESCUE_BREATHS to "Rescue breaths are only for children in JumpSTART.",
        Kind.APNEIC to "No breathing even after the airway is opened. In START that is Deceased (Expectant). Move on."
    )

    private val whyKid: Map<Kind, String> = mapOf(
        Kind.WALKING to "Children who walk are Minor in JumpSTART, the same as adults. Re-check later.",
        Kind.STABLE_HURT to "Rate 15 to 45, pulse present, and alert or responds to voice or pain properly. That is Delayed.",
        Kind.FAST_BREATHING to "A child's rate under 15 or over 45 is Immediate. Kids' normal rate is higher than adults', so the cutoffs differ.",
        Kind.SHOCK to "No palpable peripheral pulse in a child means Immediate. JumpSTART uses the pulse, not cap refill.",
        Kind.ALTERED to "Posturing to pain or unresponsive (P inappropriate or U on AVPU) is Immediate.",
        Kind.AIRWAY to "Opening the airway brought breathing back. That is Immediate.",
        Kind.RESCUE_BREATHS to "No breathing but a pulse: JumpSTART gives 5 rescue breaths. {He} started breathing, so {he} is Immediate.",
        Kind.APNEIC to "No breathing after airway opening, and no pulse or no response to 5 rescue breaths. That is Deceased (Expectant)."
    )
}
