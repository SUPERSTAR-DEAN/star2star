package com.example.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.example.game.GameConstants
import com.example.game.GameEngine
import com.example.game.GamePhase
import com.example.game.Planet
import com.example.game.PlanetType
import com.example.game.ProbeMotion
import com.example.game.Stardust
import com.example.ui.theme.NebulaMagenta
import com.example.ui.theme.NebulaViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanDeep
import com.example.ui.theme.NeonCyanLight
import com.example.ui.theme.PlanetBlueCoreDark
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseCrimsonDark
import com.example.ui.theme.PulseRed
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarGold
import com.example.ui.theme.SolarGoldDeep
import com.example.ui.theme.SpaceVoidBottom
import com.example.ui.theme.SpaceVoidMid
import com.example.ui.theme.SpaceVoidTop
import com.example.ui.theme.StarWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun OrbitCanvasRenderer(
    engine: GameEngine,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val popupPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 15f * density
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(8f * density, 0f, 0f, 0xCC060918.toInt())
        }
    }
    val diamondPath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.width > 0 && size.height > 0) {
                    engine.configureViewport(
                        width = size.width.toFloat(),
                        height = size.height.toFloat(),
                        density = density,
                    )
                }
            },
    ) {
        // Subscribe to engine frame tick inside DrawScope only (avoids recomposition)
        @Suppress("UNUSED_VARIABLE")
        val tick = engine.frameTick
        if (!engine.isInitialized) return@Canvas

        // 1. Deep-space gradient backdrop + subtle drifting nebula blooms
        drawSpaceBackground(engine)

        // 2. Two-layer parallax twinkling starfield
        drawParallaxStars(engine)

        val camY = engine.cameraY
        val shakeX = engine.shakeOffsetX
        val shakeY = engine.shakeOffsetY
        val phase = engine.hudState.value.phase
        val isFever = engine.combo >= GameConstants.FEVER_COMBO_THRESHOLD

        // 3. Shockwave rings
        drawShockwaves(engine, camY, shakeX, shakeY)

        // 4. Planets (gravity zones, orbit tracks, shaded cores, unstable countdowns)
        for (i in engine.planets.indices) {
            val planet = engine.planets[i]
            val screenY = planet.y - camY + shakeY
            if (screenY < -planet.captureRadius * 1.8f || screenY > size.height + planet.captureRadius * 1.8f) {
                continue
            }
            drawPlanet(
                planet = planet,
                screenCenter = Offset(planet.x + shakeX, screenY),
                isCurrent = planet.id == engine.currentPlanetId,
                elapsedTime = engine.elapsedTime,
                density = engine.density,
                phase = phase,
            )
        }

        // 5. Glowing diamond stardust collectibles
        for (i in engine.stardusts.indices) {
            val dust = engine.stardusts[i]
            if (dust.collected) continue
            val screenY = dust.y - camY + shakeY
            if (screenY < -40f * density || screenY > size.height + 40f * density) continue
            drawStardust(
                dust = dust,
                center = Offset(dust.x + shakeX, screenY),
                elapsedTime = engine.elapsedTime,
                path = diamondPath,
            )
        }

        // 6. Tangent aiming line & bullet-time arc (when orbiting and alive)
        if (phase != GamePhase.GAME_OVER && engine.probe.motion == ProbeMotion.ORBITING) {
            drawAimingTangentLine(
                engine = engine,
                camY = camY,
                shakeX = shakeX,
                shakeY = shakeY,
                isPreview = phase == GamePhase.MENU,
            )
            if (phase == GamePhase.PLAYING) {
                drawBulletTimeArc(engine, camY, shakeX, shakeY)
            }
        }

        // 7. Comet 22-frame luminous trail & comet head
        if (phase != GamePhase.GAME_OVER) {
            drawCometTrail(engine, camY, shakeX, shakeY, isFever)
            drawCometHead(engine, camY, shakeX, shakeY, isFever)
        }

        // 8. Particle sparks & explosions
        drawParticles(engine, camY, shakeX, shakeY)

        // 9. Floating world-space score popups
        drawFloatingPopups(engine, camY, shakeX, shakeY, popupPaint)

        // 10. Subtle bullet-time edge aura when slow-mo is active
        if (engine.isBulletTimeActive && phase == GamePhase.PLAYING) {
            drawBulletTimeVignette()
        }
    }
}

