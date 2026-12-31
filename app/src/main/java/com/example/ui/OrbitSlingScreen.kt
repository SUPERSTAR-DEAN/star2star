package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GameEngine
import com.example.game.GameEvent
import com.example.game.GamePhase
import com.example.game.ScoreRepository
import com.example.game.SoundManager

@Composable
fun OrbitSlingScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val scoreRepository = remember { ScoreRepository(context) }
    val soundManager = remember { SoundManager(initialMuted = scoreRepository.isMuted()) }
    val engine = remember {
        GameEngine(
            initialBestScore = scoreRepository.getBestScore(),
            initialMuted = scoreRepository.isMuted(),
        )
    }

    val hudState by engine.hudState.collectAsStateWithLifecycle()

    // Persist new best score immediately whenever beaten
    LaunchedEffect(hudState.bestScore) {
        if (hudState.bestScore > 0) {
            scoreRepository.saveBestScore(hudState.bestScore)
        }
    }

    // Auto-pause on background & cleanly release ToneGenerator on dispose
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                engine.pauseGame()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            soundManager.release()
        }
    }

    // Handle system Back navigation gracefully across sub-states
    BackHandler(enabled = hudState.phase != GamePhase.MENU) {
        when (hudState.phase) {
            GamePhase.PLAYING -> engine.pauseGame()
            GamePhase.PAUSED -> engine.resumeGame()
            GamePhase.GAME_OVER -> engine.returnToMenu()
            GamePhase.MENU -> Unit
        }
    }

    // Frame-locked game loop driven by withFrameNanos with clamped dt in [0f, 0.05f]
    LaunchedEffect(engine) {
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                if (lastFrameNanos == 0L) {
                    lastFrameNanos = nowNanos
                }
                val dt = ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastFrameNanos = nowNanos

                engine.step(dt)
                engine.drainEvents { event ->
                    soundManager.playEvent(event)
                    when (event) {
                        GameEvent.CAPTURE,
                        GameEvent.GOLDEN_CAPTURE,
                        GameEvent.STARDUST,
                        -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

                        GameEvent.CRASH ->
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)

                        GameEvent.LAUNCH,
                        GameEvent.NEW_BEST,
                        GameEvent.UNSTABLE_TICK,
                        -> Unit
                    }
                }
            }
        }
    }

    val toggleMuteAction: () -> Unit = {
        val muted = engine.toggleMute()
        soundManager.isMuted = muted
        scoreRepository.setMuted(muted)
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Full-bleed procedural game canvas with single-finger Tap & Hold-to-Aim gesture
        OrbitCanvasRenderer(
            engine = engine,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(engine) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        engine.onPointerDown()
                        val pointerId = down.id
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null) {
                                engine.onPointerCancel()
                                break
                            }
                            if (!change.pressed) {
                                engine.onPointerUp()
                                break
                            }
                        }
                    }
                },
        )

        // Playing HUD
        AnimatedVisibility(
            visible = hudState.phase == GamePhase.PLAYING,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PlayingHudOverlay(
                hud = hudState,
                onToggleMute = toggleMuteAction,
                onPause = { engine.pauseGame() },
            )
        }

        // Start Menu Overlay (transparent over live orbiting preview)
        AnimatedVisibility(
            visible = hudState.phase == GamePhase.MENU,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            MenuOverlay(
                hud = hudState,
                onStartGame = { engine.startNewRun() },
                onToggleMute = toggleMuteAction,
            )
        }

        // Paused Overlay
        AnimatedVisibility(
            visible = hudState.phase == GamePhase.PAUSED,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PausedOverlay(
                onResume = { engine.resumeGame() },
                onRestart = { engine.restartImmediately() },
                onReturnMenu = { engine.returnToMenu() },
            )
        }

        // Game Over Overlay
        AnimatedVisibility(
            visible = hudState.phase == GamePhase.GAME_OVER,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            GameOverOverlay(
                hud = hudState,
                onRetry = { engine.restartImmediately() },
                onReturnMenu = { engine.returnToMenu() },
            )
        }
    }
}
