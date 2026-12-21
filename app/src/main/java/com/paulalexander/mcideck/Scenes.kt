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

    private fun makePatient(scene: Scene, number: Int, tag: Tag, pick: Pick): Patient {
        val age = pickAge(scene, pick)
        val child = age in 1..8
        val kind = pickKind(tag, child, pick)
        val male = pick.chance(0.5)
        val vitals = vitalsFor(kind, child, pick)
        val he = if (male) "he" else "she"
        val his = if (male) "his" else "her"
        val him = if (male) "him" else "her"
        val look = pick.one(looks.getValue(kind))
        val left = pick.chance(0.5)
        val side = if (left) "left" else "right"
        fun words(t: String) = fill(t, he, his, him).replace("{side}", side).replace("{Side}", side.replaceFirstChar { it.uppercase() })
        val seen = pick.one(scene.positions) + ". " + words(look.text)
        val injuries = look.spots.flatMapIndexed { n, spot ->
            when {
                !spot.sided -> listOf(Injury(spot, number = n + 1))
                look.both -> listOf(Injury(spot, left = false, number = n + 1), Injury(spot, left = true, number = n + 1))
                else -> listOf(Injury(spot, left, number = n + 1))
            }
        }
        val why = if (child) whyKid.getValue(kind) else whyAdult.getValue(kind)
        val details = detailsFor(kind, age, vitals, pick).copy(
            injuryLines = look.injuries.map { words(it) },
            moulage = words(look.moulage),
            rolePlay = words(pick.one(rolePlay.getValue(kind)))
        )
        return Patient(number, male, age, seen, fill(why, he, his, him), vitals, injuries, details)
    }

    // Vital signs and history that fit the kind of patient, for printed sheets.
    private fun detailsFor(kind: Kind, age: Int, v: Vitals, pick: Pick): Details {
        val child = age <= 12
        val kidHr = if (child) 25 else 0
        val gcsVoice = if (v.avpu == Avpu.VOICE) 14 else 15
        val d = when (kind) {
            Kind.WALKING -> Details(pick.int(80, 105) + kidHr, pick.int(112, 134), pick.int(68, 86), pick.int(97, 99), 15, "Normal", 0, "", "", emptyList(), "", "")
            Kind.STABLE_HURT -> Details(pick.int(92, 115) + kidHr, pick.int(120, 148), pick.int(74, 92), pick.int(95, 99), gcsVoice, pick.one(listOf("Normal", "Warm, dry", "Flushed")), 0, "", "", emptyList(), "", "")
            Kind.FAST_BREATHING -> Details(pick.int(112, 132) + kidHr, pick.int(108, 130), pick.int(68, 84), pick.int(85, 91), gcsVoice, "Pale, sweaty", 0, "", "", emptyList(), "", "")
            Kind.SHOCK -> Details(pick.int(124, 146) + kidHr, pick.int(74, 90), pick.int(42, 58), pick.int(90, 95), pick.int(14, 15), "Pale, cool, clammy", 0, "", "", emptyList(), "", "")
            Kind.ALTERED -> Details(pick.int(58, 96) + kidHr, pick.int(142, 172), pick.int(86, 102), pick.int(93, 97), pick.int(7, 12), "Normal", 0, "", "", emptyList(), "", "")
            Kind.AIRWAY -> Details(pick.int(50, 70) + kidHr, pick.int(96, 118), pick.int(58, 74), pick.int(80, 87), pick.int(3, 6), "Dusky", 0, "", "", emptyList(), "", "")
            Kind.RESCUE_BREATHS -> Details(pick.int(60, 90), pick.int(70, 86), pick.int(40, 52), null, 3, "Gray", 0, "", "", emptyList(), "", "")
            Kind.APNEIC -> Details(if (v.pulseWhenApneic) pick.int(30, 50) else null, null, null, null, 3, "Pale, cold", 0, "", "", emptyList(), "", "")
        }
        val weight = when {
            age < 1 -> pick.int(5, 9)
            age <= 12 -> age * 3 + pick.int(6, 10)
            age <= 17 -> pick.int(40, 72)
            else -> pick.int(55, 110)
        }
        val allergies = pick.one(listOf("None known", "None known", "None known", "None known", "Peanuts", "Penicillin", "Sulfa", "Latex", "Bee stings"))
        val meds = if (age <= 17) pick.one(listOf("None", "None", "None", "Albuterol inhaler", "ADHD medication"))
        else pick.one(listOf("None", "None", "Lisinopril", "Metformin", "Albuterol inhaler", "Apixaban (blood thinner)", "Atorvastatin"))
        return d.copy(weightKg = weight, allergies = allergies, meds = meds)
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

    // What the rescuer sees, where the injuries go on the body figure, the injury list
    // for the printed sheet (one line per spot) and moulage notes for the instructor.
    // {side} is the patient's right or left, picked per patient. both = mark both sides.
    private class Look(
        val text: String,
        val spots: List<Spot> = emptyList(),
        val injuries: List<String> = emptyList(),
        val moulage: String = "No moulage needed.",
        val both: Boolean = false
    )

    private val looks: Map<Kind, List<Look>> = mapOf(
        Kind.WALKING to listOf(
            Look("Crying, holding a scraped {side} forearm.", listOf(Spot.FOREARM),
                listOf("Abrasion, {side} forearm"), "Red scrape makeup on the {side} forearm, light dirt."),
            Look("Small cut on the forehead, bleeding has slowed. Talking to friends.", listOf(Spot.HEAD),
                listOf("1 inch laceration to the forehead, oozing"), "Small cut on the forehead, trickle of blood down the face."),
            Look("Holding {his} {side} wrist. Says it hurts but {he} looks around when you call out.", listOf(Spot.HAND),
                listOf("Possible {side} wrist sprain, swelling, pulses good"), "Light bruise color on the {side} wrist."),
            Look("Nosebleed, shirt covered in blood. Calm and talking.", listOf(Spot.HEAD),
                listOf("Nosebleed, controlled with pressure"), "Blood under the nose and down the shirt front."),
            Look("Limping on a twisted {side} ankle, still bearing weight.", listOf(Spot.ANKLE),
                listOf("{Side} ankle sprain, mild swelling"), "Bruise color around the {side} ankle."),
            Look("Bruised {side} shoulder and scraped palms. Asking for {his} phone.", listOf(Spot.SHOULDER),
                listOf("Contusion, {side} shoulder; abrasions to both palms"), "Bruise on the {side} shoulder, scraped palms.")
        ),
        Kind.STABLE_HURT to listOf(
            Look("{Side} lower leg bent at an odd angle. Gripping {his} thigh, in a lot of pain.", listOf(Spot.LOWER_LEG),
                listOf("Closed fracture, {side} tib/fib, deformity, pulses present"), "Splint-ready deformity: roll a towel under the pant leg at the {side} shin."),
            Look("Says {his} back hurts and won't try to move. Talking clearly.", listOf(Spot.LOWER_BACK),
                listOf("Low back pain after the fall, moves all limbs"), "None. Role player holds still and guards the back."),
            Look("Deep cut on the {side} thigh, bleeding controlled with a shirt.", listOf(Spot.THIGH),
                listOf("4 inch laceration, {side} thigh, bleeding controlled"), "Gash on the {side} thigh, blood-soaked cloth tied over it."),
            Look("Swollen, painful {side} hip. Can't put weight on it. Answers every question.", listOf(Spot.HIP),
                listOf("Possible {side} hip fracture, leg shortened and rotated"), "Turn the {side} foot outward. Bruise color on the hip."),
            Look("Burns on both forearms from hot metal. Pink, alert, scared.", listOf(Spot.FOREARM),
                listOf("Partial thickness burns, both forearms"), "Red and blistered burn makeup on both forearms.", both = true),
            Look("Both ankles swollen after landing hard. Color is good.", listOf(Spot.ANKLE),
                listOf("Possible fractures, both ankles"), "Bruise color on both ankles.", both = true)
        ),
        Kind.FAST_BREATHING to listOf(
            Look("Bruising across the chest. Short, quick breaths, can only say a few words.", listOf(Spot.CHEST),
                listOf("Chest wall contusion, possible rib fractures"), "Purple bruise band across the chest."),
            Look("Struggling to breathe, {side} side of the chest not rising well.", listOf(Spot.CHEST_SIDE),
                listOf("Possible pneumothorax, {side} chest, decreased rise"), "Bruise on the {side} chest. Role player splints that side."),
            Look("Sitting bolt upright, leaning forward, breathing hard. Bruise on the upper back.", listOf(Spot.UPPER_BACK),
                listOf("Upper back contusion, respiratory distress"), "Bruise between the shoulder blades. Tripod position."),
            Look("Coughing, gasping, says {his} {side} ribs hurt.", listOf(Spot.CHEST_SIDE),
                listOf("Possible rib fractures, {side} side"), "Bruise over the {side} lower ribs.")
        ),
        Kind.SHOCK to listOf(
            Look("Pale, sweaty, holding {his} stomach. {Side} shin bleeding through {his} pants.", listOf(Spot.ABDOMEN, Spot.LOWER_LEG),
                listOf("Seatbelt bruising across the lower abdomen, guarding", "Open fracture, {side} tib/fib, bleeding controlled with pressure"),
                "Purple bruise band low on the belly. Exposed bone and blood on the {side} shin. Pale makeup, spray sweat."),
            Look("Blood pooling under {his} {side} upper arm. Skin cool and gray.", listOf(Spot.UPPER_ARM),
                listOf("Arterial bleeding, {side} upper arm"), "Deep wound on the {side} upper arm, pool of blood underneath. Gray makeup."),
            Look("Pelvis hurts, won't move. Lips pale, skin clammy.", listOf(Spot.PELVIS),
                listOf("Possible unstable pelvis"), "Bruising over the hips. Pale lips, spray sweat."),
            Look("Large wound on the {side} thigh soaking through clothes. Restless and pale.", listOf(Spot.THIGH),
                listOf("Large laceration, {side} thigh, uncontrolled bleeding"), "Deep gash on the {side} thigh, clothes soaked in blood. Pale makeup.")
        ),
        Kind.ALTERED to listOf(
            Look("Large bump on the forehead. Eyes open, keeps asking what happened.", listOf(Spot.HEAD),
                listOf("Hematoma to the forehead, repetitive questioning"), "Raised bruise on the forehead."),
            Look("Mumbling, doesn't answer questions. Blood in {his} hair.", listOf(Spot.HEAD_BACK),
                listOf("Scalp laceration, back of the head"), "Blood in the hair at the back of the head."),
            Look("Eyes closed, moans when touched. Cut on the forehead.", listOf(Spot.HEAD),
                listOf("Forehead laceration, decreased responsiveness"), "Cut on the forehead with dried blood."),
            Look("Staring, doesn't squeeze your hand when asked. Bruising on the back of the head.", listOf(Spot.HEAD_BACK),
                listOf("Contusion, back of the head, does not follow commands"), "Bruise color behind the ears.")
        ),
        Kind.AIRWAY to listOf(
            Look("Lying face up, not moving. Head flexed forward against the seat.",
                moulage = "Blue-gray lips. Role player breathes only after the airway is opened."),
            Look("Not moving, chin on {his} chest. No sound. Bruise on the forehead.", listOf(Spot.HEAD),
                listOf("Forehead contusion, airway obstructed by position"), "Bruise on the forehead, dusky lips."),
            Look("Lying in an awkward position, head tipped down. Lips dusky.",
                moulage = "Dusky lip color. Role player breathes only after the airway is opened.")
        ),
        Kind.RESCUE_BREATHS to listOf(
            Look("Limp and not moving. Lips blue. No chest movement.",
                moulage = "Blue lips. Use a child manikin if you have one."),
            Look("Not moving, gray color, no chest rise. Bruising across the chest.", listOf(Spot.CHEST),
                listOf("Chest contusion"), "Bruise across the chest, gray makeup. Use a child manikin if you have one.")
        ),
        Kind.APNEIC to listOf(
            Look("Not moving. Obvious severe head injury.", listOf(Spot.HEAD),
                listOf("Severe head injury, not compatible with life"), "Heavy head wound makeup. A manikin works well."),
            Look("No chest movement. Pale, cold skin, eyes fixed.",
                moulage = "Pale makeup. A manikin works well."),
            Look("Crushed under heavy debris, not moving. No breath sounds.", listOf(Spot.CHEST, Spot.ABDOMEN),
                listOf("Crush injury, chest", "Crush injury, abdomen"), "Lay debris props over the chest. A manikin works well.")
        )
    )

    // What the role player says and does.
    private val rolePlay: Map<Kind, List<String>> = mapOf(
        Kind.WALKING to listOf(
            "\"Am I in trouble? Can I call my mom?\" Walks when asked. Follows every instruction.",
            "\"It stings!\" Upset but walks to the collection point when told.",
            "Wants to help others. Walks fine. Keeps asking where to go."
        ),
        Kind.STABLE_HURT to listOf(
            "\"I can't get up, it hurts too much.\" Answers every question, squeezes hands on command.",
            "Scared and crying. Will not try to stand. Calm down when someone stays with you.",
            "\"Please don't move me.\" Talks clearly, knows where you are."
        ),
        Kind.FAST_BREATHING to listOf(
            "Speak only 2 or 3 words at a time. Breathe fast. Grab your ribs when you breathe in.",
            "\"Can't... breathe.\" Sit up, lean forward, look scared."
        ),
        Kind.SHOCK to listOf(
            "\"My stomach really hurts.\" Anxious, answers questions. Gets quieter if not treated in 10 min.",
            "Restless and thirsty. \"I feel cold.\" Slow to answer after 5 min.",
            "\"Am I going to die?\" Pale, keeps trying to sit up, then feels dizzy."
        ),
        Kind.ALTERED to listOf(
            "Ask \"What happened?\" over and over. Don't follow commands. Don't squeeze hands.",
            "Mumble words that don't make sense. Pull away from pain, don't open your eyes to voice."
        ),
        Kind.AIRWAY to listOf(
            "Unresponsive. Hold your breath until the airway is opened, then breathe slowly with a snoring sound."
        ),
        Kind.RESCUE_BREATHS to listOf(
            "Child manikin, or a role player who stays limp. Begins breathing after the 5 rescue breaths."
        ),
        Kind.APNEIC to listOf(
            "Manikin, or a role player who stays completely still and does not breathe when the airway is opened."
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
