package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.GameConstants
import com.example.game.GameOverReason
import com.example.game.HudUiState
import com.example.ui.theme.DarkInk
import com.example.ui.theme.NebulaMagenta
import com.example.ui.theme.NebulaViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanDeep
import com.example.ui.theme.NeonCyanLight
import com.example.ui.theme.PulseCoral
import com.example.ui.theme.PulseRed
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarGold
import com.example.ui.theme.SpaceVoidTop
import com.example.ui.theme.StarMuted
import com.example.ui.theme.StarWhite
import com.example.ui.theme.SurfaceBorderGlow
import com.example.ui.theme.SurfaceGlass
import com.example.ui.theme.SurfaceGlassElevated

@Composable
fun PlayingHudOverlay(
    hud: HudUiState,
    onToggleMute: () -> Unit,
    onPause: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isFever = hud.combo >= GameConstants.FEVER_COMBO_THRESHOLD
    val comboScale by animateFloatAsState(
        targetValue = if (hud.combo >= 2) 1f else 0.7f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "combo_scale",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        // Top-Left: BEST score badge
        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .testTag("hud_best_score"),
            shape = RoundedCornerShape(16.dp),
            color = SurfaceGlass.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, SurfaceBorderGlow.copy(alpha = 0.45f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = SolarGold,
                    modifier = Modifier.size(16.dp),
                )
                Column {
                    Text(
                        text = stringResource(R.string.hud_best_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = StarMuted,
                    )
                    Text(
                        text = hud.bestScore.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = StarWhite,
                    )
                }
            }
        }

        // Top-Center: Large crisp score & dynamic COMBO capsule badge
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = hud.score.toString(),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = StarWhite,
                modifier = Modifier.testTag("hud_current_score"),
            )

            AnimatedVisibility(
                visible = hud.combo >= 2,
                enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                exit = scaleOut() + fadeOut(),
            ) {
                val badgeBrush = if (isFever) {
                    Brush.horizontalGradient(listOf(NeonCyan, NebulaMagenta, SolarGold))
                } else {
                    Brush.horizontalGradient(listOf(NeonCyanDeep, NeonCyan))
                }
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .scale(comboScale)
                        .clip(RoundedCornerShape(50))
                        .background(SurfaceGlassElevated.copy(alpha = 0.88f))
                        .border(1.5.dp, badgeBrush, RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                        .testTag("hud_combo_badge"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (isFever) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = SolarGold,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = if (isFever) {
                                stringResource(R.string.hud_fever_combo_format, hud.combo)
                            } else {
                                stringResource(R.string.hud_combo_format, hud.combo)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isFever) SolarGold else NeonCyanLight,
                        )
                    }
                }
            }
        }

        // Top-Right: Minimalist accessible 48dp IconButtons (Mute + Pause)
        Row(
            modifier = Modifier.align(Alignment.TopEnd),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(
                onClick = onToggleMute,
                contentDescription = stringResource(
                    if (hud.isMuted) R.string.cd_unmute_sound else R.string.cd_mute_sound,
                ),
                testTag = "hud_mute_button",
            ) {
                Icon(
                    imageVector = if (hud.isMuted) {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    contentDescription = null,
                    tint = if (hud.isMuted) StarMuted else StarWhite,
                    modifier = Modifier.size(22.dp),
                )
            }

            GlassIconButton(
                onClick = onPause,
                contentDescription = stringResource(R.string.cd_pause_game),
                testTag = "hud_pause_button",
            ) {
                Icon(
                    imageVector = Icons.Rounded.Pause,
                    contentDescription = null,
                    tint = StarWhite,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Bottom subtle bullet-time active indicator
        AnimatedVisibility(
            visible = hud.isBulletTimeActive,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = SurfaceGlassElevated.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.7f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SlowMotionVideo,
                        contentDescription = null,
                        tint = SolarGold,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.hud_bullet_time_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = SolarGold,
                    )
                }
            }
        }
    }
}

