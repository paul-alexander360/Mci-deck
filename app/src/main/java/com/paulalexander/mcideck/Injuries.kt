package com.paulalexander.mcideck

// The injury library. Pure Kotlin, no Android.
//
// Each entry is one injury type at one severity in one place on the body, with the
// START criteria it is ABLE to affect. The generator picks injuries and decides which
// of those effects actually happen, then START grades the result.
//
// To add an injury: add a line to the list below. Text can use {side}/{Side} (the
// patient's right or left) and {he}/{his}/{him}/{He}/{His}.

enum class Effect(val label: String) {
    WALKING("can't walk"),
    BREATHING("breathing over 30"),
    PERFUSION("shock: no radial pulse or slow refill"),
    MENTAL("can't follow commands"),
    AIRWAY("not breathing until the airway is opened"),
    DEATH("not breathing even with the airway open")
}

// How an injury happens. Each injury lists the mechanisms that can cause it, each scene
// lists the mechanisms present there, and the generator only uses injuries that share
// at least one with the scene. (Paul: no airway burns at a grandstand collapse.)
enum class Mechanism(val label: String) {
    FALL("Fall"),
    VEHICLE("Vehicle crash"),
    BLUNT("Struck by object"),
    CRUSH("Crush or entrapment"),
    PENETRATING("Penetrating"),
    BURN("Fire or heat"),
    BLAST("Blast"),
    CHEMICAL("Chemical"),
    GUNSHOT("Gunshot")
}

data class InjuryDef(
    val type: String,          // Fracture, Laceration, Burn ...
    val major: Boolean,
    val spot: Spot,            // where it goes on the body figure
    val can: Set<Effect>,      // START criteria this injury can affect. Minor injuries affect none.
    val always: Set<Effect>,   // the ones it always affects when present (part of can)
    val name: String,          // for the injury list: "open {side} tib/fib fracture"
    val seen: String,          // what the rescuer sees
    val moulage: String,
    val mechanisms: Set<Mechanism> // what can cause it
)

private val F = Mechanism.FALL
private val V = Mechanism.VEHICLE
private val S = Mechanism.BLUNT
private val C = Mechanism.CRUSH
private val PEN = Mechanism.PENETRATING
private val FIRE = Mechanism.BURN
private val BL = Mechanism.BLAST
private val CHEM = Mechanism.CHEMICAL
private val GUN = Mechanism.GUNSHOT

// Usual mechanisms for each injury type. An entry can override with mech = setOf(...).
private val typeMechanisms: Map<String, Set<Mechanism>> = mapOf(
    "Fracture" to setOf(F, V, S, C, BL),
    "Laceration" to setOf(F, V, S, PEN, BL),
    "Burn" to setOf(FIRE, BL),
    "Chemical burn" to setOf(CHEM),
    "Smoke inhalation" to setOf(FIRE),
    "Toxic exposure" to setOf(CHEM),
    "Gunshot wound" to setOf(GUN),
    "Contusion" to setOf(F, V, S, C, BL),
    "Head injury" to setOf(F, V, S, C, BL),
    "Penetrating" to setOf(PEN, BL),
    "Impaled object" to setOf(V, PEN, BL),
    "Crush" to setOf(C),
    "Amputation" to setOf(V, C, BL),
    "Sprain" to setOf(F, V, S),
    "Dislocation" to setOf(F, V, S),
    "Evisceration" to setOf(V, PEN, BL)
)

private fun mechs(type: String, mech: Set<Mechanism>?) =
    mech ?: typeMechanisms[type] ?: error("No mechanisms for injury type $type")

private fun minor(type: String, spot: Spot, name: String, seen: String, moulage: String, mech: Set<Mechanism>? = null) =
    InjuryDef(type, false, spot, emptySet(), emptySet(), name, seen, moulage, mechs(type, mech))

