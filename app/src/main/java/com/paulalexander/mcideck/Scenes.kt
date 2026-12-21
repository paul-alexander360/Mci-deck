package com.paulalexander.mcideck

import kotlin.math.roundToInt
import kotlin.random.Random

// Incident scenes and the patient generator. Pure Kotlin, no Android.

// Where a patient is found. WALKED places (sitting on the curb) only go to patients
// who can walk; TRAPPED places (pinned under a beam) only to patients who can't, and
// crush injuries always get one. DOWN places (lying in the street) fit anyone.
enum class Where { WALKED, DOWN, TRAPPED }
data class Pos(val text: String, val where: Where)
private fun w(text: String) = Pos(text, Where.WALKED)
private fun d(text: String) = Pos(text, Where.DOWN)
private fun t(text: String) = Pos(text, Where.TRAPPED)

// Something the user can add to a scene, like a fire after a car hits a restaurant.
data class SceneOption(
    val label: String,               // shown as a toggle under the scene: "Fire"
    val mechanisms: Set<Mechanism>,  // added to the scene's mechanisms when it's on
    val arrival: String,             // added to the "on arrival" text
    val positions: List<Pos> = emptyList()  // extra places patients can be found
)

data class Scene(
    val id: String,
    val name: String,
    val hint: String,
    val place: String,
    val dispatch: String,
    val arrival: String,
    val resources: String,
    val mix: Map<Tag, Double>,       // how many of each tag to expect
    val positions: List<Pos>,
    val mechanisms: Set<Mechanism>,  // main mechanisms: any injury they cause can happen here
    val options: List<SceneOption> = emptyList(),
    // Side mechanisms, like falls while fleeing a shooting: only used for minor injuries
    // and extra findings, never for the injury that decides the tag.
    val sideMechanisms: Set<Mechanism> = emptySet()
) {
    // This scene with some of its options turned on. The name says which.
    fun with(on: Collection<SceneOption>): Scene {
        val chosen = options.filter { it in on }
        if (chosen.isEmpty()) return this
        return copy(
            id = id + chosen.joinToString("") { "-" + it.label.lowercase().replace(' ', '-') },
            name = name + " + " + chosen.joinToString(" + ") { it.label.lowercase() },
            arrival = arrival + " " + chosen.joinToString(" ") { it.arrival },
            mechanisms = mechanisms + chosen.flatMap { it.mechanisms },
            positions = positions + chosen.flatMap { it.positions },
            sideMechanisms = sideMechanisms - chosen.flatMap { it.mechanisms }.toSet(),
            options = emptyList()
        )
    }
}

private val FALL = Mechanism.FALL
private val VEH = Mechanism.VEHICLE
private val STRUCK = Mechanism.BLUNT
private val CRUSH = Mechanism.CRUSH
private val PEN = Mechanism.PENETRATING
private val FIRE = Mechanism.BURN
private val BLAST = Mechanism.BLAST
private val CHEM = Mechanism.CHEMICAL
private val GUN = Mechanism.GUNSHOT

object Scenes {
    val multiVehicle = Scene(
        id = "crash",
        name = "Multi-vehicle crash",
        hint = "Passenger van and several cars",
        place = "I-40 eastbound at mile 212",
        dispatch = "Chain-reaction crash in fog. A 15-passenger church van and at least five cars involved. Callers report people trapped.",
        arrival = "Van on its roof in the median. Five cars tangled across both lanes. Several people walking between the cars. Traffic stopped behind the crash. No fire.",
        resources = "You are first in. Fire has an engine and a rescue 6 min out. 3 more ambulances 15 min out. Trauma center 30 min by ground, helicopter on standby.",
        mix = mapOf(Tag.MINOR to 0.38, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.25, Tag.DECEASED to 0.07),
        positions = listOf(
            t("Still belted in the overturned van"), w("Sitting on the guardrail"), w("Walking between the cars"), t("Behind the wheel of a crushed sedan"),
            d("Lying on the pavement between two cars"), d("In the back seat of a pickup"), d("Lying on the shoulder"),
            d("Lying in the median grass"), t("Trapped in the van's third row")
        ),
        mechanisms = setOf(VEH, STRUCK, CRUSH, PEN)
    )