private fun DrawScope.drawSpaceBackground(engine: GameEngine) {
    drawRect(
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to SpaceVoidTop,
                0.52f to SpaceVoidMid,
                1.0f to SpaceVoidBottom,
            ),
            startY = 0f,
            endY = size.height,
        ),
        size = size,
    )

    // Two subtle parallax deep-space nebula clouds for atmospheric depth
    val h = size.height.coerceAtLeast(1f)
    val drift1 = ((-engine.cameraY * 0.06f) % h + h) % h
    val drift2 = ((-engine.cameraY * 0.11f + h * 0.55f) % h + h) % h

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(NebulaViolet.copy(alpha = 0.09f), Color.Transparent),
            center = Offset(size.width * 0.18f, drift1),
            radius = size.width * 0.72f,
        ),
        radius = size.width * 0.72f,
        center = Offset(size.width * 0.18f, drift1),
    )

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(NeonCyanDeep.copy(alpha = 0.10f), Color.Transparent),
            center = Offset(size.width * 0.84f, drift2),
            radius = size.width * 0.68f,
        ),
        radius = size.width * 0.68f,
        center = Offset(size.width * 0.84f, drift2),
    )
}

private fun DrawScope.drawParallaxStars(engine: GameEngine) {
    val w = size.width
    val h = size.height.coerceAtLeast(1f)
    val t = engine.elapsedTime
    val camY = engine.cameraY

    for (i in engine.stars.indices) {
        val star = engine.stars[i]
        val parallax = if (star.layer == 0) 0.16f else 0.38f
        val rawY = star.ny * h - camY * parallax
        val wrappedY = ((rawY % h) + h) % h
        val x = star.nx * w
        val twinkle = 0.65f + 0.35f * sin(t * star.twinkleSpeed + star.twinklePhase)
        val alpha = (star.baseAlpha * twinkle).coerceIn(0.08f, 0.95f)
        val radiusPx = star.radiusDp * engine.density
        val color = Color(star.tintArgb).copy(alpha = alpha)

        drawCircle(
            color = color,
            radius = radiusPx,
            center = Offset(x, wrappedY),
        )
        // Soft glow halo on brighter foreground stars
        if (star.layer == 1 && star.radiusDp > 1.9f) {
            drawCircle(
                color = color.copy(alpha = alpha * 0.22f),
                radius = radiusPx * 2.8f,
                center = Offset(x, wrappedY),
            )
        }
    }
}

