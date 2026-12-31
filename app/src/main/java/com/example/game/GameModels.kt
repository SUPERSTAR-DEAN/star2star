package com.example.game

enum class GamePhase {
    MENU,
    PLAYING,
    PAUSED,
    GAME_OVER,
}

enum class ProbeMotion {
    ORBITING,
    FLYING,
}

enum class PlanetType {
    STANDARD,
    UNSTABLE,
    GOLDEN,
}

enum class GameOverReason {
    CORE_COLLISION,
    SUPERNOVA,
    OUT_OF_BOUNDS,
}

enum class GameEvent {
    LAUNCH,
    CAPTURE,
    GOLDEN_CAPTURE,
    STARDUST,
    CRASH,
    NEW_BEST,
    UNSTABLE_TICK,
}

data class TrailPoint(
    val x: Float,
    val y: Float,
)

class Planet(
    val id: Int,
    val x: Float,
    val y: Float,
    val coreRadius: Float,
    val idealOrbitRadius: Float,
    val captureRadius: Float,
    val baseAngularSpeed: Float,
    val type: PlanetType,
    val visualSeed: Float,
    val maxUnstableDuration: Float = GameConstants.UNSTABLE_DURATION_SEC,
    var unstableCountdown: Float = GameConstants.UNSTABLE_DURATION_SEC,
    var hasBeenCaptured: Boolean = false,
    var bonusAwarded: Boolean = false,
    var warningTick1Played: Boolean = false,
    var warningTick2Played: Boolean = false,
)

class ProbeState(
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var angle: Float = -Math.PI.toFloat() / 2f,
    var direction: Int = 1, // +1 clockwise, -1 counter-clockwise (Canvas +X right, +Y down)
    var orbitRadius: Float = 100f,
    var radius: Float = 16f,
    var motion: ProbeMotion = ProbeMotion.ORBITING,
)

class Stardust(
    val id: Int,
    var x: Float,
    var y: Float,
    val radius: Float,
    var collected: Boolean = false,
    val pulsePhase: Float = 0f,
    val isGoldenOrbitDust: Boolean = false,
    val orbitPlanetId: Int? = null,
    var orbitAngle: Float = 0f,
    val orbitRadius: Float = 0f,
    val orbitSpeed: Float = 0f,
)

class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val startRadius: Float,
    var age: Float = 0f,
    val maxLife: Float,
    val colorArgb: Long,
) {
    val progress: Float get() = (age / maxLife).coerceIn(0f, 1f)
    val isAlive: Boolean get() = age < maxLife
}

class ShockwaveRing(
    val x: Float,
    val y: Float,
    val startRadius: Float,
    val maxRadius: Float,
    var age: Float = 0f,
    val duration: Float,
    val colorArgb: Long,
    val strokeWidthPx: Float,
) {
    val progress: Float get() = (age / duration).coerceIn(0f, 1f)
    val isAlive: Boolean get() = age < duration
}

class FloatingPopup(
    val x: Float,
    var y: Float,
    val text: String,
    var age: Float = 0f,
    val duration: Float = 0.85f,
    val colorArgb: Long,
) {
    val progress: Float get() = (age / duration).coerceIn(0f, 1f)
    val isAlive: Boolean get() = age < duration
}

data class ParallaxStar(
    val nx: Float,
    val ny: Float,
    val radiusDp: Float,
    val baseAlpha: Float,
    val twinklePhase: Float,
    val twinkleSpeed: Float,
    val layer: Int, // 0 = distant slow, 1 = nearer faster
    val tintArgb: Long,
)

data class HudUiState(
    val phase: GamePhase = GamePhase.MENU,
    val score: Int = 0,
    val bestScore: Int = 0,
    val combo: Int = 1,
    val isNewBest: Boolean = false,
    val isBulletTimeActive: Boolean = false,
    val gameOverReason: GameOverReason? = null,
    val isMuted: Boolean = false,
)

object GameConstants {
    const val MAX_TRAIL_POINTS = 22
    const val MAX_BULLET_TIME_SEC = 1.2f
    const val BULLET_TIME_SPEED_FACTOR = 0.35f
    const val UNSTABLE_DURATION_SEC = 3.0f
    const val MAX_COMBO = 5
    const val FEVER_COMBO_THRESHOLD = 3
    const val CAMERA_ANCHOR_RATIO = 0.72f
    const val MIN_PLANETS_AHEAD = 5
    const val OUT_OF_BOUNDS_SIDE_DP = 60f
    const val OUT_OF_BOUNDS_TOP_DP = 110f
    const val PLANET_X_MIN_RATIO = 0.22f
    const val PLANET_X_MAX_RATIO = 0.78f
    const val PLANET_DY_MIN_RATIO = 0.24f
    const val PLANET_DY_MAX_RATIO = 0.33f
    const val UNSTABLE_UNLOCK_SCORE = 5
    const val STARDUST_SCORE = 2
    const val GOLDEN_DUST_SCORE = 3
    const val GOLDEN_CAPTURE_BONUS = 5

    // Packed ARGB palette constants for decoupled procedural particles/effects
    const val COLOR_CYAN = 0xFF22D3EE
    const val COLOR_CYAN_LIGHT = 0xFF67E8F9
    const val COLOR_WHITE = 0xFFF8FAFC
    const val COLOR_GOLD = 0xFFFACC15
    const val COLOR_AMBER = 0xFFF59E0B
    const val COLOR_RED = 0xFFFF3B5C
    const val COLOR_CORAL = 0xFFFB7185
    const val COLOR_VIOLET = 0xFFA78BFA
    const val COLOR_MAGENTA = 0xFFE879F9
}
