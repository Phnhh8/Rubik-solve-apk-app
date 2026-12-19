package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.puzzle.PuzzleConstants
import com.example.puzzle.PuzzleType
import com.example.puzzle.SolutionPhase
import com.example.ui.theme.AppColors
import com.example.ui.theme.JetBrainsMono
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SolutionPlayer(
    puzzle: PuzzleType,
    moves: List<String>,
    phases: List<SolutionPhase>,
    currentStep: Int,
    isPlaying: Boolean,
    speedMultiplier: Float,
    onTogglePlay: () -> Unit,
    onStepForward: () -> Unit,
    onStepBackward: () -> Unit,
    onJumpToStep: (Int) -> Unit,
    onSelectMove: (Int) -> Unit,
    onChangeSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = moves.size
    val isFinished = total > 0 && currentStep >= total
    val displayIdx = if (currentStep > 0) currentStep - 1 else 0
    val activeMove = if (total > 0 && !isFinished) moves[displayIdx] else null
    val nextMoveHint = if (currentStep in 1 until total) moves[currentStep] else null
    val progress = if (total > 0) (currentStep.toFloat() / total).coerceIn(0f, 1f) else 1f
    val progressPct = (progress * 100f).roundToInt()

    val descriptions = remember(puzzle, moves) {
        moves.map { PuzzleConstants.describeMoveFallback(puzzle, it) }
    }
    val activePhaseIdx = remember(displayIdx, isFinished, phases) {
        if (phases.isEmpty()) -1
        else if (isFinished) phases.lastIndex
        else phases.indexOfFirst { displayIdx >= it.start && displayIdx < it.start + it.count }
    }
    val activePhase = phases.getOrNull(activePhaseIdx)

    val rowState = rememberLazyListState()
    LaunchedEffect(currentStep) {
        if (currentStep in 1..total) {
            rowState.animateScrollToItem((currentStep - 1).coerceAtLeast(0))
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HorizontalDivider(color = AppColors.Slate200)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Step-by-step solution",
                    style = MaterialTheme.typography.titleSmall,
                    color = AppColors.Slate900,
                )
                Text(
                    text = "· $total ${if (total == 1) "move" else "moves"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Slate500,
                )
            }
            Text(
                text = "$currentStep/$total ($progressPct%)",
                fontFamily = JetBrainsMono,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.Blue700,
            )
        }

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = AppColors.Blue600,
            trackColor = AppColors.Slate200,
        )

        if (phases.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                phases.forEachIndexed { idx, phase ->
                    val active = !isFinished && idx == activePhaseIdx
                    val completed = isFinished || currentStep >= phase.start + phase.count
                    Surface(
                        onClick = { onJumpToStep(phase.start) },
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                            active -> AppColors.Slate900
                            completed -> AppColors.Emerald50
                            else -> AppColors.Slate50
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                active -> AppColors.Slate900
                                completed -> AppColors.Emerald200
                                else -> AppColors.Slate200
                            },
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${idx + 1}. ${phase.name} (${phase.count})",
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    active -> Color.White
                                    completed -> AppColors.Emerald800
                                    else -> AppColors.Slate700
                                },
                            )
                        }
                    }
                }
            }
        }

        if (isFinished) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AppColors.Emerald50,
                border = BorderStroke(1.dp, AppColors.Emerald200),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = AppColors.Emerald600,
                        modifier = Modifier.size(26.dp),
                    )
                    Column {
                        Text(
                            text = "Complete! The puzzle is solved.",
                            style = MaterialTheme.typography.titleSmall,
                            color = AppColors.Emerald900,
                        )
                        Text(
                            text = "Tap Replay or any phase or move below to inspect.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Emerald700,
                        )
                    }
                }
            }
        } else if (activeMove != null) {
            val isCCW = activeMove.endsWith("'")
            val isDouble = puzzle == PuzzleType.HELICOPTER || activeMove.endsWith("2") || activeMove.endsWith("2'")
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AppColors.Slate900,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(min = 54.dp)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDouble) AppColors.Sky600 else AppColors.Orange500)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (isCCW) Icons.Filled.RotateLeft else Icons.Filled.RotateRight,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = activeMove,
                                fontFamily = JetBrainsMono,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = buildString {
                                if (currentStep == 0) append("Next up: Step 1 / $total")
                                else {
                                    append("Step $currentStep / $total")
                                    if (nextMoveHint != null) append(" · Next: $nextMoveHint")
                                }
                                if (activePhase != null) append(" · ${activePhase.name}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate300,
                        )
                        Text(
                            text = descriptions[displayIdx],
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        // Transport Controls (all >=48.dp touch targets)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { onJumpToStep(0) },
                enabled = currentStep > 0,
                modifier = Modifier.testTag("player_restart_button"),
            ) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = stringResource(R.string.cd_restart))
            }
            IconButton(
                onClick = onStepBackward,
                enabled = currentStep > 0,
                modifier = Modifier.testTag("player_prev_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.cd_prev_step))
            }
            Button(
                onClick = onTogglePlay,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Blue600),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 6.dp)
                    .testTag("player_play_pause_button"),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.cd_play_pause),
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = when {
                        isPlaying -> " Pause"
                        isFinished -> " Replay"
                        else -> " Autoplay"
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            IconButton(
                onClick = onStepForward,
                enabled = !isFinished,
                modifier = Modifier.testTag("player_next_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.cd_next_step))
            }
            IconButton(
                onClick = { onJumpToStep(total) },
                enabled = !isFinished,
                modifier = Modifier.testTag("player_end_button"),
            ) {
                Icon(Icons.Filled.SkipNext, contentDescription = stringResource(R.string.cd_jump_end))
            }
        }

        // Speed slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Speed", style = MaterialTheme.typography.labelMedium, color = AppColors.Slate600)
            Slider(
                value = speedMultiplier,
                onValueChange = onChangeSpeed,
                valueRange = 0.5f..3.0f,
                steps = 9,
                colors = SliderDefaults.colors(
                    thumbColor = AppColors.Blue600,
                    activeTrackColor = AppColors.Blue600,
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("player_speed_slider"),
            )
            Text(
                text = String.format("%.2fx", speedMultiplier).replace(".00x", ".0x"),
                fontFamily = JetBrainsMono,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = AppColors.Slate900,
            )
        }

        // Scrollable move chip strip
        LazyRow(
            state = rowState,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            itemsIndexed(moves) { idx, move ->
                val isCurrent = currentStep > 0 && idx == currentStep - 1
                val isCompleted = currentStep > 0 && idx < currentStep - 1
                Surface(
                    onClick = { onSelectMove(idx) },
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        isCurrent -> AppColors.Blue600
                        isCompleted -> AppColors.Slate100
                        else -> Color.White
                    },
                    border = if (!isCurrent && !isCompleted) BorderStroke(1.dp, AppColors.Slate200) else null,
                    modifier = Modifier
                        .widthIn(min = 48.dp)
                        .heightIn(min = 48.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = move,
                            fontFamily = JetBrainsMono,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isCurrent -> Color.White
                                isCompleted -> AppColors.Slate400
                                else -> AppColors.Slate800
                            },
                        )
                    }
                }
            }
        }
    }
}