private fun DrawScope.drawPlanet(
    planet: Planet,
    screenCenter: Offset,
    isCurrent: Boolean,
    elapsedTime: Float,
    density: Float,
    phase: GamePhase,
) {
    val isUnstableActive =
        planet.type == PlanetType.UNSTABLE && isCurrent && phase == GamePhase.PLAYING
    val countdownRatio = (planet.unstableCountdown / planet.maxUnstableDuration).coerceIn(0f, 1f)

    // Subtle tremor on unstable red planet as countdown intensifies
    val jitter = if (isUnstableActive) {
        val urgency = (1f - countdownRatio).coerceIn(0f, 1f)
        val amp = (1.2f + urgency * 4.5f) * density
        Offset(
            x = sin(elapsedTime * 52f + planet.id) * amp,
            y = cos(elapsedTime * 61f + planet.id * 2f) * amp,
        )
    } else {
        Offset.Zero
    }
    val center = screenCenter + jitter

    val (glowColor, coreLight, coreMid, coreDark) = when (planet.type) {
        PlanetType.STANDARD -> QuadColor(NeonCyan, NeonCyanLight, NeonCyanDeep, PlanetBlueCoreDark)
        PlanetType.UNSTABLE -> QuadColor(PulseRed, PulseCoral, PulseRed, PulseCrimsonDark)
        PlanetType.GOLDEN -> QuadColor(SolarGold, Color(0xFFFEF08A), SolarAmber, SolarGoldDeep)
    }

    val pulse = 0.5f + 0.5f * sin(elapsedTime * 2.4f + planet.visualSeed)

    // 1. Gravity capture radial aura
    val auraAlpha = when {
        isUnstableActive -> 0.24f + (1f - countdownRatio) * 0.16f
        isCurrent -> 0.22f
        else -> 0.14f + pulse * 0.04f
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                glowColor.copy(alpha = auraAlpha),
                glowColor.copy(alpha = auraAlpha * 0.35f),
                Color.Transparent,
            ),
            center = center,
            radius = planet.captureRadius * 1.12f,
        ),
        radius = planet.captureRadius * 1.12f,
        center = center,
    )

    // 2. Gravity capture outer dashed boundary ring
    val dashLen = 8f * density
    val gapLen = 8f * density
    val ringRotationDeg = (elapsedTime * (if (planet.type == PlanetType.GOLDEN) 18f else 10f)) % 360f
    rotate(degrees = ringRotationDeg, pivot = center) {
        drawCircle(
            color = glowColor.copy(alpha = if (isCurrent) 0.42f else 0.26f),
            radius = planet.captureRadius,
            center = center,
            style = Stroke(
                width = (if (planet.type == PlanetType.GOLDEN) 1.8f else 1.3f) * density,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLen, gapLen), 0f),
            ),
        )
    }

    // 3. Ideal orbit track ring
    drawCircle(
        color = glowColor.copy(alpha = if (isCurrent) 0.36f else 0.14f),
        radius = planet.idealOrbitRadius,
        center = center,
        style = Stroke(width = 1.2f * density),
    )

    // 4. Golden planet tilted decorative orbital ring behind/around core
    if (planet.type == PlanetType.GOLDEN) {
        rotate(degrees = -22f, pivot = center) {
            val rx = planet.coreRadius * 1.65f
            val ry = planet.coreRadius * 0.52f
            drawOval(
                color = SolarGold.copy(alpha = 0.55f),
                topLeft = Offset(center.x - rx, center.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 2.6f * density),
            )
            drawOval(
                color = StarWhite.copy(alpha = 0.35f),
                topLeft = Offset(center.x - rx * 1.14f, center.y - ry * 1.14f),
                size = Size(rx * 2.28f, ry * 2.28f),
                style = Stroke(width = 1.0f * density),
            )
        }
    }

    // 5. Shaded planetary sphere with specular highlight
    val specularOffset = Offset(
        x = center.x - planet.coreRadius * 0.32f,
        y = center.y - planet.coreRadius * 0.32f,
    )
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.0f to coreLight,
                0.48f to coreMid,
                0.92f to coreDark,
                1.0f to coreDark,
            ),
            center = specularOffset,
            radius = planet.coreRadius * 1.38f,
        ),
        radius = planet.coreRadius,
        center = center,
    )

    // Crisp atmospheric rim
    drawCircle(
        color = coreLight.copy(alpha = 0.72f),
        radius = planet.coreRadius,
        center = center,
        style = Stroke(width = 1.6f * density),
    )

    // Inner specular sheen crescent
    drawCircle(
        color = StarWhite.copy(alpha = 0.28f),
        radius = planet.coreRadius * 0.28f,
        center = Offset(
            center.x - planet.coreRadius * 0.30f,
            center.y - planet.coreRadius * 0.30f,
        ),
    )

    // 6. Unstable Red Planet: contracting countdown ring & danger pulse
    if (planet.type == PlanetType.UNSTABLE) {
        val ringRadius = if (isUnstableActive) {
            planet.coreRadius + (planet.idealOrbitRadius - planet.coreRadius) * (0.35f + 0.65f * countdownRatio)
        } else {
            planet.coreRadius * 1.32f
        }
        val sweep = if (isUnstableActive) 360f * countdownRatio else 360f
        val ringAlpha = if (isUnstableActive) 0.95f else (0.38f + pulse * 0.25f)

        // Background track when active
        if (isUnstableActive) {
            drawCircle(
                color = PulseRed.copy(alpha = 0.22f),
                radius = ringRadius,
                center = center,
                style = Stroke(width = 4.2f * density),
            )
        }
        drawArc(
            color = if (isUnstableActive && countdownRatio < 0.35f) StarWhite else PulseRed.copy(alpha = ringAlpha),
            startAngle = -90f,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
            size = Size(ringRadius * 2f, ringRadius * 2f),
            style = Stroke(
                width = (if (isUnstableActive) 4.4f else 2.2f) * density,
                cap = StrokeCap.Round,
            ),
        )
    }
}

