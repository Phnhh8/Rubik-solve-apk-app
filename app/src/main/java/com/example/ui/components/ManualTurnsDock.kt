package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puzzle.PuzzleConstants
import com.example.puzzle.PuzzleType
import com.example.puzzle.SliceModeNxN
import com.example.ui.theme.AppColors
import com.example.ui.theme.JetBrainsMono

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualTurnsDock(
    puzzle: PuzzleType,
    sliceModeNxN: SliceModeNxN,
    megaDoubleTurn: Boolean,
    disabled: Boolean,
    onSelectSliceMode: (SliceModeNxN) -> Unit,
    onToggleMegaDouble: (Boolean) -> Unit,
    onMove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = AppColors.Slate50,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Manual turns",
                    style = MaterialTheme.typography.labelLarge,
                    color = AppColors.Slate700,
                )
                Text(
                    text = when (puzzle) {
                        PuzzleType.PYRAMINX -> "Layers & tips · ' CCW"
                        PuzzleType.HELICOPTER -> "180° edge turns"
                        PuzzleType.MEGAMINX -> if (megaDoubleTurn) "144° double turns" else "72° turns"
                        else -> "CW / CCW (')"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Slate500,
                )
            }

            if (puzzle.isBigCube) {
                val modes = if (puzzle == PuzzleType.CUBE_6X6 || puzzle == PuzzleType.CUBE_7X7) {
                    SliceModeNxN.entries
                } else {
                    listOf(SliceModeNxN.OUTER, SliceModeNxN.WIDE, SliceModeNxN.INNER)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (mode in modes) {
                        val active = sliceModeNxN == mode
                        Surface(
                            onClick = { onSelectSliceMode(mode) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) AppColors.Slate900 else Color.White,
                            border = BorderStroke(1.dp, if (active) AppColors.Slate900 else AppColors.Slate200),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) Color.White else AppColors.Slate700,
                                )
                            }
                        }
                    }
                }
            } else if (puzzle == PuzzleType.MEGAMINX) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to "72° turn", true to "Double 144° (2)").forEach { (isDouble, label) ->
                        val active = megaDoubleTurn == isDouble
                        Surface(
                            onClick = { onToggleMegaDouble(isDouble) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) AppColors.Slate900 else Color.White,
                            border = BorderStroke(1.dp, if (active) AppColors.Slate900 else AppColors.Slate200),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) Color.White else AppColors.Slate700,
                                )
                            }
                        }
                    }
                }
            }

            when (puzzle) {
                PuzzleType.HELICOPTER -> {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        maxItemsInEachRow = 4,
                    ) {
                        for (mv in PuzzleConstants.HELICOPTER_MOVES) {
                            MoveChip(mv, disabled, Modifier.weight(1f)) { onMove(mv) }
                        }
                    }
                }
                PuzzleType.MEGAMINX -> {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        maxItemsInEachRow = 4,
                    ) {
                        for (face in PuzzleConstants.MEGAMINX_FACE_ORDER) {
                            val cw = if (megaDoubleTurn) "${face}2" else face
                            val ccw = if (megaDoubleTurn) "${face}2'" else "${face}'"
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                MoveChip(cw, disabled, Modifier.weight(1f)) { onMove(cw) }
                                MoveChip(ccw, disabled, Modifier.weight(1f), isAlt = true) { onMove(ccw) }
                            }
                        }
                    }
                }
                PuzzleType.PYRAMINX -> {
                    val bases = listOf("U", "L", "R", "B", "u", "l", "r", "b")
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        maxItemsInEachRow = 4,
                    ) {
                        for (base in bases) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MoveChip(base, disabled, Modifier.fillMaxWidth()) { onMove(base) }
                                MoveChip("$base'", disabled, Modifier.fillMaxWidth(), isAlt = true) { onMove("$base'") }
                            }
                        }
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        for (face in PuzzleConstants.CUBE_FACE_ORDER) {
                            val token = if (puzzle.isBigCube) {
                                when (sliceModeNxN) {
                                    SliceModeNxN.WIDE -> "${face}w"
                                    SliceModeNxN.WIDE3 -> "3${face}w"
                                    SliceModeNxN.INNER -> "2$face"
                                    SliceModeNxN.INNER3 -> "3$face"
                                    SliceModeNxN.OUTER -> face
                                }
                            } else {
                                face
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MoveChip(token, disabled, Modifier.fillMaxWidth()) { onMove(token) }
                                MoveChip("$token'", disabled, Modifier.fillMaxWidth(), isAlt = true) { onMove("$token'") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveChip(
    label: String,
    disabled: Boolean,
    modifier: Modifier = Modifier,
    isAlt: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = !disabled,
        shape = RoundedCornerShape(8.dp),
        color = if (isAlt) Color.White else AppColors.Slate100,
        border = BorderStroke(1.dp, AppColors.Slate200),
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = JetBrainsMono,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (disabled) AppColors.Slate400 else AppColors.Slate900,
            )
        }
    }
}