// Major injury. Lower-body majors always stop walking. Add more "always" with always = setOf(...).
private fun major(type: String, spot: Spot, can: Set<Effect>, name: String, seen: String, moulage: String,
                  always: Set<Effect> = emptySet(), mech: Set<Mechanism>? = null) =
    InjuryDef(type, true, spot, can, always + (if (Effect.WALKING in can) setOf(Effect.WALKING) else emptySet()),
        name, seen, moulage, mechs(type, mech))

// The mark each injury type gets on the body figure.
fun markFor(type: String): Mark = when (type) {
    "Burn", "Smoke inhalation" -> Mark.BURN
    "Chemical burn", "Toxic exposure" -> Mark.CHEMICAL
    "Penetrating", "Impaled object", "Gunshot wound" -> Mark.PENETRATING
    else -> Mark.BLUNT   // fractures, lacerations, crush, contusions, sprains, amputations ...
}

object InjuryLibrary {
    private val W = Effect.WALKING
    private val B = Effect.BREATHING
    private val P = Effect.PERFUSION
    private val M = Effect.MENTAL
    private val A = Effect.AIRWAY
    private val D = Effect.DEATH

    val all: List<InjuryDef> = listOf(
        // ----- Fractures -----
        minor("Fracture", Spot.HAND, "{side} wrist fracture", "{Side} wrist swollen and tender, holding it still.", "Bruise and swelling on the {side} wrist."),
        minor("Fracture", Spot.SHOULDER, "{side} collarbone fracture", "Holding {his} {side} arm against {his} chest.", "Bruise over the {side} collarbone."),
        minor("Fracture", Spot.FOREARM, "{side} forearm fracture", "{Side} forearm slightly bent, guarding it.", "Bruise and mild bend on the {side} forearm."),
        minor("Fracture", Spot.HAND, "broken fingers, {side} hand", "Swollen, crooked fingers on the {side} hand.", "Crooked fingers taped together, bruise color."),
        major("Fracture", Spot.LOWER_LEG, setOf(W, P), "open {side} tib/fib fracture", "Bone showing through the {side} shin.", "Exposed bone and blood on the {side} shin."),
        major("Fracture", Spot.LOWER_LEG, setOf(W), "closed {side} tib/fib fracture", "{Side} lower leg bent at an odd angle.", "Towel rolled under the pant leg at the {side} shin for deformity."),
        major("Fracture", Spot.THIGH, setOf(W, P), "{side} femur fracture", "{Side} thigh swollen, leg short and turned out.", "Swollen thigh, turn the {side} foot outward."),
        major("Fracture", Spot.PELVIS, setOf(W, P), "pelvic fracture", "Pain in the pelvis, won't let you touch {his} hips.", "Bruising over both hips."),
        major("Fracture", Spot.HIP, setOf(W), "{side} hip fracture", "{Side} leg shortened and rotated, hip pain.", "Turn the {side} foot outward."),
        major("Fracture", Spot.ANKLE, setOf(W), "{side} ankle fracture", "{Side} ankle swollen and deformed.", "Bruise and swelling at the {side} ankle."),
        major("Fracture", Spot.CHEST_SIDE, setOf(B), "{side} rib fractures", "Holding {his} {side} ribs, pain with every breath.", "Bruise over the {side} lower ribs."),
        major("Fracture", Spot.CHEST, setOf(B), "flail chest", "Part of the chest moves the wrong way with each breath.", "Bruise across the chest. Role player splints the chest.", always = setOf(B)),
        major("Fracture", Spot.LOWER_BACK, setOf(W), "possible spine fracture", "Low back pain, won't move {his} legs much.", "None. Role player keeps still."),
        major("Fracture", Spot.HEAD, setOf(M, A, D), "skull fracture", "Soft, sunken area on the forehead.", "Sunken-area makeup on the forehead, blood from the nose.", always = setOf(M)),

        // ----- Lacerations -----
        minor("Laceration", Spot.HEAD, "forehead laceration", "Cut on the forehead, oozing.", "Small cut on the forehead, trickle of blood."),
        minor("Laceration", Spot.FOREARM, "{side} forearm laceration", "Cut on the {side} forearm, bleeding slowly.", "Cut on the {side} forearm, light blood."),
        minor("Laceration", Spot.HAND, "{side} palm laceration", "Cut across the {side} palm.", "Cut on the {side} palm."),
        minor("Laceration", Spot.LOWER_LEG, "{side} shin laceration", "Cut on the {side} shin through torn pants.", "Cut on the {side} shin, torn pant leg."),
        minor("Laceration", Spot.HEAD_BACK, "scalp laceration", "Blood in {his} hair at the back of the head.", "Blood in the hair at the back of the head."),
        major("Laceration", Spot.THIGH, setOf(P), "deep {side} thigh laceration", "Deep cut on the {side} thigh, pants soaked with blood.", "Gash on the {side} thigh, blood-soaked pants."),
        major("Laceration", Spot.UPPER_ARM, setOf(P), "arterial bleed, {side} upper arm", "Blood pooling under {his} {side} arm.", "Deep wound on the {side} upper arm, pool of blood underneath.", always = setOf(P)),
        major("Laceration", Spot.FOREARM, setOf(P), "deep {side} forearm laceration", "Deep cut on the {side} forearm, spurting.", "Deep gash on the {side} forearm.", always = setOf(P)),

        // ----- Burns -----
        minor("Burn", Spot.FOREARM, "{side} forearm burn", "Red, blistered skin on the {side} forearm.", "Red and blistered makeup on the {side} forearm."),
        minor("Burn", Spot.HAND, "{side} hand burn", "Burned, blistered {side} hand.", "Blisters on the {side} hand."),
        major("Burn", Spot.CHEST, setOf(B), "burns to the chest and arms", "Red, blistered skin across the chest and arms.", "Burn makeup across the chest and arms."),
        major("Burn", Spot.HEAD, setOf(B, A), "face and airway burns", "Burned face, singed nose hairs, soot in the mouth.", "Soot around the nose and mouth, red face."),
        major("Burn", Spot.THIGH, setOf(W), "{side} leg burns", "Burned skin down the {side} leg.", "Burn makeup on the {side} thigh and shin."),

        // ----- Chemical burns -----
        minor("Chemical burn", Spot.HAND, "chemical burn, {side} hand", "Red, peeling skin on the {side} hand, says it stings.", "Red, shiny makeup on the {side} hand. Wet the sleeve."),
        minor("Chemical burn", Spot.FOREARM, "chemical splash, {side} forearm", "Red patch on the {side} forearm where something splashed.", "Red patch on the {side} forearm, wet sleeve."),
        minor("Chemical burn", Spot.HEAD, "chemical splash to the face", "Red face, rubbing {his} eyes, can still see.", "Red makeup around the eyes, wet face."),
        major("Chemical burn", Spot.HEAD, setOf(W), "chemical burns to the eyes", "Eyes swollen shut, can't see to walk.", "Red, swollen eye makeup. Role player keeps eyes closed."),
        major("Chemical burn", Spot.THIGH, setOf(W), "chemical burns, {side} leg", "Clothes soaked, skin red and blistering down the {side} leg.", "Wet pant leg, red blistered makeup on the {side} thigh."),

        // ----- Toxic exposure (breathing or absorbing a chemical) -----
        minor("Toxic exposure", Spot.HEAD, "mild fume exposure", "Coughing, watery eyes, headache. Walked out on {his} own.", "Red, watery eye makeup. Role player coughs now and then."),
        major("Toxic exposure", Spot.CHEST, setOf(B, A), "chemical inhalation injury", "Clothes wet with chemical, strong smell on {him}.", "Wet shirt with a strong smell (a little vinegar works).", always = setOf(B)),
        major("Toxic exposure", Spot.HEAD, setOf(M, A, D), "toxic gas exposure", "Found down where the fumes were heaviest.", "Pale makeup, wet clothes. Role player limp.", always = setOf(M)),
        major("Toxic exposure", Spot.ABDOMEN, setOf(P, M), "severe chemical poisoning", "Sweating, drooling, vomiting.", "Wet face and shirt, pale makeup. Role player vomits into a bag."),

        // ----- Smoke inhalation -----
        minor("Smoke inhalation", Spot.HEAD, "mild smoke exposure", "Soot on {his} face, coughing, talking fine.", "Soot on the face and hands."),
        major("Smoke inhalation", Spot.CHEST, setOf(B, M, A, D), "smoke inhalation", "Soot in the nose and mouth, singed hair.", "Soot around the nose and mouth, black-streaked spit."),

        // ----- Gunshot wounds -----
        minor("Gunshot wound", Spot.UPPER_ARM, "gunshot graze, {side} arm", "Shallow bullet graze on the {side} arm.", "Shallow graze on the {side} upper arm, light blood."),
        minor("Gunshot wound", Spot.HAND, "gunshot wound, {side} hand", "Small wound through the {side} hand, bleeding controlled.", "Entry and exit wounds on the {side} hand."),
        major("Gunshot wound", Spot.THIGH, setOf(W, P), "gunshot wound, {side} thigh", "Bullet wound in the {side} thigh, pants soaked.", "Entry wound on the {side} thigh, blood-soaked pants."),
        major("Gunshot wound", Spot.LOWER_LEG, setOf(W), "gunshot wound, {side} lower leg", "Bullet wound in the {side} calf, can't stand on it.", "Entry wound on the {side} calf."),
        major("Gunshot wound", Spot.UPPER_ARM, setOf(P), "gunshot wound, {side} upper arm", "Bullet wound in the {side} upper arm, bleeding heavily.", "Wound on the {side} upper arm, pool of blood underneath.", always = setOf(P)),
        major("Gunshot wound", Spot.CHEST_SIDE, setOf(B, P, D), "gunshot wound, {side} chest", "Bullet wound in the {side} chest.", "Chest wound, blood on the shirt. Role player breathes fast.", always = setOf(B)),
        major("Gunshot wound", Spot.ABDOMEN, setOf(P), "gunshot wound, abdomen", "Bullet wound in the belly.", "Wound on the abdomen, blood on the shirt."),
        major("Gunshot wound", Spot.HEAD, setOf(M, A, D), "gunshot wound, head", "Bullet wound to the head.", "Head wound makeup. A manikin works well.", always = setOf(M)),

        // ----- Blunt trauma -----
        minor("Contusion", Spot.SHOULDER, "{side} shoulder bruise", "Bruised {side} shoulder.", "Bruise on the {side} shoulder."),
        minor("Contusion", Spot.THIGH, "{side} thigh bruise", "Bruise on the {side} thigh.", "Bruise on the {side} thigh."),
        minor("Contusion", Spot.UPPER_BACK, "upper back bruise", "Says {his} upper back is sore.", "Bruise between the shoulder blades."),
        major("Contusion", Spot.ABDOMEN, setOf(P), "seatbelt injury, abdomen", "Bruising across the lower belly, guarding.", "Purple bruise band low on the belly.", mech = setOf(V)),
        major("Contusion", Spot.CHEST, setOf(B, P), "chest wall injury", "Bruising across the chest, one side not rising well.", "Purple bruise across the chest."),
        major("Contusion", Spot.UPPER_BACK, setOf(B), "upper back injury", "Large bruise on the upper back.", "Large bruise between the shoulder blades."),

        // ----- Head injuries -----
        minor("Head injury", Spot.HEAD, "minor head bump", "Bump on the forehead.", "Small raised bruise on the forehead."),
        major("Head injury", Spot.HEAD, setOf(M, A), "closed head injury", "Large bump on the forehead.", "Large raised bruise on the forehead."),
        major("Head injury", Spot.HEAD_BACK, setOf(M, A, D), "head injury, back of the head", "Swelling and blood at the back of the head.", "Blood in the hair, bruise color behind the ears."),
        major("Head injury", Spot.HEAD, setOf(M, D), "severe open head injury", "Obvious severe head wound.", "Heavy head wound makeup. A manikin works well.", always = setOf(M)),

        // ----- Penetrating -----
        minor("Penetrating", Spot.FOREARM, "puncture wound, {side} forearm", "Small puncture on the {side} forearm from a metal edge.", "Small puncture wound on the {side} forearm."),
        minor("Penetrating", Spot.THIGH, "shrapnel graze, {side} thigh", "Shallow graze on the {side} thigh.", "Shallow graze on the {side} thigh."),
        major("Penetrating", Spot.CHEST_SIDE, setOf(B, P, D), "penetrating chest wound, {side} side", "Hole in the {side} chest, shirt soaked with blood.", "Chest wound; blow bubbles through a straw in the moulage blood.", always = setOf(B)),
        major("Penetrating", Spot.ABDOMEN, setOf(P), "penetrating abdominal wound", "Puncture wound in the belly.", "Puncture wound on the abdomen, blood on the shirt."),
        major("Penetrating", Spot.THIGH, setOf(W, P), "penetrating {side} thigh wound", "Puncture wound in the {side} thigh, bleeding.", "Puncture wound on the {side} thigh."),

        // ----- Impaled objects -----
        major("Impaled object", Spot.THIGH, setOf(W, P), "impaled object, {side} thigh", "A metal rod stuck in {his} {side} thigh.", "Tape a dowel or rod to the {side} thigh."),
        major("Impaled object", Spot.ABDOMEN, setOf(P), "impaled object, abdomen", "Piece of metal stuck in {his} belly.", "Tape a short rod to the abdomen."),
        major("Impaled object", Spot.CHEST_SIDE, setOf(B), "impaled object, {side} chest", "Piece of glass stuck in the {side} chest.", "Tape a prop shard to the {side} chest."),

        // ----- Crush -----
        major("Crush", Spot.CHEST, setOf(B, D), "crush injury, chest", "Pinned across the chest.", "Lay debris props over the chest.", always = setOf(B)),
        major("Crush", Spot.PELVIS, setOf(W, P), "crush injury, pelvis", "Pinned at the hips.", "Debris props over the hips."),
        major("Crush", Spot.LOWER_LEG, setOf(W, P), "crush injury, {side} lower leg", "{Side} lower leg pinned and swollen.", "Debris props over the {side} lower leg."),

        // ----- Amputations -----
        major("Amputation", Spot.FOREARM, setOf(P), "partial amputation, {side} forearm", "{Side} forearm nearly cut through.", "Partial amputation moulage on the {side} forearm.", always = setOf(P)),
        major("Amputation", Spot.LOWER_LEG, setOf(W, P), "amputation, {side} lower leg", "{Side} leg missing below the knee.", "Fold the {side} leg back, amputation moulage at the knee.", always = setOf(P)),

        // ----- Sprains and dislocations -----
        minor("Sprain", Spot.ANKLE, "{side} ankle sprain", "Twisted {side} ankle, still bearing weight.", "Bruise color around the {side} ankle."),
        minor("Sprain", Spot.HAND, "{side} wrist sprain", "Sore {side} wrist, moves it carefully.", "Light bruise color on the {side} wrist."),
        minor("Dislocation", Spot.SHOULDER, "dislocated {side} shoulder", "{Side} shoulder looks squared off, holding the arm.", "Role player holds the {side} arm out from the body."),
        major("Sprain", Spot.ANKLE, setOf(W), "severe {side} ankle sprain", "{Side} ankle badly swollen, can't put weight on it.", "Heavy bruise color around the {side} ankle."),
        major("Dislocation", Spot.HIP, setOf(W), "dislocated {side} hip", "{Side} leg turned in and shortened.", "Turn the {side} knee and foot inward.", mech = setOf(V, F)),

        // ----- Other -----
        major("Evisceration", Spot.ABDOMEN, setOf(P), "abdominal evisceration", "Intestines showing through a belly wound.", "Evisceration prop on the abdomen.", always = setOf(P))
    )
}