private fun DrawScope.drawStardust(
    dust: Stardust,
    center: Offset,
    elapsedTime: Float,
    path: Path,
) {
    val scale = 0.88f + 0.16f * sin(elapsedTime * 4.5f + dust.pulsePhase)
    val r = dust.radius * scale
    val mainColor = if (dust.isGoldenOrbitDust) SolarGold else NebulaViolet
    val accentColor = if (dust.isGoldenOrbitDust) Color(0xFFFEF08A) else NeonCyanLight

    // Soft bloom halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(mainColor.copy(alpha = 0.48f), Color.Transparent),
            center = center,
            radius = r * 2.5f,
        ),
        radius = r * 2.5f,
        center = center,
    )

    // Rotating glowing 4-point diamond
    val rotDeg = ((elapsedTime * 55f) + dust.pulsePhase * 30f) % 360f
    rotate(degrees = rotDeg, pivot = center) {
        path.reset()
        path.moveTo(center.x, center.y - r * 1.25f)
        path.lineTo(center.x + r * 0.78f, center.y)
        path.lineTo(center.x, center.y + r * 1.25f)
        path.lineTo(center.x - r * 0.78f, center.y)
        path.close()
        drawPath(path = path, color = accentColor)

        path.reset()
        path.moveTo(center.x, center.y - r * 0.62f)
        path.lineTo(center.x + r * 0.40f, center.y)
        path.lineTo(center.x, center.y + r * 0.62f)
        path.lineTo(center.x - r * 0.40f, center.y)
        path.close()
        drawPath(path = path, color = StarWhite)
    }
}