    val tourBus = Scene(
        id = "bus",
        name = "Tour bus crash",
        hint = "Passengers thrown and trapped",
        place = "Hwy 9 at Mill Creek",
        dispatch = "Tour bus vs. guardrail, bus on its side in the ditch. Caller reports \"lots of people hurt.\" Fire en route.",
        arrival = "Bus on passenger side. Driver out and walking. Passengers exiting through the roof hatch. Several still inside. No fire, no fuel leak.",
        resources = "You and your partner are first in. 3 more ambulances 12 min out. Trauma center 35 min by ground.",
        mix = mapOf(Tag.MINOR to 0.38, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.26, Tag.DECEASED to 0.06),
        positions = listOf(
            d("Sitting in the aisle near row 6"), d("Lying against the windows on the low side"),
            t("Wedged between two seats"), d("Lying in the ditch beside the bus"),
            w("Sitting on the grass by the roof hatch"), d("Near the rear emergency door"),
            t("Pinned under a seat back"), w("Leaning against the front wheel")
        ),
        mechanisms = setOf(VEH, STRUCK, CRUSH, PEN)
    )

    val restaurant = Scene(
        id = "restaurant",
        name = "Car into restaurant",
        hint = "Diners struck, glass and debris",
        place = "Rosa's Diner, 118 Main St",
        dispatch = "SUV drove through the front window of a busy diner at lunch. Multiple people struck, some under the vehicle.",
        arrival = "SUV fully inside the dining room. Tables and the front wall knocked in. Broken glass everywhere. Diners helping each other out the side door.",
        resources = "You are first in. Engine 4 min out. 3 more ambulances 10 min out. Trauma center 20 min.",
        mix = mapOf(Tag.MINOR to 0.42, Tag.DELAYED to 0.28, Tag.IMMEDIATE to 0.23, Tag.DECEASED to 0.07),
        positions = listOf(
            t("Pinned under the SUV's front bumper"), d("Lying among broken tables"), w("Sitting on the curb outside"),
            d("In the booth by the window"), d("Behind the counter"), d("Lying in the broken glass by the door"),
            d("Still in the driver's seat"), w("Sitting in the parking lot"), t("Trapped between the SUV and the wall")
        ),
        mechanisms = setOf(VEH, STRUCK, CRUSH, PEN),
        sideMechanisms = setOf(FALL),
        options = listOf(SceneOption("Fire", setOf(FIRE), "Smoke coming from under the SUV's hood and the kitchen. Fire spreading along the front wall.",
            listOf(d("Carried out of the smoky kitchen by fire"))))
    )

    val pedestrians = Scene(
        id = "pedestrian",
        name = "Car into pedestrian crowd",
        hint = "People struck on the street",
        place = "Downtown farmers market, 5th and Elm",
        dispatch = "Car drove into a crowd at the Saturday farmers market. Many people struck. Driver still in the car.",
        arrival = "Car stopped against a tent pole halfway down the block. People lying along its path. Vendors and shoppers giving first aid. Police securing the driver.",
        resources = "You are first in. Police on scene. Engine and 4 ambulances 8 min out. Trauma center 15 min.",
        mix = mapOf(Tag.MINOR to 0.36, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.25, Tag.DECEASED to 0.09),
        positions = listOf(
            d("Lying in the street"), t("Under the front of the car"), d("Against a vendor table"),
            w("Sitting on the curb"), d("Lying under a collapsed tent"), d("On the sidewalk by the produce stand"),
            d("Thrown onto a parked car's hood"), w("Sitting against a light pole")
        ),
        mechanisms = setOf(STRUCK, FALL, CRUSH)
    )

