package com.example.ui.net

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoFixOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puzzle.MegaminxGeomData
import com.example.puzzle.PuzzleConstants
import com.example.puzzle.PuzzleGeometries
import com.example.puzzle.PuzzleType
import com.example.puzzle.Vec2
import com.example.ui.theme.AppColors
import com.example.ui.theme.JetBrainsMono
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class HitPoly2D(
    val index: Int,
    val points: List<Offset>,
    val locked: Boolean,
)

private fun pointInPoly2D(pt: Offset, poly: List<Offset>): Boolean {
    var inside = false
    var j = poly.size - 1
    for (i in poly.indices) {
        val pi = poly[i]
        val pj = poly[j]
        val hit = ((pi.y > pt.y) != (pj.y > pt.y)) &&
            (pt.x < (pj.x - pi.x) * (pt.y - pi.y) / (pj.y - pi.y + 1e-6f) + pi.x)
        if (hit) inside = !inside
        j = i
    }
    return inside
}

private data class CubeNetFace(val face: String, val faceIdx: Int, val row: Int, val col: Int, val shortLabel: String)

private val CUBE_NET_FACES = listOf(
    CubeNetFace("U", 0, 0, 1, "Top"),
    CubeNetFace("L", 4, 1, 0, "Left"),
    CubeNetFace("F", 2, 1, 1, "Front"),
    CubeNetFace("R", 1, 1, 2, "Right"),
    CubeNetFace("B", 5, 1, 3, "Back"),
    CubeNetFace("D", 3, 2, 1, "Bottom"),
)

private data class Mega2DFacePlaced(
    val face: String,
    val faceIdx: Int,
    val cx: Float,
    val cy: Float,
    val outer: List<Vec2>,
    val stickers: List<List<Vec2>>,
)

