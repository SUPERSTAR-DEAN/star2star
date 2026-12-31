package com.example.game

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Decoupled physics and procedural level engine for Orbit Sling.
 * All coordinates use standard Android Canvas space (+X right, +Y down).
 */
class GameEngine(
    initialBestScore: Int = 0,
    initialMuted: Boolean = false,
    private val random: Random = Random.Default,
) {
    // Public state observed by Canvas during Draw phase (skips layout/composition)
    var frameTick by mutableLongStateOf(0L)
        private set

    private val _hudState = MutableStateFlow(
        HudUiState(
            phase = GamePhase.MENU,
            bestScore = initialBestScore,
            isMuted = initialMuted,
        )
    )
    val hudState: StateFlow<HudUiState> = _hudState.asStateFlow()

    // Viewport metrics
    var viewportWidth: Float = 0f
        private set
    var viewportHeight: Float = 0f
        private set
    var density: Float = 1f
        private set
    val isInitialized: Boolean get() = viewportWidth > 0f && viewportHeight > 0f

    // World entities
    val planets = mutableListOf<Planet>()
    val stardusts = mutableListOf<Stardust>()
    val trail = ArrayDeque<TrailPoint>(GameConstants.MAX_TRAIL_POINTS + 2)
    val particles = mutableListOf<Particle>()
    val shockwaves = mutableListOf<ShockwaveRing>()
    val popups = mutableListOf<FloatingPopup>()
    val stars = mutableListOf<ParallaxStar>()

    val probe = ProbeState()

    var currentPlanetId: Int = 0
        private set
    var lastPlanetId: Int = -1
        private set

    var cameraY: Float = 0f
        private set
    var elapsedTime: Float = 0f
        private set

    // Bullet-time & input state
    var bulletTimeRemaining: Float = GameConstants.MAX_BULLET_TIME_SEC
        private set
    var isHolding: Boolean = false
        private set
    var isBulletTimeActive: Boolean = false
        private set
    private var isPointerArmed: Boolean = false

    // Screen shake feedback
    var shakeOffsetX: Float = 0f
        private set
    var shakeOffsetY: Float = 0f
        private set
    private var shakeIntensity: Float = 0f

    // Scoring & progression
    var score: Int = 0
        private set
    var bestScore: Int = initialBestScore
        private set
    var combo: Int = 1
        private set
    var isNewBest: Boolean = false
        private set
    private var collectedStardustSinceLaunch: Int = 0
    private var nextPlanetId: Int = 0
    private var nextStardustId: Int = 0
    private var launchSpeed: Float = 650f

    // Pending events drained each frame by UI layer for haptics & sound
    private val pendingEvents = mutableListOf<GameEvent>()

    fun configureViewport(width: Float, height: Float, density: Float) {
        if (width <= 0f || height <= 0f) return
        val firstInit = !isInitialized
        val sizeChangedSignificantly =
            kotlin.math.abs(width - viewportWidth) > 2f || kotlin.math.abs(height - viewportHeight) > 2f
        if (!firstInit && !sizeChangedSignificantly) return

        this.viewportWidth = width
        this.viewportHeight = height
        this.density = density.coerceAtLeast(1f)
        val minDim = min(width, height)
        this.launchSpeed = minDim * 1.72f
        this.probe.radius = (minDim * 0.022f).coerceIn(7.5f * this.density, 11.5f * this.density)

        if (stars.isEmpty()) {
            generateStarfield()
        }
        if (firstInit) {
            setupWorld(phase = GamePhase.MENU)
        } else {
            // Re-anchor camera safely on rare inset/layout change without resetting active run
            val current = getCurrentPlanet()
            if (current != null) {
                cameraY = current.y - viewportHeight * GameConstants.CAMERA_ANCHOR_RATIO
            }
            frameTick++
        }
    }

    fun startNewRun() {
        if (!isInitialized) return
        if (_hudState.value.phase == GamePhase.MENU && planets.isNotEmpty()) {
            // Seamless transition from live menu preview straight into active play
            score = 0
            combo = 1
            isNewBest = false
            collectedStardustSinceLaunch = 0
            bulletTimeRemaining = GameConstants.MAX_BULLET_TIME_SEC
            isHolding = false
            isPointerArmed = false
            isBulletTimeActive = false
            lastPlanetId = -1
            syncHud(phase = GamePhase.PLAYING, gameOverReason = null)
            frameTick++
        } else {
            setupWorld(phase = GamePhase.PLAYING)
        }
    }

    fun restartImmediately() {
        if (!isInitialized) return
        setupWorld(phase = GamePhase.PLAYING)
    }

    fun returnToMenu() {
        if (!isInitialized) return
        setupWorld(phase = GamePhase.MENU)
    }

    fun pauseGame() {
        if (_hudState.value.phase == GamePhase.PLAYING) {
            isHolding = false
            isPointerArmed = false
            isBulletTimeActive = false
            syncHud(phase = GamePhase.PAUSED)
        }
    }

    fun resumeGame() {
        if (_hudState.value.phase == GamePhase.PAUSED) {
            syncHud(phase = GamePhase.PLAYING)
        }
    }

    fun toggleMute(): Boolean {
        val nextMuted = !_hudState.value.isMuted
        _hudState.update { it.copy(isMuted = nextMuted) }
        return nextMuted
    }

    fun onPointerDown() {
        if (_hudState.value.phase != GamePhase.PLAYING) return
        if (probe.motion != ProbeMotion.ORBITING) return
        isHolding = true
        isPointerArmed = true
        if (bulletTimeRemaining > 0f) {
            isBulletTimeActive = true
            syncHud()
        }
    }

    fun onPointerUp() {
        val shouldLaunch =
            isPointerArmed && _hudState.value.phase == GamePhase.PLAYING && probe.motion == ProbeMotion.ORBITING
        isHolding = false
        isPointerArmed = false
        isBulletTimeActive = false
        if (shouldLaunch) {
            launchProbe()
        }
        syncHud()
    }

    fun onPointerCancel() {
        isHolding = false
        isPointerArmed = false
        isBulletTimeActive = false
        syncHud()
    }

    fun drainEvents(consumer: (GameEvent) -> Unit) {
        if (pendingEvents.isEmpty()) return
        for (i in pendingEvents.indices) {
            consumer(pendingEvents[i])
        }
        pendingEvents.clear()
    }

    fun getCurrentPlanet(): Planet? = planets.firstOrNull { it.id == currentPlanetId }

    /**
     * Advances simulation by a clamped frame delta `dt` in seconds (0..0.05).
     */
    fun step(dt: Float) {
        if (!isInitialized) return
        val phase = _hudState.value.phase
        if (phase == GamePhase.PAUSED) return

        elapsedTime += dt
        updateScreenShake(dt)
        updateVisualEffects(dt)
        updateOrbitingStardust(dt)

        when (phase) {
            GamePhase.MENU -> {
                updateOrbitingProbe(dt, isPreview = true)
                recordTrailPoint()
                updateCamera(dt)
            }

            GamePhase.PLAYING -> {
                when (probe.motion) {
                    ProbeMotion.ORBITING -> {
                        updateBulletTime(dt)
                        updateOrbitingProbe(dt, isPreview = false)
                        checkOrbitingStardustCollection()
                        updateUnstableCountdown(dt)
                    }

                    ProbeMotion.FLYING -> {
                        updateFlyingProbe(dt)
                    }
                }
                if (_hudState.value.phase == GamePhase.PLAYING) {
                    recordTrailPoint()
                }
                updateCamera(dt)
            }

            GamePhase.GAME_OVER -> {
                // Keep particles, shockwaves, and starfield subtly alive during game-over overlay
            }

            GamePhase.PAUSED -> Unit
        }

        frameTick++
    }

    private fun setupWorld(phase: GamePhase) {
        planets.clear()
        stardusts.clear()
        trail.clear()
        particles.clear()
        shockwaves.clear()
        popups.clear()
        pendingEvents.clear()

        nextPlanetId = 0
        nextStardustId = 0
        score = 0
        combo = 1
        isNewBest = false
        collectedStardustSinceLaunch = 0
        lastPlanetId = -1
        bulletTimeRemaining = GameConstants.MAX_BULLET_TIME_SEC
        isHolding = false
        isPointerArmed = false
        isBulletTimeActive = false
        shakeIntensity = 0f
        shakeOffsetX = 0f
        shakeOffsetY = 0f

        val minDim = min(viewportWidth, viewportHeight)
        val startPlanet = Planet(
            id = nextPlanetId++,
            x = viewportWidth * 0.5f,
            y = 0f,
            coreRadius = minDim * 0.068f,
            idealOrbitRadius = minDim * 0.145f,
            captureRadius = minDim * 0.215f,
            baseAngularSpeed = 2.15f,
            type = PlanetType.STANDARD,
            visualSeed = random.nextFloat() * 6.28f,
            hasBeenCaptured = true,
            bonusAwarded = true,
        )
        planets.add(startPlanet)
        currentPlanetId = startPlanet.id

        probe.motion = ProbeMotion.ORBITING
        probe.angle = -(PI.toFloat() * 0.5f)
        probe.direction = 1
        probe.orbitRadius = startPlanet.idealOrbitRadius
        probe.x = startPlanet.x + cos(probe.angle) * probe.orbitRadius
        probe.y = startPlanet.y + sin(probe.angle) * probe.orbitRadius
        probe.vx = 0f
        probe.vy = 0f

        cameraY = startPlanet.y - viewportHeight * GameConstants.CAMERA_ANCHOR_RATIO

        ensurePlanetsAhead(startPlanet)
        syncHud(phase = phase, gameOverReason = null)
        frameTick++
    }

    private fun updateBulletTime(dt: Float) {
        val wasActive = isBulletTimeActive
        if (isHolding && bulletTimeRemaining > 0f) {
            isBulletTimeActive = true
            bulletTimeRemaining = (bulletTimeRemaining - dt).coerceAtLeast(0f)
            if (bulletTimeRemaining <= 0f) {
                isBulletTimeActive = false
            }
        } else {
            isBulletTimeActive = false
        }
        if (wasActive != isBulletTimeActive) {
            syncHud()
        }
    }

    private fun updateOrbitingProbe(dt: Float, isPreview: Boolean) {
        val planet = getCurrentPlanet() ?: return
        val speedMultiplier = when {
            isPreview -> 0.85f
            isBulletTimeActive -> GameConstants.BULLET_TIME_SPEED_FACTOR
            else -> 1f
        }
        val effectiveAngularSpeed = planet.baseAngularSpeed * speedMultiplier
        probe.angle += probe.direction * effectiveAngularSpeed * dt

        // Smoothly interpolate orbit radius onto idealOrbitRadius
        val radiusLerp = 1f - exp(-9.0f * dt)
        probe.orbitRadius += (planet.idealOrbitRadius - probe.orbitRadius) * radiusLerp

        probe.x = planet.x + cos(probe.angle) * probe.orbitRadius
        probe.y = planet.y + sin(probe.angle) * probe.orbitRadius
    }

    private fun updateUnstableCountdown(dt: Float) {
        val planet = getCurrentPlanet() ?: return
        if (planet.type != PlanetType.UNSTABLE) return

        planet.unstableCountdown = (planet.unstableCountdown - dt).coerceAtLeast(0f)
        if (!planet.warningTick1Played && planet.unstableCountdown <= 1.0f) {
            planet.warningTick1Played = true
            pendingEvents.add(GameEvent.UNSTABLE_TICK)
        }
        if (!planet.warningTick2Played && planet.unstableCountdown <= 0.5f) {
            planet.warningTick2Played = true
            pendingEvents.add(GameEvent.UNSTABLE_TICK)
        }

        if (planet.unstableCountdown <= 0f) {
            triggerSupernovaGameOver(planet)
        }
    }

    internal fun launchProbe() {
        val current = getCurrentPlanet() ?: return
        lastPlanetId = current.id
        probe.motion = ProbeMotion.FLYING
        // Exact tangent launch formula for Canvas (+X right, +Y down)
        probe.vx = -sin(probe.angle) * probe.direction * launchSpeed
        probe.vy = cos(probe.angle) * probe.direction * launchSpeed
        collectedStardustSinceLaunch = 0

        // Launch spark burst opposite to flight direction
        val backAngle = atan2(-probe.vy, -probe.vx)
        spawnDirectionalSparks(
            x = probe.x,
            y = probe.y,
            baseAngle = backAngle,
            spreadRad = 0.75f,
            count = 10,
            colorArgb = if (combo >= GameConstants.FEVER_COMBO_THRESHOLD) GameConstants.COLOR_GOLD else GameConstants.COLOR_CYAN_LIGHT,
        )
        pendingEvents.add(GameEvent.LAUNCH)
    }

    private fun updateFlyingProbe(dt: Float) {
        // 2 physics sub-steps prevent high-speed tunneling on frame dips
        val subSteps = 2
        val subDt = dt / subSteps
        repeat(subSteps) {
            if (_hudState.value.phase != GamePhase.PLAYING || probe.motion != ProbeMotion.FLYING) return

            probe.x += probe.vx * subDt
            probe.y += probe.vy * subDt

            checkStardustCollisions()
            if (checkPlanetInteractions()) return
            if (checkOutOfBounds()) return
        }
    }

    private fun checkOrbitingStardustCollection() {
        val pickupRadius = probe.radius + 10f * density
        for (i in stardusts.indices) {
            val dust = stardusts[i]
            if (dust.collected || !dust.isGoldenOrbitDust) continue
            val d = hypot(probe.x - dust.x, probe.y - dust.y)
            if (d <= pickupRadius + dust.radius) {
                collectStardust(dust)
            }
        }
    }

    private fun checkStardustCollisions() {
        val pickupPadding = 10f * density
        for (i in stardusts.indices) {
            val dust = stardusts[i]
            if (dust.collected) continue
            val dist = hypot(probe.x - dust.x, probe.y - dust.y)
            if (dist <= probe.radius + dust.radius + pickupPadding) {
                collectStardust(dust)
            }
        }
    }

    private fun collectStardust(dust: Stardust) {
        dust.collected = true
        collectedStardustSinceLaunch++
        val points = if (dust.isGoldenOrbitDust) GameConstants.GOLDEN_DUST_SCORE else GameConstants.STARDUST_SCORE
        addScore(points)

        val color = if (dust.isGoldenOrbitDust) GameConstants.COLOR_GOLD else GameConstants.COLOR_VIOLET
        spawnBurstParticles(dust.x, dust.y, count = 12, speedScale = 1.0f, colorArgb = color)
        shockwaves.add(
            ShockwaveRing(
                x = dust.x,
                y = dust.y,
                startRadius = dust.radius * 0.6f,
                maxRadius = dust.radius * 4.0f,
                duration = 0.32f,
                colorArgb = color,
                strokeWidthPx = 2.5f * density,
            )
        )
        popups.add(
            FloatingPopup(
                x = dust.x,
                y = dust.y - 12f * density,
                text = "+$points",
                colorArgb = color,
            )
        )
        pendingEvents.add(GameEvent.STARDUST)
    }

    /**
     * Checks crash and gravity capture against all planets except `lastPlanetId`.
     * Returns true if the probe crashed or was captured.
     */
    private fun checkPlanetInteractions(): Boolean {
        for (i in planets.indices) {
            val p = planets[i]
            if (p.id == lastPlanetId) continue

            val dx = probe.x - p.x
            val dy = probe.y - p.y
            val dist = hypot(dx, dy)

            // 1. Core crash check
            if (dist <= p.coreRadius + probe.radius) {
                triggerCrashGameOver(GameOverReason.CORE_COLLISION, probe.x, probe.y)
                return true
            }

            // 2. Gravity capture check
            if (dist <= p.captureRadius) {
                captureIntoOrbit(p, dx, dy, dist)
                return true
            }
        }
        return false
    }

    private fun captureIntoOrbit(planet: Planet, dx: Float, dy: Float, dist: Float) {
        // Exact entry angle & 2D cross product for natural non-reversing spin direction
        probe.angle = atan2(dy, dx)
        val cross = dx * probe.vy - dy * probe.vx
        probe.direction = if (cross >= 0f) 1 else -1

        val minSafeOrbit = planet.coreRadius + probe.radius + 4f * density
        probe.orbitRadius = dist.coerceAtLeast(minSafeOrbit)
        probe.vx = 0f
        probe.vy = 0f
        probe.motion = ProbeMotion.ORBITING

        currentPlanetId = planet.id
        bulletTimeRemaining = GameConstants.MAX_BULLET_TIME_SEC
        isHolding = false
        isPointerArmed = false
        isBulletTimeActive = false

        if (planet.type == PlanetType.UNSTABLE) {
            planet.unstableCountdown = planet.maxUnstableDuration
            planet.warningTick1Played = false
            planet.warningTick2Played = false
        }

        var isGoldenReward = false
        if (!planet.hasBeenCaptured) {
            planet.hasBeenCaptured = true
            combo = if (collectedStardustSinceLaunch > 0) {
                (combo + 1).coerceAtMost(GameConstants.MAX_COMBO)
            } else {
                1
            }

            val capturePoints = 1 * combo
            val goldenBonus = if (planet.type == PlanetType.GOLDEN && !planet.bonusAwarded) {
                planet.bonusAwarded = true
                isGoldenReward = true
                GameConstants.GOLDEN_CAPTURE_BONUS
            } else {
                0
            }
            val totalGain = capturePoints + goldenBonus
            addScore(totalGain)

            val popupColor = when {
                isGoldenReward -> GameConstants.COLOR_GOLD
                combo >= GameConstants.FEVER_COMBO_THRESHOLD -> GameConstants.COLOR_MAGENTA
                combo >= 2 -> GameConstants.COLOR_CYAN_LIGHT
                else -> GameConstants.COLOR_WHITE
            }
            val popupText = when {
                isGoldenReward -> "GOLDEN +$totalGain"
                combo >= 2 -> "+$totalGain  x$combo"
                else -> "+$totalGain"
            }
            popups.add(
                FloatingPopup(
                    x = planet.x,
                    y = planet.y - planet.idealOrbitRadius - 14f * density,
                    text = popupText,
                    colorArgb = popupColor,
                )
            )
        } else {
            // Re-entering a previously visited planet is safe, resets combo, awards no farm points
            combo = 1
        }

        val ringColor = when {
            combo >= GameConstants.FEVER_COMBO_THRESHOLD -> GameConstants.COLOR_MAGENTA
            planet.type == PlanetType.GOLDEN -> GameConstants.COLOR_GOLD
            planet.type == PlanetType.UNSTABLE -> GameConstants.COLOR_CORAL
            else -> GameConstants.COLOR_CYAN
        }

        shockwaves.add(
            ShockwaveRing(
                x = planet.x,
                y = planet.y,
                startRadius = planet.coreRadius,
                maxRadius = planet.captureRadius * 1.45f,
                duration = 0.48f,
                colorArgb = ringColor,
                strokeWidthPx = 3.5f * density,
            )
        )
        if (combo >= 2 || isGoldenReward) {
            shockwaves.add(
                ShockwaveRing(
                    x = planet.x,
                    y = planet.y,
                    startRadius = planet.idealOrbitRadius * 0.8f,
                    maxRadius = planet.captureRadius * 1.85f,
                    duration = 0.62f,
                    colorArgb = GameConstants.COLOR_GOLD,
                    strokeWidthPx = 2.5f * density,
                )
            )
        }
        spawnBurstParticles(
            x = probe.x,
            y = probe.y,
            count = if (combo >= GameConstants.FEVER_COMBO_THRESHOLD) 24 else 14,
            speedScale = if (isGoldenReward) 1.35f else 1.0f,
            colorArgb = ringColor,
        )

        pendingEvents.add(if (isGoldenReward) GameEvent.GOLDEN_CAPTURE else GameEvent.CAPTURE)

        ensurePlanetsAhead(planet)
        pruneOldEntities()
        syncHud()
    }

    private fun checkOutOfBounds(): Boolean {
        val sideMargin = GameConstants.OUT_OF_BOUNDS_SIDE_DP * density
        val topMargin = GameConstants.OUT_OF_BOUNDS_TOP_DP * density
        val outLeft = probe.x < -sideMargin
        val outRight = probe.x > viewportWidth + sideMargin
        val outBottom = probe.y > cameraY + viewportHeight + probe.radius * 2f
        val outTop = probe.y < cameraY - topMargin

        if (outLeft || outRight || outBottom || outTop) {
            val fx = probe.x.coerceIn(12f * density, viewportWidth - 12f * density)
            val fy = probe.y.coerceIn(cameraY + 12f * density, cameraY + viewportHeight - 12f * density)
            triggerCrashGameOver(GameOverReason.OUT_OF_BOUNDS, fx, fy)
            return true
        }
        return false
    }

    private fun triggerSupernovaGameOver(planet: Planet) {
        spawnBurstParticles(planet.x, planet.y, count = 44, speedScale = 2.2f, colorArgb = GameConstants.COLOR_RED)
        spawnBurstParticles(planet.x, planet.y, count = 24, speedScale = 1.6f, colorArgb = GameConstants.COLOR_GOLD)
        shockwaves.add(
            ShockwaveRing(
                x = planet.x,
                y = planet.y,
                startRadius = planet.coreRadius,
                maxRadius = planet.captureRadius * 2.5f,
                duration = 0.7f,
                colorArgb = GameConstants.COLOR_RED,
                strokeWidthPx = 5f * density,
            )
        )
        shakeIntensity = 18f * density
        finalizeGameOver(GameOverReason.SUPERNOVA)
    }

    private fun triggerCrashGameOver(reason: GameOverReason, impactX: Float, impactY: Float) {
        spawnBurstParticles(impactX, impactY, count = 34, speedScale = 1.8f, colorArgb = GameConstants.COLOR_CORAL)
        spawnBurstParticles(impactX, impactY, count = 18, speedScale = 1.2f, colorArgb = GameConstants.COLOR_WHITE)
        shockwaves.add(
            ShockwaveRing(
                x = impactX,
                y = impactY,
                startRadius = probe.radius,
                maxRadius = 110f * density,
                duration = 0.5f,
                colorArgb = GameConstants.COLOR_RED,
                strokeWidthPx = 4f * density,
            )
        )
        shakeIntensity = 14f * density
        finalizeGameOver(reason)
    }

    private fun finalizeGameOver(reason: GameOverReason) {
        isHolding = false
        isPointerArmed = false
        isBulletTimeActive = false
        pendingEvents.add(GameEvent.CRASH)
        syncHud(phase = GamePhase.GAME_OVER, gameOverReason = reason)
    }

    private fun addScore(points: Int) {
        if (points <= 0) return
        score += points
        if (score > bestScore) {
            bestScore = score
            if (!isNewBest) {
                isNewBest = true
                pendingEvents.add(GameEvent.NEW_BEST)
            }
        }
        syncHud()
    }

    private fun ensurePlanetsAhead(anchorPlanet: Planet) {
        var aheadCount = planets.count { it.y < anchorPlanet.y }
        while (aheadCount < GameConstants.MIN_PLANETS_AHEAD) {
            val highest = planets.minByOrNull { it.y } ?: anchorPlanet
            val created = generateNextPlanetAbove(highest)
            planets.add(created)
            spawnPathStardust(highest, created)
            if (created.type == PlanetType.GOLDEN) {
                spawnGoldenOrbitStardust(created)
            }
            aheadCount++
        }
    }

    private fun generateNextPlanetAbove(previous: Planet): Planet {
        val minDim = min(viewportWidth, viewportHeight)
        val minX = viewportWidth * GameConstants.PLANET_X_MIN_RATIO
        val maxX = viewportWidth * GameConstants.PLANET_X_MAX_RATIO
        val midX = viewportWidth * 0.5f

        // Natural left-right alternation strictly inside [0.22W, 0.78W]
        val nextX = when {
            previous.x < midX - minDim * 0.03f -> randomRange(viewportWidth * 0.54f, maxX)
            previous.x > midX + minDim * 0.03f -> randomRange(minX, viewportWidth * 0.46f)
            else -> if (random.nextBoolean()) {
                randomRange(minX, viewportWidth * 0.44f)
            } else {
                randomRange(viewportWidth * 0.56f, maxX)
            }
        }.coerceIn(minX, maxX)

        // Vertical spacing strictly inside [0.24H, 0.33H] for guaranteed reachability
        val dy = randomRange(
            viewportHeight * GameConstants.PLANET_DY_MIN_RATIO,
            viewportHeight * GameConstants.PLANET_DY_MAX_RATIO,
        )
        val nextY = previous.y - dy

        val id = nextPlanetId++
        val type = choosePlanetType(id, previous.type)

        // Gentle difficulty scaling with height
        val speedRamp = (1f + (id.coerceAtMost(40) * 0.008f)).coerceAtMost(1.32f)

        return when (type) {
            PlanetType.STANDARD -> Planet(
                id = id,
                x = nextX,
                y = nextY,
                coreRadius = minDim * randomRange(0.064f, 0.074f),
                idealOrbitRadius = minDim * randomRange(0.138f, 0.152f),
                captureRadius = minDim * 0.215f,
                baseAngularSpeed = randomRange(2.05f, 2.42f) * speedRamp,
                type = PlanetType.STANDARD,
                visualSeed = random.nextFloat() * 6.28f,
            )

            PlanetType.UNSTABLE -> Planet(
                id = id,
                x = nextX,
                y = nextY,
                coreRadius = minDim * randomRange(0.062f, 0.070f),
                idealOrbitRadius = minDim * randomRange(0.138f, 0.148f),
                captureRadius = minDim * 0.218f,
                baseAngularSpeed = randomRange(2.22f, 2.58f) * speedRamp,
                type = PlanetType.UNSTABLE,
                visualSeed = random.nextFloat() * 6.28f,
            )

            PlanetType.GOLDEN -> Planet(
                id = id,
                x = nextX,
                y = nextY,
                coreRadius = minDim * 0.062f,
                idealOrbitRadius = minDim * 0.154f,
                captureRadius = minDim * 0.252f, // Larger gravity capture zone
                baseAngularSpeed = randomRange(2.65f, 2.98f) * speedRamp, // Slightly faster spin
                type = PlanetType.GOLDEN,
                visualSeed = random.nextFloat() * 6.28f,
            )
        }
    }

    private fun choosePlanetType(planetIndex: Int, previousType: PlanetType): PlanetType {
        if (planetIndex <= 2) return PlanetType.STANDARD

        val allowUnstable = score >= GameConstants.UNSTABLE_UNLOCK_SCORE || planetIndex >= 6
        val roll = random.nextFloat()

        // Golden planet ~16% chance (never back-to-back)
        if (previousType != PlanetType.GOLDEN && roll < 0.16f) {
            return PlanetType.GOLDEN
        }
        // Unstable red planet unlocked at score >= 5 (~30% chance, avoid long consecutive streaks)
        val unstableChance = if (previousType == PlanetType.UNSTABLE) 0.14f else 0.32f
        if (allowUnstable && roll < 0.16f + unstableChance) {
            return PlanetType.UNSTABLE
        }
        return PlanetType.STANDARD
    }

    private fun spawnPathStardust(from: Planet, to: Planet) {
        val count = random.nextInt(1, 4) // 1..3 stardusts along path
        val dx = to.x - from.x
        val dy = to.y - from.y
        val segLen = hypot(dx, dy).coerceAtLeast(1f)
        // Subtle perpendicular curve offset for pleasing flight-arc placement
        val perpX = -dy / segLen
        val perpY = dx / segLen
        val curveSign = if (random.nextBoolean()) 1f else -1f
        val curveAmount = randomRange(8f, 24f) * density * curveSign
        val dustRadius = 7.5f * density

        for (i in 0 until count) {
            val t = when (count) {
                1 -> 0.50f
                2 -> 0.40f + i * 0.20f
                else -> 0.36f + i * 0.14f
            }
            val arcWeight = sin(t * PI.toFloat())
            val sx = (from.x + dx * t + perpX * curveAmount * arcWeight)
                .coerceIn(viewportWidth * 0.14f, viewportWidth * 0.86f)
            val sy = from.y + dy * t + perpY * curveAmount * arcWeight

            // Keep clear of planet cores
            val distFrom = hypot(sx - from.x, sy - from.y)
            val distTo = hypot(sx - to.x, sy - to.y)
            if (distFrom > from.coreRadius + 24f * density && distTo > to.coreRadius + 24f * density) {
                stardusts.add(
                    Stardust(
                        id = nextStardustId++,
                        x = sx,
                        y = sy,
                        radius = dustRadius,
                        pulsePhase = random.nextFloat() * 6.28f,
                        isGoldenOrbitDust = false,
                    )
                )
            }
        }
    }

    private fun spawnGoldenOrbitStardust(goldenPlanet: Planet) {
        val orbitR = goldenPlanet.idealOrbitRadius * 1.05f
        val dustRadius = 8.5f * density
        val baseAngle = random.nextFloat() * 6.28f
        for (i in 0 until 3) {
            val a = baseAngle + i * (2f * PI.toFloat() / 3f)
            stardusts.add(
                Stardust(
                    id = nextStardustId++,
                    x = goldenPlanet.x + cos(a) * orbitR,
                    y = goldenPlanet.y + sin(a) * orbitR,
                    radius = dustRadius,
                    pulsePhase = i * 2.1f,
                    isGoldenOrbitDust = true,
                    orbitPlanetId = goldenPlanet.id,
                    orbitAngle = a,
                    orbitRadius = orbitR,
                    orbitSpeed = -1.15f, // Gentle counter-rotation around the golden star
                )
            )
        }
    }

    private fun updateOrbitingStardust(dt: Float) {
        for (i in stardusts.indices) {
            val dust = stardusts[i]
            if (dust.collected || !dust.isGoldenOrbitDust) continue
            val hostId = dust.orbitPlanetId ?: continue
            val host = planets.firstOrNull { it.id == hostId } ?: continue
            dust.orbitAngle += dust.orbitSpeed * dt
            dust.x = host.x + cos(dust.orbitAngle) * dust.orbitRadius
            dust.y = host.y + sin(dust.orbitAngle) * dust.orbitRadius
        }
    }

    private fun pruneOldEntities() {
        val cutoffY = cameraY + viewportHeight + 360f * density
        planets.removeAll { it.y > cutoffY && it.id != currentPlanetId }
        stardusts.removeAll { it.collected || it.y > cutoffY }
    }

    private fun updateCamera(dt: Float) {
        val current = getCurrentPlanet() ?: return
        var targetCameraY = current.y - viewportHeight * GameConstants.CAMERA_ANCHOR_RATIO
        // Gently peek upward if probe flies high ahead of anchor planet
        if (probe.motion == ProbeMotion.FLYING) {
            val probeLeadTarget = probe.y - viewportHeight * 0.44f
            if (probeLeadTarget < targetCameraY) {
                targetCameraY = targetCameraY + (probeLeadTarget - targetCameraY) * 0.35f
            }
        }
        val smooth = 1f - exp(-6.2f * dt)
        cameraY += (targetCameraY - cameraY) * smooth
    }

    private fun recordTrailPoint() {
        if (trail.size >= GameConstants.MAX_TRAIL_POINTS) {
            trail.removeFirst()
        }
        trail.addLast(TrailPoint(probe.x, probe.y))
    }

    private fun updateScreenShake(dt: Float) {
        if (shakeIntensity > 0.2f) {
            shakeOffsetX = (random.nextFloat() * 2f - 1f) * shakeIntensity
            shakeOffsetY = (random.nextFloat() * 2f - 1f) * shakeIntensity
            shakeIntensity *= exp(-12f * dt)
        } else {
            shakeIntensity = 0f
            shakeOffsetX = 0f
            shakeOffsetY = 0f
        }
    }

    private fun updateVisualEffects(dt: Float) {
        // Particles
        val pIter = particles.iterator()
        while (pIter.hasNext()) {
            val p = pIter.next()
            p.age += dt
            if (!p.isAlive) {
                pIter.remove()
            } else {
                p.x += p.vx * dt
                p.y += p.vy * dt
                val drag = exp(-3.2f * dt)
                p.vx *= drag
                p.vy *= drag
            }
        }

        // Shockwaves
        val sIter = shockwaves.iterator()
        while (sIter.hasNext()) {
            val s = sIter.next()
            s.age += dt
            if (!s.isAlive) {
                sIter.remove()
            }
        }

        // Floating score popups
        val fIter = popups.iterator()
        while (fIter.hasNext()) {
            val f = fIter.next()
            f.age += dt
            if (!f.isAlive) {
                fIter.remove()
            } else {
                f.y -= 48f * density * dt
            }
        }
    }

    private fun spawnBurstParticles(
        x: Float,
        y: Float,
        count: Int,
        speedScale: Float,
        colorArgb: Long,
    ) {
        val baseSpeed = 140f * density * speedScale
        for (i in 0 until count) {
            val angle = random.nextFloat() * (2f * PI.toFloat())
            val speed = baseSpeed * randomRange(0.35f, 1.25f)
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    startRadius = randomRange(2.2f, 5.2f) * density,
                    maxLife = randomRange(0.32f, 0.72f),
                    colorArgb = colorArgb,
                )
            )
        }
    }

    private fun spawnDirectionalSparks(
        x: Float,
        y: Float,
        baseAngle: Float,
        spreadRad: Float,
        count: Int,
        colorArgb: Long,
    ) {
        val baseSpeed = 150f * density
        for (i in 0 until count) {
            val a = baseAngle + randomRange(-spreadRad, spreadRad)
            val speed = baseSpeed * randomRange(0.4f, 1.15f)
            particles.add(
                Particle(
                    x = x,
                    y = y,
                    vx = cos(a) * speed,
                    vy = sin(a) * speed,
                    startRadius = randomRange(1.8f, 3.8f) * density,
                    maxLife = randomRange(0.22f, 0.45f),
                    colorArgb = colorArgb,
                )
            )
        }
    }

    private fun generateStarfield() {
        stars.clear()
        val tints = longArrayOf(
            GameConstants.COLOR_WHITE,
            GameConstants.COLOR_CYAN_LIGHT,
            GameConstants.COLOR_VIOLET,
            GameConstants.COLOR_GOLD,
        )
        // Layer 0: 52 distant subtle stars
        repeat(52) {
            stars.add(
                ParallaxStar(
                    nx = random.nextFloat(),
                    ny = random.nextFloat(),
                    radiusDp = randomRange(0.7f, 1.5f),
                    baseAlpha = randomRange(0.20f, 0.52f),
                    twinklePhase = random.nextFloat() * 6.28f,
                    twinkleSpeed = randomRange(1.0f, 2.6f),
                    layer = 0,
                    tintArgb = tints[random.nextInt(2)],
                )
            )
        }
        // Layer 1: 30 nearer luminous stars
        repeat(30) {
            stars.add(
                ParallaxStar(
                    nx = random.nextFloat(),
                    ny = random.nextFloat(),
                    radiusDp = randomRange(1.4f, 2.6f),
                    baseAlpha = randomRange(0.45f, 0.88f),
                    twinklePhase = random.nextFloat() * 6.28f,
                    twinkleSpeed = randomRange(1.8f, 3.8f),
                    layer = 1,
                    tintArgb = tints[random.nextInt(tints.size)],
                )
            )
        }
    }

    private fun syncHud(
        phase: GamePhase = _hudState.value.phase,
        gameOverReason: GameOverReason? = _hudState.value.gameOverReason,
    ) {
        val current = _hudState.value
        val updated = current.copy(
            phase = phase,
            score = score,
            bestScore = bestScore,
            combo = combo,
            isNewBest = isNewBest,
            isBulletTimeActive = isBulletTimeActive,
            gameOverReason = gameOverReason,
        )
        if (updated != current) {
            _hudState.value = updated
        }
    }

    private fun randomRange(minVal: Float, maxVal: Float): Float =
        minVal + random.nextFloat() * (maxVal - minVal)
}