    val shooting = Scene(
        id = "shooting",
        name = "Mass shooting",
        hint = "Gunshot wounds, crowd fled",
        place = "Riverside Mall food court",
        dispatch = "Active shooter at the mall food court. Police report the shooter is down. Multiple victims. Staging cleared to enter with police escort.",
        arrival = "Police have the food court secured. Victims on the floor and in the hallways. People hurt in the rush to get out. Some hiding in stores.",
        resources = "You are with the first rescue task force. More teams staging. 6 ambulances at staging. Two trauma centers 15 and 25 min.",
        mix = mapOf(Tag.MINOR to 0.34, Tag.DELAYED to 0.26, Tag.IMMEDIATE to 0.28, Tag.DECEASED to 0.12),
        positions = listOf(
            d("Under a food court table"), d("Lying by the escalator"), d("In the hallway to the restrooms"),
            w("Hiding in a store's back room"), w("Walked out to the parking lot"), d("Sitting against a pillar"), d("Lying near the main entrance"),
            d("Behind the pretzel counter"), d("Fell on the stairs while running")
        ),
        mechanisms = setOf(GUN),
        sideMechanisms = setOf(FALL)   // hurt in the rush to get out
    )

    val stadium = Scene(
        id = "stadium",
        name = "Stadium seats collapse",
        hint = "Falls, fractures, crowd",
        place = "County fairgrounds arena",
        dispatch = "Section of grandstand bleachers collapsed during an evening concert. Crowd of about 600.",
        arrival = "Middle section folded down, roughly 15 feet. People climbing out of the frame. Crowd moving onto the arena floor. Lights still on.",
        resources = "You are first in. Event security on scene. 3 ambulances and an engine 8 min out. Trauma center 25 min.",
        mix = mapOf(Tag.MINOR to 0.40, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.24, Tag.DECEASED to 0.06),
        positions = listOf(
            d("At the base of the collapsed section"), d("Lying across two bleacher boards"),
            t("Under the frame near the stairs"), w("Sitting in the arena dirt"),
            w("On the grass behind the bleachers"), t("Tangled in the railing"),
            w("Near the concession stand"), d("Lying by the stage barrier")
        ),
        mechanisms = setOf(FALL, STRUCK, CRUSH)
    )

    val buildingCollapse = Scene(
        id = "collapse",
        name = "Building collapse",
        hint = "Crush, dust, trapped patients",
        place = "400 block of Commerce St",
        dispatch = "Partial collapse of a three-story office building during work hours. Multiple callers, people trapped.",
        arrival = "East wall and part of the second floor are down. Heavy dust. Workers walking out the front. Fire has the gas shut off.",
        resources = "You are the second unit in. Fire has two engines and a truck on scene. 4 ambulances 10 min out. Trauma center 20 min.",
        mix = mapOf(Tag.MINOR to 0.34, Tag.DELAYED to 0.30, Tag.IMMEDIATE to 0.26, Tag.DECEASED to 0.10),
        positions = listOf(
            d("Under a desk near the collapsed wall"), d("Partly covered by ceiling tiles"),
            w("Sitting in the stairwell"), d("Lying in the parking lot by the front door"),
            d("In a hallway full of dust"), d("Beside a fallen bookshelf"),
            t("Pinned under a beam"), w("Sitting on the front steps"), t("Trapped under a slab of the second floor")
        ),
        mechanisms = setOf(FALL, STRUCK, CRUSH, PEN)
    )

    val officeChemical = Scene(
        id = "chem-office",
        name = "Chemical release, office building",
        hint = "Fumes spread through the floors",
        place = "Parkview Tower, 900 Park Ave",
        dispatch = "Strong chemical smell in a six-story office building after a cleaning crew mixed products in the HVAC room. Workers coughing and passing out.",
        arrival = "Building evacuated to the parking lot. Hazmat has set a decon line. Some workers carried out by fire. People coughing and rubbing their eyes.",
        resources = "You are at the triage area past decon. Hazmat and two engines on scene. 4 ambulances 10 min out. Hospital 15 min, poison control notified.",
        mix = mapOf(Tag.MINOR to 0.48, Tag.DELAYED to 0.26, Tag.IMMEDIATE to 0.21, Tag.DECEASED to 0.05),
        positions = listOf(
            w("Sitting at the end of the decon line"), d("Lying on the grass by the parking lot"),
            d("Carried out of the fourth floor by fire"), w("Leaning on a car"),
            d("In the stairwell by the exit"), w("Sitting on the curb with eyes closed"),
            d("Lying by the front doors"), w("Sitting upwind with coworkers")
        ),
        mechanisms = setOf(CHEM),
        sideMechanisms = setOf(FALL)   // slips and falls while evacuating
    )