@Composable
fun MenuOverlay(
    hud: HudUiState,
    onStartGame: () -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to SpaceVoidTop.copy(alpha = 0.72f),
                        0.45f to SpaceVoidTop.copy(alpha = 0.16f),
                        0.72f to Color.Transparent,
                        1.0f to SpaceVoidTop.copy(alpha = 0.84f),
                    ),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        // Top-right sound button
        GlassIconButton(
            onClick = onToggleMute,
            contentDescription = stringResource(
                if (hud.isMuted) R.string.cd_unmute_sound else R.string.cd_mute_sound,
            ),
            testTag = "menu_mute_button",
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            Icon(
                imageVector = if (hud.isMuted) {
                    Icons.AutoMirrored.Rounded.VolumeOff
                } else {
                    Icons.AutoMirrored.Rounded.VolumeUp
                },
                contentDescription = null,
                tint = if (hud.isMuted) StarMuted else StarWhite,
                modifier = Modifier.size(22.dp),
            )
        }

        // Upper Title Block (leaves middle/lower canvas open for live orbiting planet preview)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
                .widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.game_title_en),
                style = MaterialTheme.typography.displayMedium.copy(
                    letterSpacing = 5.sp,
                ),
                color = StarWhite,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.game_title_zh),
                style = MaterialTheme.typography.titleMedium.copy(
                    letterSpacing = 6.sp,
                ),
                color = NeonCyanLight,
                textAlign = TextAlign.Center,
            )

            if (hud.bestScore > 0) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = SurfaceGlass.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, SolarGold.copy(alpha = 0.45f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = SolarGold,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.menu_best_format, hud.bestScore),
                            style = MaterialTheme.typography.labelMedium,
                            color = SolarGold,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            // Compact visual legend for the 3 star types
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StarLegendDot(color = NeonCyan, label = stringResource(R.string.legend_standard))
                StarLegendDot(color = PulseRed, label = stringResource(R.string.legend_unstable))
                StarLegendDot(color = SolarGold, label = stringResource(R.string.legend_golden))
            }
        }

        // Bottom CTA Dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = SurfaceGlass.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, SurfaceBorderGlow.copy(alpha = 0.45f)),
            ) {
                Text(
                    text = stringResource(R.string.menu_tip),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StarWhite.copy(alpha = 0.92f),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            NeonPrimaryButton(
                text = stringResource(R.string.menu_start_button),
                icon = Icons.Rounded.RocketLaunch,
                onClick = onStartGame,
                testTag = "start_game_button",
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun PausedOverlay(
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onReturnMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SpaceVoidTop.copy(alpha = 0.68f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = SurfaceGlassElevated,
            border = BorderStroke(1.dp, SurfaceBorderGlow.copy(alpha = 0.6f)),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.pause_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = StarWhite,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.pause_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StarMuted,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(24.dp))

                NeonPrimaryButton(
                    text = stringResource(R.string.pause_resume_button),
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onResume,
                    testTag = "pause_resume_button",
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onRestart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("pause_restart_button"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = NeonCyanLight,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.pause_restart_button),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = onReturnMenu,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pause_menu_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = null,
                        tint = StarMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.pause_menu_button),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StarMuted,
                    )
                }
            }
        }
    }
}

@Composable
fun GameOverOverlay(
    hud: HudUiState,
    onRetry: () -> Unit,
    onReturnMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reasonText = when (hud.gameOverReason) {
        GameOverReason.CORE_COLLISION -> stringResource(R.string.gameover_reason_core)
        GameOverReason.SUPERNOVA -> stringResource(R.string.gameover_reason_supernova)
        GameOverReason.OUT_OF_BOUNDS, null -> stringResource(R.string.gameover_reason_void)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SpaceVoidTop.copy(alpha = 0.72f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = SurfaceGlassElevated,
            border = BorderStroke(
                width = 1.2.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        if (hud.isNewBest) SolarGold.copy(alpha = 0.85f) else PulseCoral.copy(alpha = 0.65f),
                        SurfaceBorderGlow.copy(alpha = 0.35f),
                    ),
                ),
            ),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Reason pill
                Surface(
                    shape = RoundedCornerShape(50),
                    color = PulseRed.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, PulseRed.copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = reasonText,
                        style = MaterialTheme.typography.labelMedium,
                        color = PulseCoral,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(R.string.gameover_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = StarWhite,
                )

                Spacer(modifier = Modifier.height(20.dp))

                // NEW BEST badge when record broken
                if (hud.isNewBest) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SolarGold.copy(alpha = 0.18f),
                        border = BorderStroke(1.2.dp, SolarGold),
                        modifier = Modifier.testTag("gameover_new_best_badge"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = SolarGold,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.gameover_new_best_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = SolarGold,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Final Score & Best comparison card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = SpaceVoidTop.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, SurfaceBorderGlow.copy(alpha = 0.3f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.gameover_score_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = StarMuted,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = hud.score.toString(),
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = StarWhite,
                                modifier = Modifier.testTag("gameover_final_score"),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(46.dp)
                                .background(SurfaceBorderGlow.copy(alpha = 0.35f)),
                        )

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.gameover_best_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = StarMuted,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = hud.bestScore.toString(),
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = SolarGold,
                                modifier = Modifier.testTag("gameover_best_score"),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                NeonPrimaryButton(
                    text = stringResource(R.string.gameover_retry_button),
                    icon = Icons.Rounded.Refresh,
                    onClick = onRetry,
                    testTag = "retry_game_button",
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = onReturnMenu,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gameover_menu_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = null,
                        tint = StarMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.gameover_menu_button),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StarMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun StarLegendDot(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = StarWhite.copy(alpha = 0.78f),
        )
    }
}

@Composable
private fun GlassIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    testTag: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    // Keep IconButton unsized so Material 3 preserves the 48.dp minimum touch target
    IconButton(
        onClick = onClick,
        modifier = modifier
            .testTag(testTag)
            .semantics { this.contentDescription = contentDescription },
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(SurfaceGlass.copy(alpha = 0.78f))
                .border(1.dp, SurfaceBorderGlow.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
private fun NeonPrimaryButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val gradient = Brush.horizontalGradient(
        colors = listOf(NeonCyan, NeonCyanLight, SolarGold),
    )
    Button(
        onClick = onClick,
        modifier = modifier
            .height(56.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = DarkInk,
        ),
        contentPadding = PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(gradient, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = DarkInk,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = DarkInk,
                )
            }
        }
    }
}