private fun DrawScope.drawAimingTangentLine(
    engine: GameEngine,
    camY: Float,
    shakeX: Float,
    shakeY: Float,
    isPreview: Boolean,
) {
    val probe = engine.probe
    // Exact unit tangent vector matching launch formula
    val tx = -sin(probe.angle) * probe.direction
    val ty = cos(probe.angle) * probe.direction

    val originX = probe.x + shakeX
    val originY = probe.y - camY + shakeY
    val bulletTime = engine.isBulletTimeActive
    val d = engine.density

    val totalLength = when {
        bulletTime -> 215f * d
        isPreview -> 92f * d
        else -> 115f * d
    }
    val segmentCount = if (bulletTime) 13 else 8
    val startGap = probe.radius * 1.75f
    val step = totalLength / segmentCount
    val dashFrac = if (bulletTime) 0.62f else 0.54f
    val strokePx = (if (bulletTime) 3.4f else 2.2f) * d
    val lineColor = when {
        bulletTime -> SolarGold
        engine.combo >= GameConstants.FEVER_COMBO_THRESHOLD -> NebulaMagenta
        else -> NeonCyanLight
    }

    for (i in 0 until segmentCount) {
        val t0 = i.toFloat() / segmentCount
        val alpha = ((1f - t0) * (1f - t0) * (if (bulletTime) 0.95f else if (isPreview) 0.45f else 0.72f))
            .coerceIn(0f, 1f)
        val distStart = startGap + i * step
        val distEnd = distStart + step * dashFrac

        val pStart = Offset(originX + tx * distStart, originY + ty * distStart)
        val pEnd = Offset(originX + tx * distEnd, originY + ty * distEnd)

        if (bulletTime) {
            // Outer glow pass for bullet-time highlight
            drawLine(
                color = lineColor.copy(alpha = alpha * 0.35f),
                start = pStart,
                end = pEnd,
                strokeWidth = strokePx * 2.6f,
                cap = StrokeCap.Round,
            )
        }
        drawLine(
            color = lineColor.copy(alpha = alpha),
            start = pStart,
            end = pEnd,
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
        )
    }

    // Small arrowhead dot at end of highlighted bullet-time sightline
    if (bulletTime) {
        val tipDist = startGap + totalLength * 0.95f
        drawCircle(
            color = StarWhite.copy(alpha = 0.75f),
            radius = 3.2f * d,
            center = Offset(originX + tx * tipDist, originY + ty * tipDist),
        )
    }
}

private fun DrawScope.drawBulletTimeArc(
    engine: GameEngine,
    camY: Float,
    shakeX: Float,
    shakeY: Float,
) {
    val ratio = (engine.bulletTimeRemaining / GameConstants.MAX_BULLET_TIME_SEC).coerceIn(0f, 1f)
    if (!engine.isHolding && ratio >= 0.99f) return

    val center = Offset(engine.probe.x + shakeX, engine.probe.y - camY + shakeY)
    val arcRadius = engine.probe.radius * 2.35f
    val arcColor = when {
        ratio <= 0.01f -> PulseRed.copy(alpha = 0.55f)
        ratio < 0.30f -> PulseCoral
        engine.isBulletTimeActive -> SolarGold
        else -> NeonCyanLight.copy(alpha = 0.7f)
    }

    // Faint circular track
    drawCircle(
        color = StarWhite.copy(alpha = 0.16f),
        radius = arcRadius,
        center = center,
        style = Stroke(width = 2.6f * engine.density),
    )
    // Remaining energy arc
    if (ratio > 0f) {
        drawArc(
            color = arcColor,
            startAngle = -90f,
            sweepAngle = 360f * ratio,
            useCenter = false,
            topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
            size = Size(arcRadius * 2f, arcRadius * 2f),
            style = Stroke(
                width = 3.0f * engine.density,
                cap = StrokeCap.Round,
            ),
        )
    }
}

private fun DrawScope.drawCometTrail(
    engine: GameEngine,
    camY: Float,
    shakeX: Float,
    shakeY: Float,
    isFever: Boolean,
) {
    val count = engine.trail.size
    if (count < 2) return
    val maxRadius = engine.probe.radius * 0.92f
    val timeHueShift = (engine.elapsedTime * 220f) % 360f

    for (i in 0 until count) {
        val pt = engine.trail[i]
        val fraction = (i + 1).toFloat() / count // 0 (oldest) -> 1 (newest)
        val radius = maxRadius * (0.18f + 0.82f * fraction * fraction)
        val alpha = (fraction * fraction * 0.75f).coerceIn(0.03f, 0.82f)
        val screenPos = Offset(pt.x + shakeX, pt.y - camY + shakeY)

        val color = if (isFever) {
            val hue = (timeHueShift + (1f - fraction) * 260f) % 360f
            Color.hsv(hue = hue, saturation = 0.88f, value = 1.0f, alpha = alpha)
        } else if (engine.isBulletTimeActive) {
            SolarGold.copy(alpha = alpha)
        } else {
            NeonCyan.copy(alpha = alpha)
        }

        // Soft outer glow on newer trail points
        if (fraction > 0.35f) {
            drawCircle(
                color = color.copy(alpha = alpha * 0.32f),
                radius = radius * 1.9f,
                center = screenPos,
            )
        }
        drawCircle(
            color = color,
            radius = radius,
            center = screenPos,
        )
    }
}

