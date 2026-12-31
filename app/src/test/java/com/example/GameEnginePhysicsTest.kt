package com.example

import com.example.game.GameConstants
import com.example.game.GameEngine
import com.example.game.GameOverReason
import com.example.game.GamePhase
import com.example.game.Planet
import com.example.game.PlanetType
import com.example.game.ProbeMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class GameEnginePhysicsTest {

    @Test
    fun tangentLaunchFormulaMatchesExactSpec() {
        val engine = GameEngine(random = Random(42))
        engine.configureViewport(width = 1080f, height = 2400f, density = 3f)
        engine.startNewRun()

        // Set known angle and clockwise direction (+1)
        engine.probe.angle = 0.7f
        engine.probe.direction = 1
        engine.onPointerDown()
        engine.onPointerUp()

        assertEquals(ProbeMotion.FLYING, engine.probe.motion)
        val speed = hypot(engine.probe.vx, engine.probe.vy)
        val expectedVx = -sin(0.7f) * 1 * speed
        val expectedVy = cos(0.7f) * 1 * speed
        assertEquals(expectedVx, engine.probe.vx, 0.01f)
        assertEquals(expectedVy, engine.probe.vy, 0.01f)

        // Verify lastPlanetId prevents immediate re-capture by launch planet
        val launchPlanetId = engine.lastPlanetId
        assertEquals(0, launchPlanetId)
        engine.step(0.016f)
        assertEquals(ProbeMotion.FLYING, engine.probe.motion)
    }

    @Test
    fun bulletTimeSlowsRotationAndDepletesAfterLimit() {
        val engine = GameEngine(random = Random(7))
        engine.configureViewport(width = 1080f, height = 2400f, density = 3f)
        engine.startNewRun()

        val planet = engine.getCurrentPlanet()!!
        val startAngle = engine.probe.angle

        engine.onPointerDown()
        assertTrue(engine.isBulletTimeActive)
        engine.step(0.04f)
        val slowedDelta = engine.probe.angle - startAngle
        val expectedSlowed = planet.baseAngularSpeed * GameConstants.BULLET_TIME_SPEED_FACTOR * 0.04f
        assertEquals(expectedSlowed, slowedDelta, 0.001f)

        // Drain past 1.2s cap
        repeat(35) { engine.step(0.04f) }
        assertEquals(0f, engine.bulletTimeRemaining, 0.001f)
        assertFalse(engine.isBulletTimeActive)
    }

    @Test
    fun proceduralGenerationRespectsAntiDeadlockConstraints() {
        val width = 1080f
        val height = 2400f
        val engine = GameEngine(random = Random(123))
        engine.configureViewport(width = width, height = height, density = 3f)

        // At least 5 planets generated ahead of starting planet
        assertTrue(engine.planets.size >= 6)

        val sortedAscending = engine.planets.sortedByDescending { it.y }
        for (i in 1 until sortedAscending.size) {
            val prev = sortedAscending[i - 1]
            val curr = sortedAscending[i]
            val dy = prev.y - curr.y
            assertTrue("x out of bounds: ${curr.x}", curr.x in (width * 0.22f)..(width * 0.78f))
            assertTrue("dy out of bounds: $dy", dy in (height * 0.24f - 1f)..(height * 0.33f + 1f))
        }
    }

    @Test
    fun unstablePlanetTriggersSupernovaAfterThreeSeconds() {
        val engine = GameEngine(random = Random(99))
        engine.configureViewport(width = 1080f, height = 2400f, density = 3f)
        engine.startNewRun()

        engine.planets.removeAll { it.id != 0 }
        val unstable = Planet(
            id = 999,
            x = 540f,
            y = -600f,
            coreRadius = 70f,
            idealOrbitRadius = 150f,
            captureRadius = 230f,
            baseAngularSpeed = 2.2f,
            type = PlanetType.UNSTABLE,
            visualSeed = 0f,
        )
        engine.planets.add(unstable)

        // Place probe flying right into capture zone of unstable planet
        engine.probe.motion = ProbeMotion.FLYING
        engine.probe.x = unstable.x + 190f
        engine.probe.y = unstable.y
        engine.probe.vx = 0f
        engine.probe.vy = 500f // Moving down at rightmost side -> cross > 0 -> direction = +1
        engine.step(0.016f)

        assertEquals(ProbeMotion.ORBITING, engine.probe.motion)
        assertEquals(unstable.id, engine.currentPlanetId)
        assertEquals(1, engine.probe.direction)

        // Wait 3.1 seconds without launching -> Supernova GAME_OVER
        repeat(80) { engine.step(0.04f) }
        assertEquals(GamePhase.GAME_OVER, engine.hudState.value.phase)
        assertEquals(GameOverReason.SUPERNOVA, engine.hudState.value.gameOverReason)
    }
}
