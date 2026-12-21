package com.paulalexander.mcideck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TriageTest {
    private fun adult(v: Vitals) = Patient(1, true, 40, "", "", v)
    private fun child(v: Vitals) = Patient(1, true, 5, "", "", v)
    private val ok = Vitals(walks = false, breathing = true, respRate = 20, radialPulse = true,
        capRefillSec = 1.5, followsCommands = true, avpu = Avpu.ALERT)

    @Test fun startWalkingIsMinor() = assertEquals(Tag.MINOR, Triage.grade(adult(ok.copy(walks = true))).tag)
    @Test fun startNormalIsDelayed() = assertEquals(Tag.DELAYED, Triage.grade(adult(ok)).tag)
    @Test fun startRate31IsImmediate() = assertEquals(Tag.IMMEDIATE, Triage.grade(adult(ok.copy(respRate = 31))).tag)
    @Test fun startRate30IsDelayed() = assertEquals(Tag.DELAYED, Triage.grade(adult(ok.copy(respRate = 30))).tag)
    @Test fun startSlowRefillIsImmediate() = assertEquals(Tag.IMMEDIATE, Triage.grade(adult(ok.copy(capRefillSec = 3.0))).tag)
    @Test fun startNoRadialIsImmediate() = assertEquals(Tag.IMMEDIATE, Triage.grade(adult(ok.copy(radialPulse = false))).tag)
    @Test fun startNoCommandsIsImmediate() = assertEquals(Tag.IMMEDIATE, Triage.grade(adult(ok.copy(followsCommands = false))).tag)
    @Test fun startAirwayIsImmediate() = assertEquals(Tag.IMMEDIATE, Triage.grade(adult(ok.copy(breathing = false, breathesAfterAirway = true))).tag)
    @Test fun startApneicIsDeceased() = assertEquals(Tag.DECEASED, Triage.grade(adult(ok.copy(breathing = false))).tag)

    @Test fun jumpRate46IsImmediate() = assertEquals(Tag.IMMEDIATE, Triage.grade(child(ok.copy(respRate = 46))).tag)
    @Test fun jumpRate14IsImmediate() = assertEquals(Tag.IMMEDIATE, Triage.grade(child(ok.copy(respRate = 14))).tag)
    @Test fun jumpRate40IsDelayed() = assertEquals(Tag.DELAYED, Triage.grade(child(ok.copy(respRate = 40))).tag)
    @Test fun jumpNoPulseIsImmediate() = assertEquals(Tag.IMMEDIATE, Triage.grade(child(ok.copy(radialPulse = false))).tag)
    @Test fun jumpPainInappropriateIsImmediate() = assertEquals(Tag.IMMEDIATE, Triage.grade(child(ok.copy(avpu = Avpu.PAIN_INAPPROPRIATE))).tag)
    @Test fun jumpPainAppropriateIsDelayed() = assertEquals(Tag.DELAYED, Triage.grade(child(ok.copy(avpu = Avpu.PAIN_APPROPRIATE))).tag)
    @Test fun jumpRescueBreathsIsImmediate() = assertEquals(Tag.IMMEDIATE,
        Triage.grade(child(ok.copy(breathing = false, pulseWhenApneic = true, breathesAfterRescue = true))).tag)
    @Test fun jumpNoRescueIsDeceased() = assertEquals(Tag.DECEASED,
        Triage.grade(child(ok.copy(breathing = false, pulseWhenApneic = true))).tag)
    @Test fun jumpNoPulseApneicIsDeceased() = assertEquals(Tag.DECEASED, Triage.grade(child(ok.copy(breathing = false))).tag)

    // Every generated patient grades to the tag mix the scene asked for.
    @Test fun generatorMatchesMix() {
        for (scene in Scenes.all) for (seed in 1L..200L) {
            val n = 7 + (seed % 60).toInt()
            val patients = PatientGenerator.generate(scene, n, seed)
            assertEquals(n, patients.size)
            val got = patients.groupingBy { Triage.grade(it).tag }.eachCount()
            for ((tag, want) in PatientGenerator.tagCounts(scene, n)) {
                assertEquals("${scene.id} seed $seed $tag", want, got[tag] ?: 0)
            }
        }
    }

    @Test fun everyGradeHasFiveSteps() {
        for (p in PatientGenerator.generate(Scenes.tourBus, 100, 7)) {
            val g = Triage.grade(p)
            assertEquals(5, g.steps.size)
            assertEquals(g.tag, g.steps[g.decidingStep].result)
        }
    }

    @Test fun noPlaceholdersLeftInText() {
        for (scene in Scenes.all) for (p in PatientGenerator.generate(scene, 100, 3)) {
            assertTrue(p.seen + " / " + p.why, !p.seen.contains("{") && !p.why.contains("{"))
        }
    }

    @Test fun instructorCountsAreExact() {
        val want = mapOf(Tag.IMMEDIATE to 5, Tag.DELAYED to 3, Tag.MINOR to 0, Tag.DECEASED to 2)
        val got = PatientGenerator.generate(Scenes.buildingCollapse, want, 11).groupingBy { Triage.grade(it).tag }.eachCount()
        for ((t, n) in want) assertEquals(t.name, n, got[t] ?: 0)
    }

    @Test fun everyInjurySpotHasAListLine() {
        for (scene in Scenes.all) for (p in PatientGenerator.generate(scene, 100, 5)) {
            val d = p.details!!
            val numbers = p.injuries.map { it.number }.toSet()
            assertEquals(p.seen, numbers.size, d.injuryLines.size)
            assertTrue(d.moulage + d.rolePlay, !(d.moulage + d.rolePlay + d.injuryLines).contains("{"))
        }
    }

    @Test fun deceasedHaveNoCapRefill() {
        for (scene in Scenes.all) for (p in PatientGenerator.generate(scene, 100, 9)) {
            if (Triage.grade(p).tag == Tag.DECEASED && !p.isChild) {
                assertEquals("NO · NO REFILL", p.checks()[2].answer)
            }
        }
    }

    @Test fun noPatientsUnder18() {
        for (scene in Scenes.all) for (p in PatientGenerator.generate(scene, 100, 13)) {
            assertTrue("age ${p.age}", p.age >= 18)
        }
    }

    // The injury library should give lots of different patients, not the same few over and over.
    @Test fun patientsVary() {
        val ps = PatientGenerator.generate(Scenes.buildingCollapse, 100, 21)
        val combos = ps.map { it.details!!.injuryLines.joinToString() }.toSet()
        assertTrue("only ${combos.size} injury combos in 100 patients", combos.size >= 60)
        assertTrue("no patient with more than one injury", ps.any { it.details!!.injuryLines.size > 1 })
    }

    @Test fun libraryEntriesAreSane() {
        for (d in InjuryLibrary.all) {
            assertTrue(d.name, d.can.containsAll(d.always))
            if (!d.major) assertTrue(d.name, d.can.isEmpty())
            else assertTrue(d.name, d.can.isNotEmpty())
        }
    }

    @Test fun neverPelvisAndHipTogether() {
        for (scene in Scenes.all) for (seed in 1L..40L) for (p in PatientGenerator.generate(scene, 50, seed)) {
            val spots = p.injuries.map { it.spot }.toSet()
            assertTrue(p.seen, !(Spot.PELVIS in spots && Spot.HIP in spots))
            assertTrue(p.seen, !(Spot.CHEST in spots && Spot.CHEST_SIDE in spots))
        }
    }

    // Every scene, plus each option on its own, plus all options at once.
    private val variants: List<Scene> = Scenes.all.flatMap { sc ->
        listOf(sc) + sc.options.map { sc.with(listOf(it)) } + (if (sc.options.size > 1) listOf(sc.with(sc.options)) else emptyList())
    }

    @Test fun everySceneCanMakeEveryFinding() {
        for (scene in variants) {
            val lib = PatientGenerator.injuriesFor(scene)
            assertTrue(scene.name, lib.any { !it.major })
            for (e in Effect.values()) assertTrue("${scene.name} $e", lib.any { e in it.can })
            // and the generator really honors a mixed deck
            val want = mapOf(Tag.MINOR to 5, Tag.DELAYED to 5, Tag.IMMEDIATE to 5, Tag.DECEASED to 5)
            val got = PatientGenerator.generate(scene, want, 17).groupingBy { Triage.grade(it).tag }.eachCount()
            assertEquals(scene.name, want, got)
        }
    }

    @Test fun injuriesMatchTheScene() {
        // No burns where there is no fire or chemical.
        for (scene in variants.filter { Mechanism.BURN !in it.mechanisms && Mechanism.CHEMICAL !in it.mechanisms && Mechanism.BLAST !in it.mechanisms })
            for (seed in 1L..10L) for (p in PatientGenerator.generate(scene, 50, seed))
                for (line in p.details!!.injuryLines) assertTrue("${scene.name}: $line", !line.contains("burn", ignoreCase = true))
        // Gunshot wounds only at the shooting.
        for (scene in variants.filter { it.id != "shooting" })
            for (p in PatientGenerator.generate(scene, 100, 2))
                assertTrue(scene.name, p.details!!.injuryLines.none { it.contains("gunshot") })
        // No seatbelt injuries off the road.
        for (p in PatientGenerator.generate(Scenes.stadium, 500, 3))
            assertTrue(p.details!!.injuryLines.none { it.contains("seatbelt") })
        // Options add their injuries.
        val chem = PatientGenerator.generate(Scenes.industrial.with(Scenes.industrial.options.take(1)), 500, 4)
        assertTrue(chem.any { p -> p.details!!.injuryLines.any { it.contains("chemical") } })
        val plain = PatientGenerator.generate(Scenes.industrial, 500, 4)
        assertTrue(plain.none { p -> p.details!!.injuryLines.any { it.contains("chemical") } })
        val fire = PatientGenerator.generate(Scenes.restaurant.with(Scenes.restaurant.options), 500, 4)
        assertTrue(fire.any { p -> p.details!!.injuryLines.any { it.contains("burn") || it.contains("smoke") } })
    }

    @Test fun optionsChangeTheName() {
        val s = Scenes.industrial.with(Scenes.industrial.options)
        assertEquals("Industrial accident + chemical release + fire + collapse", s.name)
        assertTrue(s.options.isEmpty())
    }

    @Test fun everyInjuryHasAMechanism() {
        for (d in InjuryLibrary.all) assertTrue(d.name, d.mechanisms.isNotEmpty())
    }

    @Test fun whereFoundMatchesThePatient() {
        for (scene in variants) for (seed in 1L..10L) for (p in PatientGenerator.generate(scene, 50, seed)) {
            val pos = scene.positions.filter { p.seen.startsWith(it.text + ".") }.maxBy { it.text.length }
            val tag = Triage.grade(p).tag
            val crush = p.details!!.injuryLines.any { it.contains("crush injury") }
            val msg = "${scene.name}: $tag ${p.seen}"
            if (tag == Tag.MINOR) assertTrue(msg, pos.where != Where.TRAPPED)
            else assertTrue(msg, pos.where != Where.WALKED)
            if (crush && scene.positions.any { it.where == Where.TRAPPED }) assertEquals(msg, Where.TRAPPED, pos.where)
        }
    }

    @Test fun everySceneHasPlacesForEveryone() {
        for (scene in variants) {
            assertTrue(scene.name, scene.positions.any { it.where == Where.DOWN })
            assertTrue(scene.name, scene.positions.any { it.where == Where.WALKED })
            if (Mechanism.CRUSH in scene.mechanisms) assertTrue(scene.name, scene.positions.any { it.where == Where.TRAPPED })
        }
    }

    @Test fun injuryMarksFollowPaulsColors() {
        assertEquals(Mark.BURN, markFor("Burn"))
        assertEquals(Mark.CHEMICAL, markFor("Chemical burn"))
        assertEquals(Mark.PENETRATING, markFor("Gunshot wound"))
        assertEquals(Mark.PENETRATING, markFor("Impaled object"))
        for (t in listOf("Fracture", "Laceration", "Crush")) assertEquals(t, Mark.BLUNT, markFor(t))
        val ps = PatientGenerator.generate(Scenes.shooting, 100, 8)
        assertTrue(ps.any { p -> p.injuries.any { it.mark == Mark.PENETRATING } })
    }

    @Test fun everySpotHasAShadedArea() {
        for (spot in Spot.values()) for (left in if (spot.sided) listOf(false, true) else listOf(false)) {
            val d = BodyRegions.pathFor(Injury(spot, left))
            assertTrue("$spot left=$left", d != null && d.startsWith("M") && d.endsWith("Z"))
        }
    }
}
