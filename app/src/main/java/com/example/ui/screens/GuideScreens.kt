package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puzzle.PuzzleConstants
import com.example.puzzle.PuzzlePattern
import com.example.puzzle.PuzzleType
import com.example.ui.theme.AppColors
import com.example.ui.theme.JetBrainsMono

@Composable
fun PatternsScreen(
    puzzle: PuzzleType,
    onApplyPattern: (PuzzlePattern) -> Unit,
    modifier: Modifier = Modifier,
) {
    val patterns = PuzzleConstants.DEFAULT_PATTERNS[puzzle] ?: emptyList()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Famous ${puzzle.label} Patterns",
            style = MaterialTheme.typography.headlineSmall,
            color = AppColors.Slate900,
        )
        Text(
            text = "Tap any classic pattern to load it onto the 3D puzzle, then tap Solve to preview the step-by-step solution back to solved.",
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.Slate600,
        )

        for (pattern in patterns) {
            Surface(
                onClick = { onApplyPattern(pattern) },
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                border = BorderStroke(1.dp, AppColors.Slate200),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = pattern.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = AppColors.Slate900,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Apply ${pattern.name}",
                            tint = AppColors.Blue600,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = pattern.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.Slate600,
                    )
                    HorizontalDivider(color = AppColors.Slate100)
                    Text(
                        text = pattern.moves.joinToString(" "),
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = AppColors.Slate500,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotationScreen(
    puzzle: PuzzleType,
    onDemoMove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Standard ${puzzle.label} Notation",
            style = MaterialTheme.typography.headlineSmall,
            color = AppColors.Slate900,
        )
        Text(
            text = when (puzzle) {
                PuzzleType.PYRAMINX -> "Tap any button below to preview a 120° rotation on the 3D Pyraminx. Apostrophe (') denotes counter-clockwise."
                PuzzleType.MEGAMINX -> "Each turn rotates a pentagonal face by 72° (or 144° with suffix 2). Apostrophe (') denotes counter-clockwise."
                PuzzleType.GHOST -> "Ghost Cube turns around 3 tilted diagonal 3x3 axes (U, R, F, D, L, B), shape-shifting on every 90° turn."
                PuzzleType.HELICOPTER -> "Helicopter Cube turns 180° around 12 edge axes (UF–DL), swapping 2 corners and 4 center petals."
                PuzzleType.CUBE_4X4, PuzzleType.CUBE_5X5 -> "Supports outer faces (U–B), 2-layer wide turns (Uw), and inner slices (2U, 2R…)."
                PuzzleType.CUBE_6X6, PuzzleType.CUBE_7X7 -> "Supports outer faces, 2-wide (Uw), 3-wide (3Uw), and inner slices (2U, 3U…)."
                else -> "Tap any notation button below to preview the rotation on the 3D model. Apostrophe (') means counter-clockwise, and 2 means 180°."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.Slate600,
        )

        when (puzzle) {
            PuzzleType.HELICOPTER -> {
                val groups = listOf(
                    Triple("Top-Layer Edges (U)", "180° turns between Top (U) and side faces.", listOf("UF", "UR", "UB", "UL")),
                    Triple("Middle-Belt Edges", "180° turns around the 4 vertical side edges.", listOf("FR", "FL", "BR", "BL")),
                    Triple("Bottom-Layer Edges (D)", "180° turns between Bottom (D) and side faces.", listOf("DF", "DR", "DB", "DL")),
                )
                for ((title, desc, moves) in groups) {
                    NotationCard(title, desc, null, null, moves, onDemoMove)
                }
            }
            PuzzleType.MEGAMINX -> {
                for (face in PuzzleConstants.MEGAMINX_FACE_ORDER) {
                    val meta = PuzzleConstants.MEGAMINX_PALETTE[face] ?: continue
                    NotationCard(
                        title = meta.faceLabel,
                        desc = meta.name,
                        swatch = meta.color,
                        swatchBorder = meta.borderColor,
                        demoMoves = listOf(face, "$face'", "${face}2", "${face}2'"),
                        onDemoMove = onDemoMove,
                    )
                }
            }
            PuzzleType.PYRAMINX -> {
                val items = listOf(
                    Triple("U", "Top Vertex (U / u)", "Uppercase U turns the full top layer; lowercase u rotates only the tip 120°."),
                    Triple("L", "Left Vertex (L / l)", "Uppercase L turns the full left layer; lowercase l rotates only the tip 120°."),
                    Triple("R", "Right Vertex (R / r)", "Uppercase R turns the full right layer; lowercase r rotates only the tip 120°."),
                    Triple("B", "Back Vertex (B / b)", "Uppercase B turns the full back layer; lowercase b rotates only the tip 120°."),
                )
                for ((v, title, desc) in items) {
                    val tip = v.lowercase()
                    NotationCard(title, desc, null, null, listOf(v, "$v'", tip, "$tip'"), onDemoMove)
                }
            }
            else -> {
                val items = listOf(
                    Triple("U", "Top Face (Up)", "Looking from above, rotate 90° clockwise."),
                    Triple("D", "Bottom Face (Down)", "Looking from below, rotate 90° clockwise."),
                    Triple("R", "Right Face (Right)", "Looking straight at the right side, rotate 90° clockwise."),
                    Triple("L", "Left Face (Left)", "Looking straight at the left side, rotate 90° clockwise."),
                    Triple("F", "Front Face (Front)", "Looking straight at the front, rotate 90° clockwise."),
                    Triple("B", "Back Face (Back)", "Looking straight at the back, rotate 90° clockwise."),
                )
                for ((face, title, desc) in items) {
                    val meta = PuzzleConstants.CUBE_PALETTE[face]!!
                    val demos = when (puzzle) {
                        PuzzleType.CUBE_4X4, PuzzleType.CUBE_5X5 -> listOf(face, "$face'", "${face}w", "2$face")
                        PuzzleType.CUBE_6X6, PuzzleType.CUBE_7X7 -> listOf(face, "${face}w", "3${face}w", "2$face", "3$face")
                        else -> listOf(face, "$face'", "${face}2")
                    }
                    NotationCard(title, desc, meta.color, meta.borderColor, demos, onDemoMove)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotationCard(
    title: String,
    desc: String,
    swatch: Color?,
    swatchBorder: Color?,
    demoMoves: List<String>,
    onDemoMove: (String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (swatch != null && swatchBorder != null) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(swatch)
                            .border(1.dp, swatchBorder, RoundedCornerShape(6.dp)),
                    )
                }
                Column {
                    Text(text = title, style = MaterialTheme.typography.titleSmall, color = AppColors.Slate900)
                    Text(text = desc, style = MaterialTheme.typography.bodySmall, color = AppColors.Slate600)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (mv in demoMoves) {
                    Surface(
                        onClick = { onDemoMove(mv) },
                        shape = RoundedCornerShape(8.dp),
                        color = AppColors.Slate50,
                        border = BorderStroke(1.dp, AppColors.Slate200),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RotateRight,
                                contentDescription = null,
                                tint = AppColors.Slate700,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = mv,
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppColors.Slate900,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GuideScreen(
    puzzle: PuzzleType,
    modifier: Modifier = Modifier,
) {
    val step1Body = when (puzzle) {
        PuzzleType.PYRAMINX -> "Hold the Green face (F) toward you with the Yellow face (D) on the bottom to match the 3D model."
        PuzzleType.MEGAMINX -> "Place the White center (U) on top and the Green center (F) facing you to match all 12 faces on the 2D net."
        PuzzleType.CUBE_2X2 -> "Keep the Down-Back-Left (DBL) corner anchored with Yellow-Blue-Orange as the orientation reference."
        PuzzleType.CUBE_4X4, PuzzleType.CUBE_6X6 -> "The ${puzzle.label} has no fixed centers. Hold White on top (U) and Green in front (F) as your reference frame."
        PuzzleType.GHOST -> "Hold the Ghost Cube with the White tilted center (U) facing up and Green (F) facing front."
        PuzzleType.HELICOPTER -> "Hold the Helicopter Cube with White on top (U) and Green in front (F) to map all 48 triangles."
        else -> "Hold your cube with the White center on top (U) and the Green center facing toward you (F)."
    }

    val steps = listOf(
        Triple("01. ALIGN REFERENCE COLORS", "Match your puzzle's orientation", step1Body),
        Triple(
            "02. COLOR ALL ${puzzle.stickerCount} STICKERS",
            "Paint on the 2D net or 3D model",
            "Tap \"Clear to paint\" to start from blank stickers, choose a color from the palette, then tap or drag on the 2D net or tap directly on the 3D puzzle.",
        ),
        Triple(
            "03. FOLLOW STEP BY STEP",
            "Turn along with 3D animations",
            "Tap \"Solve ${puzzle.label}\". The offline solver validates physical solvability (corner twists, edge flips, parity) and generates a phased animated solution.",
        ),
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "How to Solve the ${puzzle.label} in 3 Steps",
            style = MaterialTheme.typography.headlineSmall,
            color = AppColors.Slate900,
        )
        Text(
            text = "Follow this workflow to input colors from your physical puzzle and step through the 3D solution.",
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.Slate600,
        )

        for ((tag, title, body) in steps) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                border = BorderStroke(1.dp, AppColors.Slate200),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = tag,
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.Blue600,
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = AppColors.Slate900,
                    )
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.Slate600,
                    )
                }
            }
        }
    }
}