private fun DrawScope.drawCometHead(
    engine: GameEngine,
    camY: Float,
    shakeX: Float,
    shakeY: Float,
    isFever: Boolean,
) {
    val center = Offset(engine.probe.x + shakeX, engine.probe.y - camY + shakeY)
    val r = engine.probe.radius
    val haloColor = when {
        isFever -> Color.hsv((engine.elapsedTime * 240f) % 360f, 0.85f, 1f)
        engine.isBulletTimeActive -> SolarGold
        else -> NeonCyan
    }

    // Radiant outer bloom
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                haloColor.copy(alpha = 0.65f),
                haloColor.copy(alpha = 0.18f),
                Color.Transparent,
            ),
            center = center,
            radius = r * 3.1f,
        ),
        radius = r * 3.1f,
        center = center,
    )

    // Luminous body
    drawCircle(
        color = haloColor,
        radius = r,
        center = center,
    )

    // Pure white incandescent core
    drawCircle(
        color = StarWhite,
        radius = r * 0.58f,
        center = center,
    )
}

private fun DrawScope.drawShockwaves(
    engine: GameEngine,
    camY: Float,
    shakeX: Float,
    shakeY: Float,
) {
    for (i in engine.shockwaves.indices) {
        val ring = engine.shockwaves[i]
        val t = ring.progress
        val eased = 1f - (1f - t) * (1f - t)
        val radius = ring.startRadius + (ring.maxRadius - ring.startRadius) * eased
        val alpha = (1f - t).coerceIn(0f, 1f)
        drawCircle(
            color = Color(ring.colorArgb).copy(alpha = alpha * 0.85f),
            radius = radius,
            center = Offset(ring.x + shakeX, ring.y - camY + shakeY),
            style = Stroke(width = ring.strokeWidthPx * (1f - t * 0.65f)),
        )
    }
}

private fun DrawScope.drawParticles(
    engine: GameEngine,
    camY: Float,
    shakeX: Float,
    shakeY: Float,
) {
    for (i in engine.particles.indices) {
        val p = engine.particles[i]
        val alpha = (1f - p.progress).coerceIn(0f, 1f)
        val radius = p.startRadius * (1f - p.progress * 0.72f)
        val screenPos = Offset(p.x + shakeX, p.y - camY + shakeY)
        drawCircle(
            color = Color(p.colorArgb).copy(alpha = alpha),
            radius = radius,
            center = screenPos,
        )
    }
}

private fun DrawScope.drawFloatingPopups(
    engine: GameEngine,
    camY: Float,
    shakeX: Float,
    shakeY: Float,
    paint: Paint,
) {
    if (engine.popups.isEmpty()) return
    val native = drawContext.canvas.nativeCanvas
    for (i in engine.popups.indices) {
        val popup = engine.popups[i]
        val alpha = ((1f - popup.progress) * 1.25f).coerceIn(0f, 1f)
        val baseColor = Color(popup.colorArgb).copy(alpha = alpha)
        paint.color = baseColor.toArgb()
        native.drawText(
            popup.text,
            popup.x + shakeX,
            popup.y - camY + shakeY,
            paint,
        )
    }
}

private fun DrawScope.drawBulletTimeVignette() {
    val edgeWidth = size.width * 0.14f
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.68f to Color.Transparent,
                1.0f to NeonCyan.copy(alpha = 0.18f),
            ),
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            radius = maxOf(size.width, size.height) * 0.65f + edgeWidth * 0.1f,
        ),
        size = size,
    )
}

private data class QuadColor(
    val glow: Color,
    val light: Color,
    val mid: Color,
    val dark: Color,
)