private fun buildMegaminxNetLayout(geom: MegaminxGeomData): List<Mega2DFacePlaced> {
    val gU = geom.faces["U"] ?: return emptyList()
    val apothem = hypot(
        (gU.vertices2D[0].x + gU.vertices2D[1].x) / 2f,
        (gU.vertices2D[0].y + gU.vertices2D[1].y) / 2f,
    )
    val scale = 88f
    val pentShrink = 0.96f
    val stickerShrink = 0.85f

    fun place(face: String, cx: Float, cy: Float, rot: Float): Mega2DFacePlaced {
        val fg = geom.faces[face]!!
        val c = cos(rot); val s = sin(rot)
        fun toSvg(lx: Float, ly: Float, sf: Float = 1f): Vec2 {
            val sx = lx * sf; val sy = ly * sf
            val rx = sx * c - sy * s + cx
            val ry = sx * s + sy * c + cy
            return Vec2(rx * scale, -ry * scale)
        }
        val outer = fg.vertices2D.map { toSvg(it.x, it.y, pentShrink) }
        val stPolys = fg.stickerPolygons2D.map { poly ->
            val mx = poly.sumOf { it.x.toDouble() }.toFloat() / poly.size
            val my = poly.sumOf { it.y.toDouble() }.toFloat() / poly.size
            poly.map { p -> toSvg(mx + (p.x - mx) * stickerShrink, my + (p.y - my) * stickerShrink, pentShrink) }
        }
        return Mega2DFacePlaced(face, geom.faceOrder.indexOf(face), cx * scale, -cy * scale, outer, stPolys)
    }

    fun edgeDir(face: String, e: Int): Float {
        val v = geom.faces[face]!!.vertices2D
        val mx = (v[e].x + v[(e + 1) % 5].x) / 2f
        val my = (v[e].y + v[(e + 1) % 5].y) / 2f
        return atan2(my, mx)
    }

    val out = mutableListOf<Mega2DFacePlaced>()
    fun addFlower(centerFace: String, ox: Float, oy: Float) {
        out.add(place(centerFace, ox, oy, 0f))
        val gc = geom.faces[centerFace]!!
        for (e in 0 until 5) {
            val nbr = gc.neighborsCW[e]
            val angOut = edgeDir(centerFace, e)
            val dist = apothem * 2.04f
            val nx = ox + cos(angOut) * dist
            val ny = oy + sin(angOut) * dist
            val gn = geom.faces[nbr]!!
            val backEdge = gn.neighborsCW.indexOf(centerFace)
            val angBack = edgeDir(nbr, backEdge)
            val rot = angOut + PI.toFloat() - angBack
            out.add(place(nbr, nx, ny, rot))
        }
    }
    addFlower("U", -2.35f, 0f)
    addFlower("D", 2.35f, 0f)
    return out
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PuzzleNet2D(
    puzzle: PuzzleType,
    stickers: List<String>,
    geometries: PuzzleGeometries?,
    selectedColor: String,
    disabled: Boolean,
    onSelectColor: (String) -> Unit,
    onPaintSticker: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = remember(puzzle) { PuzzleConstants.paletteFor(puzzle) }
    val faceOrder = remember(puzzle) { PuzzleConstants.faceOrderFor(puzzle) }
    val locked = remember(puzzle) { PuzzleConstants.lockedIndicesFor(puzzle) }

    val counts = remember(stickers, puzzle) {
        val map = mutableMapOf<String, Int>()
        for (f in faceOrder) map[f] = 0
        for (s in stickers) if (s != "X" && s in map) map[s] = (map[s] ?: 0) + 1
        map
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Section 1: Color Palette
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "1. Choose a color (${faceOrder.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = AppColors.Slate900,
                )
                Text(
                    text = "Tap net or 3D model",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Slate500,
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                maxItemsInEachRow = if (faceOrder.size == 4) 4 else if (faceOrder.size == 12) 4 else 3,
            ) {
                val weight = if (faceOrder.size == 4) 0.23f else if (faceOrder.size == 12) 0.23f else 0.31f
                for (face in faceOrder) {
                    val meta = palette[face] ?: continue
                    val count = counts[face] ?: 0
                    val isExact = count == puzzle.perColorCount
                    val isSelected = selectedColor == face
                    Surface(
                        onClick = { if (!disabled) onSelectColor(face) },
                        enabled = !disabled,
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) AppColors.Slate900 else Color.White,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) AppColors.Slate900 else AppColors.Slate200,
                        ),
                        modifier = Modifier
                            .weight(weight)
                            .heightIn(min = 52.dp)
                            .testTag("palette_color_$face"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(meta.color)
                                    .border(1.dp, meta.borderColor, RoundedCornerShape(6.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected ${meta.name}",
                                        tint = meta.textOnColor,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = meta.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) Color.White else AppColors.Slate800,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "$count/${puzzle.perColorCount}",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = when {
                                        isSelected -> AppColors.Slate300
                                        isExact -> AppColors.Emerald700
                                        else -> AppColors.Amber700
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = { if (!disabled) onSelectColor("X") },
                    enabled = !disabled,
                    shape = RoundedCornerShape(8.dp),
                    color = if (selectedColor == "X") AppColors.Slate900 else Color.White,
                    border = BorderStroke(1.dp, if (selectedColor == "X") AppColors.Slate900 else AppColors.Slate200),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("palette_eraser"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoFixOff,
                            contentDescription = "Color eraser",
                            tint = if (selectedColor == "X") Color.White else AppColors.Slate600,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Color eraser",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selectedColor == "X") Color.White else AppColors.Slate700,
                        )
                    }
                }

                val lockHint = when (puzzle) {
                    PuzzleType.CUBE_2X2 -> "Fixed DBL anchor"
                    PuzzleType.CUBE_4X4, PuzzleType.CUBE_6X6 -> "No fixed centers"
                    PuzzleType.PYRAMINX, PuzzleType.HELICOPTER -> "All stickers editable"
                    PuzzleType.MEGAMINX -> "12 fixed centers"
                    else -> "6 fixed centers"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (locked.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = AppColors.Slate400,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = lockHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Slate500,
                    )
                }
            }
        }

        // Section 2: Interactive 2D Unfolded Net
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "2. 2D Unfolded Net",
                    style = MaterialTheme.typography.titleSmall,
                    color = AppColors.Slate900,
                )
                Text(
                    text = "Tap or drag to paint",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Slate500,
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AppColors.Slate100,
                border = BorderStroke(1.dp, AppColors.Slate200),
                modifier = Modifier.fillMaxWidth(),
            ) {
                InteractiveNetCanvas(
                    puzzle = puzzle,
                    stickers = stickers,
                    geometries = geometries,
                    locked = locked,
                    disabled = disabled,
                    onPaintSticker = onPaintSticker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                        .aspectRatio(
                            when (puzzle) {
                                PuzzleType.MEGAMINX -> 1.85f
                                PuzzleType.PYRAMINX -> 1.18f
                                else -> 1.28f
                            },
                        )
                        .testTag("puzzle_net_2d_canvas"),
                )
            }
        }
    }
}