    val houseChemical = Scene(
        id = "chem-house",
        name = "Chemical release, house",
        hint = "Fumes inside a home",
        place = "2147 Willow Ln",
        dispatch = "Family gathering at a house. Someone mixed pool chemicals in the garage. Several people sick, some down in the house.",
        arrival = "Strong chlorine smell from the open garage. Family and neighbors in the front yard. Fire bringing people out of the house.",
        resources = "You are first in. Engine on scene, hazmat 15 min out. 2 more ambulances 12 min out. Hospital 20 min.",
        mix = mapOf(Tag.MINOR to 0.50, Tag.DELAYED to 0.27, Tag.IMMEDIATE to 0.19, Tag.DECEASED to 0.04),
        positions = listOf(
            d("Lying on the front lawn"), w("Sitting on the porch steps"), d("Carried out of the garage by fire"),
            w("Sitting in a lawn chair across the street"), d("Lying in the hallway by the garage door"), w("Leaning on the mailbox"),
            d("In the backyard by the pool"), w("Sitting in the driveway")
        ),
        mechanisms = setOf(CHEM),
        sideMechanisms = setOf(FALL)
    )

    val industrial = Scene(
        id = "industrial",
        name = "Industrial accident",
        hint = "Pick chemical, fire and collapse",
        place = "Riverside Manufacturing, 2200 Industrial Pkwy",
        dispatch = "Accident at a manufacturing plant during shift change. Multiple workers hurt.",
        arrival = "Plant manager meets you at the gate. Workers gathered in the lot, some hurt by machinery and falls.",
        resources = "You are first in. Two engines on scene. 4 ambulances 10 min out. Trauma center 30 min, burn center 40 min.",
        mix = mapOf(Tag.MINOR to 0.40, Tag.DELAYED to 0.28, Tag.IMMEDIATE to 0.24, Tag.DECEASED to 0.08),
        positions = listOf(
            d("Lying by the loading dock"), w("Sitting on the curb by the gate"),
            d("Next to a press machine"), d("On the catwalk stairs"),
            w("Leaning against a truck in the lot"), d("Lying on the shop floor"),
            w("Sitting by the guard shack"), d("By the emergency shower")
        ),
        mechanisms = setOf(STRUCK, FALL, PEN),
        options = listOf(
            SceneOption("Chemical release", setOf(CHEM), "A chemical tank ruptured. Hazmat has a decon line set upwind, and some workers are soaked.",
                listOf(w("Sitting at the end of the decon line"))),
            SceneOption("Fire", setOf(FIRE, BLAST), "An explosion started a fire in the mixing building. Fire is knocking it down.",
                listOf(d("Brought out of the mixing building by fire"))),
            SceneOption("Collapse", setOf(CRUSH), "Part of the warehouse roof and racking came down. Some workers are trapped.",
                listOf(t("Pinned under fallen racking"), t("Trapped under a section of roof")))
        )
    )

    val houseFire = Scene(
        id = "housefire",
        name = "House fire",
        hint = "Burns, smoke, jumpers",
        place = "Two-story home, 31 Oak Ct",
        dispatch = "House fire with people trapped. Large family gathering, callers say people jumped from upstairs windows.",
        arrival = "Fire through the roof on the left side. Fire crews pulling people from the front door. Several people in the yard, two who jumped from the second floor.",
        resources = "You are the first ambulance. Two engines and a truck working the fire. 3 more ambulances 12 min out. Burn center 40 min, trauma center 25 min.",
        mix = mapOf(Tag.MINOR to 0.40, Tag.DELAYED to 0.28, Tag.IMMEDIATE to 0.24, Tag.DECEASED to 0.08),
        positions = listOf(
            d("Lying under a second-floor window"), d("Carried out the front door by fire"), w("Sitting on the neighbor's porch"),
            d("Lying on the front lawn"), w("In the back of a police car"), w("Sitting on the curb"),
            d("Lying by the garage"), d("Found in the upstairs hallway by fire")
        ),
        mechanisms = setOf(FIRE, FALL),   // burns, smoke, and people who jumped
        sideMechanisms = setOf(STRUCK)
    )

