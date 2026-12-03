package workshop.cozmo.arcade

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class GamesTest {
    private fun round(game: Game, cubes: Int = 3) = Round(game, 1, cubes, false, Random(12))

    @Test fun stationaryGamesScore() {
        for (game in listOf(Game.SIGNAL, Game.TEAM, Game.DASH)) {
            val model = round(game)
            model.tap(model.target)
            assertEquals(game.title, 1, model.score)
        }
        val beat = round(Game.BEAT, 1)
        repeat(beat.pattern.size) { beat.tick() }
        beat.pattern.forEach(beat::tap)
        assertEquals(1, beat.score)
        val bluff = round(Game.BLUFF, 1)
        bluff.tap(0)
        assertEquals(0, bluff.score)
        while (!bluff.go) bluff.tick()
        bluff.tap(0)
        assertEquals(1, bluff.score)
        val lock = round(Game.LOCK)
        lock.goal.forEachIndexed { cube, color -> repeat(color) { lock.tap(cube) } }
        assertEquals(1, lock.score)
    }

    @Test fun courseGamesScore() {
        for (game in listOf(Game.SCOUT, Game.PIT, Game.CARGO)) {
            val model = round(game)
            if (game == Game.CARGO) assertTrue(model.physicalMarker(setOf(0), liftConfirmed = true))
            assertTrue(model.physicalMarker(setOf(model.bay), liftConfirmed = true))
            assertEquals(game.title, 1, model.score)
        }
        val rover = round(Game.ROVER)
        assertFalse(rover.roverDistance(30f))
        assertTrue(rover.roverDistance(250f))
        assertEquals(1, rover.score)
    }

    @Test fun towerAndDirectorScore() {
        val tower = round(Game.TOWER)
        tower.inspectTower(tower.tower)
        assertEquals(1, tower.score)
        val director = round(Game.DIRECTOR)
        director.submit(director.routine)
        assertEquals(1, director.score)
    }

    @Test fun timeoutsPreventFurtherScoring() {
        val model = round(Game.TEAM)
        repeat(model.timeLimit) { model.tick() }
        model.tap(model.target)
        assertTrue(model.done)
        assertEquals(0, model.score)
    }

    @Test fun validatesConnectionFrameHeaderAndLength() {
        val packet = Wire.frame(9, 1)
        assertNotNull(Wire.decode(packet, packet.size))
        assertNull(Wire.decode(packet, 13))
        packet[0] = 0
        assertNull(Wire.decode(packet, packet.size))
    }

    @Test fun physicalCourseUsesObservedMarkers() {
        val cargo = round(Game.CARGO)
        assertFalse(cargo.physicalMarker(setOf(cargo.bay)))
        assertFalse(cargo.physicalMarker(setOf(0)))
        assertTrue(cargo.physicalMarker(setOf(0), liftConfirmed = true))
        assertTrue(cargo.carrying)
        assertTrue(cargo.physicalMarker(setOf(cargo.bay), liftConfirmed = true))
        assertFalse(cargo.carrying)
        assertEquals(1, cargo.score)
    }

    @Test fun everyExpressionFitsTheRobotDisplayPacket() {
        for (mood in Mood.entries) assertTrue(mood.label, encodeFace(mood).size in 1..188)
        assertEquals(Mood.entries.size, Mood.entries.map { encodeFace(it).toList() }.distinct().size)
    }
    @Test fun cozmoAudioUsesStockSilenceAndSign() {
        val vectors = mapOf(0 to 0x00, 64 to 0x04, -64 to 0x83, 255 to 0x0f,
            256 to 0x10, -257 to 0x90, 1024 to 0x30, 32767 to 0x7f, -32768 to 0xff)
        for ((pcm, expected) in vectors) assertEquals("PCM $pcm", expected, encodeCozmoSample(pcm).toInt() and 255)
    }
    @Test fun speechLevelingRaisesQuietPcmAndPadsWithCozmoSilence() {
        val frame = packLeveledSpeech(intArrayOf(800, -800, 0)).single()
        assertTrue((frame[0].toInt() and 0x7f) > (encodeCozmoSample(800).toInt() and 0x7f))
        assertTrue(frame[1].toInt() < 0)
        assertTrue(frame.drop(2).all { it == 0.toByte() })
    }
}