@Composable
private fun InteractiveNetCanvas(
    puzzle: PuzzleType,
    stickers: List<String>,
    geometries: PuzzleGeometries?,
    locked: Set<Int>,
    disabled: Boolean,
    onPaintSticker: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var hitPolys by remember { mutableStateOf<List<HitPoly2D>>(emptyList()) }
    var lastPaintedIdx by remember { mutableIntStateOf(-1) }

    val megaLayout = remember(geometries?.megaminx) {
        geometries?.megaminx?.let { buildMegaminxNetLayout(it) } ?: emptyList()
    }

    Canvas(
        modifier = modifier
            .pointerInput(disabled) {
                detectTapGestures { pos ->
                    if (disabled) return@detectTapGestures
                    val hit = hitPolys.firstOrNull { !it.locked && pointInPoly2D(pos, it.points) }
                    if (hit != null) onPaintSticker(hit.index)
                }
            }
            .pointerInput(disabled) {
                detectDragGestures(
                    onDragStart = { pos ->
                        if (disabled) return@detectDragGestures
                        lastPaintedIdx = -1
                        val hit = hitPolys.firstOrNull { !it.locked && pointInPoly2D(pos, it.points) }
                        if (hit != null) {
                            lastPaintedIdx = hit.index
                            onPaintSticker(hit.index)
                        }
                    },
                    onDrag = { change, _ ->
                        if (disabled) return@detectDragGestures
                        val hit = hitPolys.firstOrNull { !it.locked && pointInPoly2D(change.position, it.points) }
                        if (hit != null && hit.index != lastPaintedIdx) {
                            change.consume()
                            lastPaintedIdx = hit.index
                            onPaintSticker(hit.index)
                        }
                    },
                    onDragEnd = { lastPaintedIdx = -1 },
                    onDragCancel = { lastPaintedIdx = -1 },
                )
            },
    ) {
        val w = size.width
        val h = size.height
        val newHits = ArrayList<HitPoly2D>(stickers.size)
        val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            color = android.graphics.Color.rgb(100, 116, 139)
            textSize = (w * 0.030f).coerceIn(18f, 28f)
            isFakeBoldText = true
        }
        val lockPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }

        when {
            puzzle == PuzzleType.MEGAMINX && megaLayout.isNotEmpty() -> {
                val scale = minOf(w / 836f, h / 432f)
                val ox = w / 2f
                val oy = h / 2f
                val path = Path()
                for (face in megaLayout) {
                    path.reset()
                    face.outer.forEachIndexed { idx, p ->
                        val sx = ox + p.x * scale
                        val sy = oy + p.y * scale
                        if (idx == 0) path.moveTo(sx, sy) else path.lineTo(sx, sy)
                    }
                    path.close()
                    drawPath(path, color = AppColors.Slate900)

                    face.stickers.forEachIndexed { localIdx, poly ->
                        val sIdx = face.faceIdx * 11 + localIdx
                        val pts = poly.map { Offset(ox + it.x * scale, oy + it.y * scale) }
                        val isLocked = sIdx in locked
                        newHits.add(HitPoly2D(sIdx, pts, isLocked))
                        path.reset()
                        pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
                        path.close()
                        val col = stickers.getOrNull(sIdx) ?: "X"
                        drawPath(path, color = PuzzleConstants.colorForSticker(puzzle, col))
                        drawPath(path, color = Color(0x330F172A), style = Stroke(width = 0.8f, join = StrokeJoin.Round))
                    }
                    lockPaint.textSize = (scale * 22f).coerceIn(15f, 24f)
                    lockPaint.color = if (face.face == "U" || face.face == "D" || face.face == "DB" || face.face == "DR" || face.face == "DBL") {
                        android.graphics.Color.rgb(15, 23, 42)
                    } else {
                        android.graphics.Color.WHITE
                    }
                    val fm = lockPaint.fontMetrics
                    drawContext.canvas.nativeCanvas.drawText(
                        face.face,
                        ox + face.cx * scale,
                        oy + face.cy * scale - (fm.ascent + fm.descent) / 2f,
                        lockPaint,
                    )
                }
            }

            puzzle == PuzzleType.PYRAMINX -> {
                val scale = minOf(w / 312f, h / 272f)
                val ox = (w - 312f * scale) / 2f - 24f * scale
                val oy = (h - 272f * scale) / 2f - 8f * scale
                val subTriUv = listOf(
                    listOf(0f to 0f, 1f / 3f to 0f, 0f to 1f / 3f),
                    listOf(1f / 3f to 0f, 2f / 3f to 0f, 1f / 3f to 1f / 3f),
                    listOf(1f / 3f to 0f, 1f / 3f to 1f / 3f, 0f to 1f / 3f),
                    listOf(0f to 1f / 3f, 1f / 3f to 1f / 3f, 0f to 2f / 3f),
                    listOf(2f / 3f to 0f, 1f to 0f, 2f / 3f to 1f / 3f),
                    listOf(2f / 3f to 0f, 2f / 3f to 1f / 3f, 1f / 3f to 1f / 3f),
                    listOf(1f / 3f to 1f / 3f, 2f / 3f to 1f / 3f, 1f / 3f to 2f / 3f),
                    listOf(1f / 3f to 1f / 3f, 1f / 3f to 2f / 3f, 0f to 2f / 3f),
                    listOf(0f to 2f / 3f, 1f / 3f to 2f / 3f, 0f to 1f),
                )
                val faces = listOf(
                    Triple("F", Triple(Offset(180f, 20f), Offset(110f, 141.24f), Offset(250f, 141.24f)), Offset(180f, 102f)),
                    Triple("R", Triple(Offset(180f, 20f), Offset(250f, 141.24f), Offset(320f, 20f)), Offset(250f, 56f)),
                    Triple("L", Triple(Offset(180f, 20f), Offset(40f, 20f), Offset(110f, 141.24f)), Offset(110f, 56f)),
                    Triple("D", Triple(Offset(180f, 262.48f), Offset(110f, 141.24f), Offset(250f, 141.24f)), Offset(180f, 190f)),
                )
                val path = Path()
                faces.forEachIndexed { fIdx, (label, tri, lblPt) ->
                    val (a, b, c) = tri
                    path.reset()
                    path.moveTo(ox + a.x * scale, oy + a.y * scale)
                    path.lineTo(ox + b.x * scale, oy + b.y * scale)
                    path.lineTo(ox + c.x * scale, oy + c.y * scale)
                    path.close()
                    drawPath(path, color = AppColors.Slate900)
                    for (localIdx in 0 until 9) {
                        val sIdx = fIdx * 9 + localIdx
                        val rawPts = subTriUv[localIdx].map { (u, v) ->
                            Offset(
                                ox + ((1f - u - v) * a.x + u * b.x + v * c.x) * scale,
                                oy + ((1f - u - v) * a.y + u * b.y + v * c.y) * scale,
                            )
                        }
                        val cx = (rawPts[0].x + rawPts[1].x + rawPts[2].x) / 3f
                        val cy = (rawPts[0].y + rawPts[1].y + rawPts[2].y) / 3f
                        val inset = rawPts.map { Offset(cx + (it.x - cx) * 0.86f, cy + (it.y - cy) * 0.86f) }
                        newHits.add(HitPoly2D(sIdx, rawPts, false))
                        path.reset()
                        path.moveTo(inset[0].x, inset[0].y)
                        path.lineTo(inset[1].x, inset[1].y)
                        path.lineTo(inset[2].x, inset[2].y)
                        path.close()
                        val col = stickers.getOrNull(sIdx) ?: "X"
                        drawPath(path, color = PuzzleConstants.colorForSticker(puzzle, col))
                    }
                    labelPaint.color = android.graphics.Color.argb(180, 15, 23, 42)
                    drawContext.canvas.nativeCanvas.drawText(label, ox + lblPt.x * scale, oy + lblPt.y * scale, labelPaint)
                }
            }

            (puzzle == PuzzleType.GHOST || puzzle == PuzzleType.HELICOPTER) && geometries != null -> {
                val gap = minOf(w, h) * 0.032f
                val faceSize = minOf((w - gap * 3f) / 4f, (h - gap * 3f) / 3f - 10f)
                val gridW = faceSize * 4f + gap * 3f
                val gridH = (faceSize + 12f) * 3f + gap * 2f
                val startX = (w - gridW) / 2f
                val startY = (h - gridH) / 2f
                val path = Path()
                for (nf in CUBE_NET_FACES) {
                    val fx = startX + nf.col * (faceSize + gap)
                    val fy = startY + nf.row * (faceSize + 12f + gap)
                    drawRoundRect(
                        color = AppColors.Slate900,
                        topLeft = Offset(fx, fy),
                        size = Size(faceSize, faceSize),
                        cornerRadius = CornerRadius(6f, 6f),
                    )
                    val perFace = if (puzzle == PuzzleType.GHOST) 9 else 8
                    for (localIdx in 0 until perFace) {
                        val sIdx = nf.faceIdx * perFace + localIdx
                        val poly2D = if (puzzle == PuzzleType.GHOST) {
                            geometries.ghost.faceletsByIndex.getOrNull(sIdx)?.poly2D
                        } else {
                            geometries.helicopter.faceletsByIndex.getOrNull(sIdx)?.poly2D
                        } ?: continue
                        val absPts = poly2D.map { Offset(fx + it.x * faceSize, fy + it.y * faceSize) }
                        val cx = absPts.sumOf { it.x.toDouble() }.toFloat() / absPts.size
                        val cy = absPts.sumOf { it.y.toDouble() }.toFloat() / absPts.size
                        val inset = absPts.map { Offset(cx + (it.x - cx) * 0.87f, cy + (it.y - cy) * 0.87f) }
                        val isLocked = sIdx in locked
                        newHits.add(HitPoly2D(sIdx, absPts, isLocked))
                        path.reset()
                        inset.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
                        path.close()
                        val col = stickers.getOrNull(sIdx) ?: "X"
                        drawPath(path, color = PuzzleConstants.colorForSticker(puzzle, col))
                    }
                    labelPaint.textSize = (faceSize * 0.16f).coerceIn(14f, 22f)
                    labelPaint.color = android.graphics.Color.rgb(100, 116, 139)
                    drawContext.canvas.nativeCanvas.drawText(
                        nf.shortLabel,
                        fx + faceSize / 2f,
                        fy + faceSize + labelPaint.textSize * 0.95f,
                        labelPaint,
                    )
                }
            }

            puzzle == PuzzleType.MEGAMINX || puzzle == PuzzleType.GHOST || puzzle == PuzzleType.HELICOPTER -> {
                val loadingPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = android.graphics.Paint.Align.CENTER
                    color = android.graphics.Color.rgb(71, 85, 105)
                    textSize = (minOf(w, h) * 0.055f).coerceIn(22f, 34f)
                    isFakeBoldText = true
                }
                val fm = loadingPaint.fontMetrics
                drawContext.canvas.nativeCanvas.drawText(
                    "Loading ${puzzle.label} net…",
                    w / 2f,
                    h / 2f - (fm.ascent + fm.descent) / 2f,
                    loadingPaint,
                )
            }

            else -> {
                // Standard NxN cube unfolded cross net (2x2..7x7)
                val n = puzzle.nxnSize() ?: 3
                val perFace = n * n
                val gap = minOf(w, h) * 0.032f
                val faceSize = minOf((w - gap * 3f) / 4f, (h - gap * 3f) / 3f - 10f)
                val gridW = faceSize * 4f + gap * 3f
                val gridH = (faceSize + 12f) * 3f + gap * 2f
                val startX = (w - gridW) / 2f
                val startY = (h - gridH) / 2f
                val cellGap = if (n >= 5) 2.2f else 3.2f
                val pad = 4.5f
                val cell = (faceSize - pad * 2f - cellGap * (n - 1)) / n
                val cornerR = if (n >= 5) 2.5f else 5f

                for (nf in CUBE_NET_FACES) {
                    val fx = startX + nf.col * (faceSize + gap)
                    val fy = startY + nf.row * (faceSize + 12f + gap)
                    drawRoundRect(
                        color = AppColors.Slate900,
                        topLeft = Offset(fx, fy),
                        size = Size(faceSize, faceSize),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                    for (r in 0 until n) {
                        for (c in 0 until n) {
                            val sIdx = nf.faceIdx * perFace + r * n + c
                            val lx = fx + pad + c * (cell + cellGap)
                            val ly = fy + pad + r * (cell + cellGap)
                            val rectPts = listOf(
                                Offset(lx, ly),
                                Offset(lx + cell, ly),
                                Offset(lx + cell, ly + cell),
                                Offset(lx, ly + cell),
                            )
                            val isLocked = sIdx in locked
                            newHits.add(HitPoly2D(sIdx, rectPts, isLocked))
                            val col = stickers.getOrNull(sIdx) ?: "X"
                            drawRoundRect(
                                color = PuzzleConstants.colorForSticker(puzzle, col),
                                topLeft = Offset(lx, ly),
                                size = Size(cell, cell),
                                cornerRadius = CornerRadius(cornerR, cornerR),
                            )
                            if (isLocked) {
                                val textCol = PuzzleConstants.paletteFor(puzzle)[col]?.textOnColor ?: AppColors.Slate900
                                lockPaint.color = android.graphics.Color.argb(
                                    210,
                                    (textCol.red * 255).toInt(),
                                    (textCol.green * 255).toInt(),
                                    (textCol.blue * 255).toInt(),
                                )
                                lockPaint.textSize = (cell * 0.56f).coerceIn(10f, 20f)
                                val fm = lockPaint.fontMetrics
                                drawContext.canvas.nativeCanvas.drawText(
                                    if (puzzle == PuzzleType.CUBE_2X2) "●" else nf.face,
                                    lx + cell / 2f,
                                    ly + cell / 2f - (fm.ascent + fm.descent) / 2f,
                                    lockPaint,
                                )
                            }
                        }
                    }
                    labelPaint.textSize = (faceSize * 0.16f).coerceIn(14f, 22f)
                    labelPaint.color = android.graphics.Color.rgb(100, 116, 139)
                    drawContext.canvas.nativeCanvas.drawText(
                        nf.shortLabel,
                        fx + faceSize / 2f,
                        fy + faceSize + labelPaint.textSize * 0.95f,
                        labelPaint,
                    )
                }
            }
        }
        hitPolys = newHits
    }
}