    val all = listOf(
        multiVehicle, tourBus, restaurant, pedestrians, shooting, stadium,
        buildingCollapse, officeChemical, houseChemical, industrial, houseFire
    )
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
    // With side = true, also the ones from the scene's side mechanisms.
    fun injuriesFor(scene: Scene, side: Boolean = false): List<InjuryDef> {
        val m = if (side) scene.mechanisms + scene.sideMechanisms else scene.mechanisms
        return InjuryLibrary.all.filter { d -> d.mechanisms.any { it in m } }
    }

    // Picks a mechanism first, then an injury it causes, so a scene with fire and falls
    // gets about as many burn patients as fall patients.
    private fun byMechanism(cands: List<InjuryDef>, scene: Scene, pick: Pick): InjuryDef {
        val ms = scene.mechanisms.sortedBy { it.ordinal }.filter { m -> cands.any { m in it.mechanisms } }
        if (ms.isEmpty()) return pick.one(cands)
        val m = pick.one(ms)
        return pick.one(cands.filter { m in it.mechanisms })
    }

    private fun pickInjuries(scene: Scene, tag: Tag, pick: Pick): List<Hurt> {
        val lib = injuriesFor(scene)
        val wide = injuriesFor(scene, side = true)
        val first: Hurt = when (tag) {
            // Green: usually a minor injury from the scene's main mechanisms, sometimes a side one.
            Tag.MINOR -> {
                val main = lib.filter { !it.major }
                val def = if (main.isNotEmpty() && pick.chance(0.65)) byMechanism(main, scene, pick) else pick.one(wide.filter { !it.major })
                Hurt(def, pick.chance(0.5), emptySet())
            }
            Tag.DELAYED -> Hurt(byMechanism(lib.filter { Effect.WALKING in it.can && it.always.all { e -> e == Effect.WALKING } }, scene, pick),
                pick.chance(0.5), setOf(Effect.WALKING))
            Tag.IMMEDIATE -> {
                val crit = pick.one(listOf(Effect.BREATHING, Effect.PERFUSION, Effect.PERFUSION, Effect.MENTAL, Effect.AIRWAY))
                val red = setOf(Effect.WALKING, Effect.BREATHING, Effect.PERFUSION, Effect.MENTAL, crit)
                val def = byMechanism(lib.filter { crit in it.can && red.containsAll(it.always) }, scene, pick)
                Hurt(def, pick.chance(0.5), def.always + crit)
            }
            Tag.DECEASED -> Hurt(byMechanism(lib.filter { Effect.DEATH in it.can }, scene, pick), pick.chance(0.5), setOf(Effect.DEATH))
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
            val pool = wide.filter { d ->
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

    // Where the patient is found, matched to the patient: walkers can be anywhere but
    // trapped, non-walkers never somewhere they'd have had to walk to, and a crush
    // injury always means trapped.
    private fun position(scene: Scene, tag: Tag, hurts: List<Hurt>, pick: Pick): String {
        val ok: Set<Where> = when {
            tag == Tag.MINOR -> setOf(Where.WALKED, Where.DOWN)
            hurts.any { it.def.type == "Crush" } -> setOf(Where.TRAPPED)
            else -> setOf(Where.DOWN, Where.TRAPPED)
        }
        val fits = scene.positions.filter { it.where in ok }
        return pick.one(fits.ifEmpty { scene.positions.filter { it.where == Where.DOWN } }).text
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
            append(position(scene, tag, hurts, pick)).append(". ")
            append(hurts.joinToString(" ") { words(it.def.seen, it.left) })
            cue(tag, fx, pick)?.let { append(" ").append(fill(it, he, his, him)) }
        }
        val injuries = hurts.mapIndexed { i, h -> Injury(h.def.spot, h.left, number = i + 1, mark = markFor(h.def.type)) }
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
