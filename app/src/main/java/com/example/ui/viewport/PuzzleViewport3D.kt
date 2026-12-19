package com.example.ui.viewport

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import com.example.puzzle.AnimRequest
import com.example.puzzle.CameraPreset
import com.example.puzzle.GhostGeomData
import com.example.puzzle.HeliGeomData
import com.example.puzzle.MegaminxGeomData
import com.example.puzzle.PuzzleConstants
import com.example.puzzle.PuzzleGeometries
import com.example.puzzle.PuzzleType
import com.example.puzzle.Vec3
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private data class ProjectedPoly(
    val points: List<Offset>,
    val depth: Float,
    val fill: Color,
    val stroke: Color?,
    val strokeWidth: Float,
    val stickerIndex: Int,
    val isBody: Boolean = false,
    val highlightSpecular: Boolean = false,
    val magnetColor: Color? = null,
)

private data class ProjectedLabel(
    val text: String,
    val pos: Offset,
    val depth: Float,
)

private data class SliceAnimSpec(
    val axis: Vec3,
    val angleRad: Float,
    val matchesSticker: (Vec3, Int) -> Boolean,
    val label: String,
)

private val LIGHT_DIR = Vec3(0.45f, 0.85f, 0.65f).normalized()
private val FILL_LIGHT_DIR = Vec3(-0.6f, -0.25f, 0.5f).normalized()

private fun shadeColor(base: Color, normal: Vec3, isShell: Boolean = false): Color {
    val n = normal.normalized()
    val diff = n.dot(LIGHT_DIR).coerceAtLeast(0f)
    val fill = n.dot(FILL_LIGHT_DIR).coerceAtLeast(0f)
    val halfVec = (LIGHT_DIR + Vec3(0f, 0f, 1f)).normalized()
    val spec = n.dot(halfVec).coerceAtLeast(0f).let { it * it * it * it * it * it }
    val factor = if (isShell) {
        0.58f + diff * 0.45f + fill * 0.14f
    } else {
        0.74f + diff * 0.28f + fill * 0.08f
    }
    val specBoost = if (isShell) spec * 0.08f else spec * 0.16f
    return Color(
        red = (base.red * factor + specBoost).coerceIn(0f, 1f),
        green = (base.green * factor + specBoost).coerceIn(0f, 1f),
        blue = (base.blue * factor + specBoost).coerceIn(0f, 1f),
        alpha = base.alpha,
    )
}

private fun rotateCamera(v: Vec3, yaw: Float, pitch: Float): Vec3 {
    val cy = cos(yaw); val sy = sin(yaw)
    val x1 = v.x * cy + v.z * sy
    val z1 = -v.x * sy + v.z * cy
    val y1 = v.y

    val cp = cos(pitch); val sp = sin(pitch)
    val y2 = y1 * cp - z1 * sp
    val z2 = y1 * sp + z1 * cp
    return Vec3(x1, y2, z2)
}

private fun projectPoint(v: Vec3, cx: Float, cy: Float, scale: Float, camDist: Float = 6.8f): Pair<Offset, Float> {
    val p = camDist / (camDist - v.z).coerceAtLeast(1.2f)
    return Offset(cx + v.x * scale * p, cy - v.y * scale * p) to v.z
}

private fun pointInPolygon(pt: Offset, poly: List<Offset>): Boolean {
    var inside = false
    var j = poly.size - 1
    for (i in poly.indices) {
        val pi = poly[i]
        val pj = poly[j]
        val intersects = ((pi.y > pt.y) != (pj.y > pt.y)) &&
            (pt.x < (pj.x - pi.x) * (pt.y - pi.y) / (pj.y - pi.y + 1e-6f) + pi.x)
        if (intersects) inside = !inside
        j = i
    }
    return inside
}

private fun insetPolygon3D(pts: List<Vec3>, scale: Float, lift: Float, normal: Vec3): List<Vec3> {
    var sx = 0f; var sy = 0f; var sz = 0f
    for (p in pts) { sx += p.x; sy += p.y; sz += p.z }
    val n = pts.size.toFloat()
    val c = Vec3(sx / n, sy / n, sz / n)
    return pts.map { p ->
        Vec3(
            c.x + (p.x - c.x) * scale + normal.x * lift,
            c.y + (p.y - c.y) * scale + normal.y * lift,
            c.z + (p.z - c.z) * scale + normal.z * lift,
        )
    }
}

private fun roundQuadPoints3D(pts: List<Vec3>, cornerFrac: Float = 0.16f): List<Vec3> {
    if (pts.size != 4) return pts
    val out = ArrayList<Vec3>(8)
    for (i in 0 until 4) {
        val prev = pts[(i + 3) % 4]
        val cur = pts[i]
        val next = pts[(i + 1) % 4]
        out.add(cur + (prev - cur) * cornerFrac)
        out.add(cur + (next - cur) * cornerFrac)
    }
    return out
}

@Composable
fun PuzzleViewport3D(
    puzzle: PuzzleType,
    stickers: List<String>,
    ghostCenterOri: IntArray,
    geometries: PuzzleGeometries?,
    paintModeEnabled: Boolean,
    showFaceLabels: Boolean,
    showTurnArrows: Boolean,
    magnetView: Boolean,
    previewMove: String?,
    animRequest: AnimRequest?,
    cameraPresetRequest: Pair<Long, CameraPreset>?,
    onStickerClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var yaw by remember { mutableFloatStateOf(-0.62f) }
    var pitch by remember { mutableFloatStateOf(0.48f) }

    val animProgress = remember { Animatable(1f) }
    var activeAnim by remember { mutableStateOf<AnimRequest?>(null) }
    val magnetAngle = remember { Animatable(0f) }

    LaunchedEffect(magnetView) {
        magnetAngle.animateTo(
            targetValue = if (magnetView) 0.56f else 0f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        )
    }

    LaunchedEffect(cameraPresetRequest?.first) {
        val preset = cameraPresetRequest?.second ?: return@LaunchedEffect
        val targetYaw = when (preset) {
            CameraPreset.ISO -> -0.62f
            CameraPreset.FRONT -> 0f
            CameraPreset.BACK -> PI.toFloat()
        }
        val targetPitch = when (preset) {
            CameraPreset.ISO -> 0.48f
            CameraPreset.FRONT -> 0.14f
            CameraPreset.BACK -> 0.28f
        }
        val yAnim = Animatable(yaw)
        val pAnim = Animatable(pitch)
        launch {
            yAnim.animateTo(targetYaw, tween(360, easing = FastOutSlowInEasing)) { yaw = value }
        }
        launch {
            pAnim.animateTo(targetPitch, tween(360, easing = FastOutSlowInEasing)) { pitch = value }
        }
    }

    LaunchedEffect(animRequest?.id) {
        val req = animRequest ?: return@LaunchedEffect
        activeAnim = req
        animProgress.snapTo(0f)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = req.durationMs.toInt().coerceAtLeast(55), easing = LinearEasing),
        )
        activeAnim = null
    }

    // Store latest projected clickable stickers for exact hit-testing on tap
    var lastHitTargets by remember { mutableStateOf<List<ProjectedPoly>>(emptyList()) }

    Box(
        modifier = modifier
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFFFCFDFE), Color(0xFFF1F5F9), Color(0xFFE2E8F0)),
                ),
            )
            .pointerInput(paintModeEnabled) {
                detectTapGestures { tapOffset ->
                    if (!paintModeEnabled) return@detectTapGestures
                    // Traverse from frontmost (highest depth) to backmost
                    val hit = lastHitTargets.asReversed().firstOrNull { poly ->
                        poly.stickerIndex >= 0 && pointInPolygon(tapOffset, poly.points)
                    }
                    if (hit != null) {
                        onStickerClick(hit.stickerIndex)
                    }
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    yaw += dragAmount.x * 0.011f
                    pitch = (pitch + dragAmount.y * 0.010f).coerceIn(-1.42f, 1.42f)
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f - h * 0.02f
            val minDim = min(w, h)
            val baseScale = minDim * when (puzzle) {
                PuzzleType.PYRAMINX -> 0.255f
                PuzzleType.MEGAMINX -> 0.275f
                PuzzleType.GHOST -> 0.255f
                PuzzleType.HELICOPTER -> 0.255f
                else -> 0.268f
            }

            // Grounded studio contact shadow
            val shadowCenter = Offset(cx, cy + minDim * 0.37f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x300F172A),
                        Color(0x140F172A),
                        Color(0x000F172A),
                    ),
                    center = shadowCenter,
                    radius = minDim * 0.34f,
                ),
                topLeft = Offset(shadowCenter.x - minDim * 0.34f, shadowCenter.y - minDim * 0.07f),
                size = androidx.compose.ui.geometry.Size(minDim * 0.68f, minDim * 0.14f),
            )

            val anim = activeAnim
            val rawT = animProgress.value
            val easedT = PuzzleConstants.easeMagneticTurn(rawT)
            val displayStickers = anim?.fromStickers ?: stickers
            val sliceSpec = if (anim != null) {
                buildSliceSpec(puzzle, anim.move, geometries)
            } else {
                null
            }
            val currentAngle = if (sliceSpec != null) sliceSpec.angleRad * easedT else 0f
            val magTwist = if (anim == null && puzzle.nxnSize() != null) magnetAngle.value else 0f

            val polys = ArrayList<ProjectedPoly>(512)
            val labels = ArrayList<ProjectedLabel>(12)

            val nxn = puzzle.nxnSize()
            when {
                nxn != null -> buildNxNScene(
                    n = nxn,
                    puzzle = puzzle,
                    stickers = displayStickers,
                    yaw = yaw,
                    pitch = pitch,
                    cx = cx,
                    cy = cy,
                    scale = baseScale,
                    sliceSpec = sliceSpec,
                    sliceAngle = currentAngle,
                    magTwist = magTwist,
                    showFaceLabels = showFaceLabels,
                    outPolys = polys,
                    outLabels = labels,
                )
                puzzle == PuzzleType.PYRAMINX -> buildPyraminxScene(
                    stickers = displayStickers,
                    yaw = yaw,
                    pitch = pitch,
                    cx = cx,
                    cy = cy,
                    scale = baseScale,
                    sliceSpec = sliceSpec,
                    sliceAngle = currentAngle,
                    showFaceLabels = showFaceLabels,
                    outPolys = polys,
                    outLabels = labels,
                )
                puzzle == PuzzleType.GHOST && geometries != null -> buildGhostScene(
                    geom = geometries.ghost,
                    stickers = displayStickers,
                    yaw = yaw,
                    pitch = pitch,
                    cx = cx,
                    cy = cy,
                    scale = baseScale,
                    sliceSpec = sliceSpec,
                    sliceAngle = currentAngle,
                    showFaceLabels = showFaceLabels,
                    outPolys = polys,
                    outLabels = labels,
                )
                puzzle == PuzzleType.MEGAMINX && geometries != null -> buildMegaminxScene(
                    geom = geometries.megaminx,
                    stickers = displayStickers,
                    yaw = yaw,
                    pitch = pitch,
                    cx = cx,
                    cy = cy,
                    scale = baseScale,
                    sliceSpec = sliceSpec,
                    sliceAngle = currentAngle,
                    showFaceLabels = showFaceLabels,
                    outPolys = polys,
                    outLabels = labels,
                )
                puzzle == PuzzleType.HELICOPTER && geometries != null -> buildHelicopterScene(
                    geom = geometries.helicopter,
                    stickers = displayStickers,
                    yaw = yaw,
                    pitch = pitch,
                    cx = cx,
                    cy = cy,
                    scale = baseScale,
                    sliceSpec = sliceSpec,
                    sliceAngle = currentAngle,
                    showFaceLabels = showFaceLabels,
                    outPolys = polys,
                    outLabels = labels,
                )
                else -> {
                    // Wait briefly for complex geometry (Ghost/Megaminx/Helicopter) without rendering a wrong 3x3 model
                }
            }

            if (polys.isEmpty() && geometries == null &&
                (puzzle == PuzzleType.GHOST || puzzle == PuzzleType.MEGAMINX || puzzle == PuzzleType.HELICOPTER)
            ) {
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (minDim * 0.042f).coerceIn(24f, 36f)
                    color = android.graphics.Color.rgb(71, 85, 105)
                    isFakeBoldText = true
                }
                drawContext.canvas.nativeCanvas.drawText("Loading ${puzzle.label} 3D…", cx, cy, paint)
            }

            // Painter's algorithm sort (back to front)
            polys.sortBy { it.depth }
            lastHitTargets = polys.filter { !it.isBody && it.stickerIndex >= 0 }

            val path = Path()
            for (poly in polys) {
                if (poly.points.size < 3) continue
                path.reset()
                path.moveTo(poly.points[0].x, poly.points[0].y)
                for (i in 1 until poly.points.size) {
                    path.lineTo(poly.points[i].x, poly.points[i].y)
                }
                path.close()
                drawPath(path, color = poly.fill)
                if (poly.stroke != null && poly.strokeWidth > 0f) {
                    drawPath(
                        path,
                        color = poly.stroke,
                        style = Stroke(width = poly.strokeWidth, join = StrokeJoin.Round),
                    )
                }
                // Subtle GAN-style magnet capsule glint inside exposed seam wall
                if (poly.magnetColor != null) {
                    var mx = 0f; var my = 0f
                    for (pt in poly.points) { mx += pt.x; my += pt.y }
                    val c = Offset(mx / poly.points.size, my / poly.points.size)
                    val r = (minDim * 0.017f).coerceAtLeast(3.5f)
                    drawCircle(color = Color(0xFF0F172A), radius = r * 1.28f, center = c)
                    drawCircle(color = poly.magnetColor, radius = r, center = c)
                    drawCircle(color = Color(0xB3FFFFFF), radius = r * 0.42f, center = c + Offset(-r * 0.25f, -r * 0.25f))
                }
            }

            // Draw optional 3D turn direction arrow
            val arrowMove = anim?.move ?: previewMove
            if (showTurnArrows && !arrowMove.isNullOrBlank()) {
                val arrowSpec = buildSliceSpec(puzzle, arrowMove, geometries)
                if (arrowSpec != null) {
                    drawTurnArrow3D(
                        spec = arrowSpec,
                        yaw = yaw,
                        pitch = pitch,
                        cx = cx,
                        cy = cy,
                        scale = baseScale,
                    )
                }
            }

            // Draw face labels
            if (showFaceLabels && labels.isNotEmpty()) {
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = (minDim * 0.036f).coerceIn(22f, 34f)
                    isFakeBoldText = true
                }
                labels.sortBy { it.depth }
                for (lbl in labels) {
                    paint.color = android.graphics.Color.argb(190, 255, 255, 255)
                    drawContext.canvas.nativeCanvas.drawCircle(lbl.pos.x, lbl.pos.y, paint.textSize * 0.72f, paint)
                    paint.color = android.graphics.Color.argb(230, 15, 23, 42)
                    val fm = paint.fontMetrics
                    val baseline = lbl.pos.y - (fm.ascent + fm.descent) / 2f
                    drawContext.canvas.nativeCanvas.drawText(lbl.text, lbl.pos.x, baseline, paint)
                }
            }
        }
    }
}

private fun DrawScope.drawTurnArrow3D(
    spec: SliceAnimSpec,
    yaw: Float,
    pitch: Float,
    cx: Float,
    cy: Float,
    scale: Float,
) {
    val axis = spec.axis.normalized()
    val ref = if (abs(axis.y) < 0.85f) Vec3(0f, 1f, 0f) else Vec3(1f, 0f, 0f)
    val t1 = axis.cross(ref).normalized()
    val t2 = axis.cross(t1).normalized()
    val radius = 1.66f
    val offset = axis * 1.42f
    val dir = if (spec.angleRad >= 0f) 1f else -1f
    val span = 1.25f * dir
    val steps = 18
    val path = Path()
    var prev = Offset.Zero
    var last = Offset.Zero

    for (i in 0..steps) {
        val a = -span * 0.5f + span * (i.toFloat() / steps)
        val p3 = offset + (t1 * cos(a) + t2 * sin(a)) * radius
        val pCam = rotateCamera(p3, yaw, pitch)
        val (pt, _) = projectPoint(pCam, cx, cy, scale)
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        if (i == steps - 1) prev = pt
        if (i == steps) last = pt
    }

    val isDouble = abs(spec.angleRad) > 2.2f
    val arrowColor = if (isDouble) Color(0xFF0284C7) else Color(0xFFF97316)

    drawPath(
        path = path,
        color = Color.White,
        style = Stroke(width = 11f, cap = StrokeCap.Round),
    )
    drawPath(
        path = path,
        color = arrowColor,
        style = Stroke(width = 6.5f, cap = StrokeCap.Round),
    )

    // Arrowhead
    val dx = last.x - prev.x
    val dy = last.y - prev.y
    val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    val ux = dx / len
    val uy = dy / len
    val px = -uy
    val py = ux
    val head = Path().apply {
        moveTo(last.x + ux * 11f, last.y + uy * 11f)
        lineTo(last.x - ux * 10f + px * 9f, last.y - uy * 10f + py * 9f)
        lineTo(last.x - ux * 10f - px * 9f, last.y - uy * 10f - py * 9f)
        close()
    }
    drawPath(head, color = arrowColor)
}

private fun buildSliceSpec(
    puzzle: PuzzleType,
    move: String,
    geometries: PuzzleGeometries?,
): SliceAnimSpec? {
    if (move.isBlank()) return null

    if (puzzle == PuzzleType.HELICOPTER) {
        val axis = geometries?.helicopter?.edgeAxes?.get(move) ?: return null
        return SliceAnimSpec(
            axis = axis,
            angleRad = PI.toFloat(),
            matchesSticker = { c, _ -> c.dot(axis.normalized()) > 0.72f },
            label = move,
        )
    }

    if (puzzle == PuzzleType.MEGAMINX) {
        val suffix = when {
            move.endsWith("2'") -> "2'"
            move.endsWith("2") -> "2"
            move.endsWith("'") -> "'"
            else -> ""
        }
        val face = if (suffix.isEmpty()) move else move.dropLast(suffix.length)
        val faceGeom = geometries?.megaminx?.faces?.get(face) ?: return null
        val n = faceGeom.normal.normalized()
        val deg = when (suffix) {
            "'" -> 72f
            "2" -> -144f
            "2'" -> 144f
            else -> -72f
        }
        return SliceAnimSpec(
            axis = n,
            angleRad = (deg * PI / 180.0).toFloat(),
            matchesSticker = { c, _ -> c.dot(n) > 0.42f },
            label = move,
        )
    }

    if (puzzle == PuzzleType.PYRAMINX) {
        val prime = move.endsWith("'")
        val base = move.first()
        val isTip = base.isLowerCase()
        val vU = Vec3(0f, 1.0f, 0.25f)
        val vL = Vec3(-0.98f, -0.68f, 0.65f)
        val vR = Vec3(0.98f, -0.68f, 0.65f)
        val vB = Vec3(0f, -0.68f, -1.12f)
        val axis = when (base.uppercaseChar()) {
            'U' -> vU.normalized()
            'L' -> vL.normalized()
            'R' -> vR.normalized()
            else -> vB.normalized()
        }
        val thresh = if (isTip) 0.52f else 0.16f
        val angle = (if (prime) 120f else -120f) * PI.toFloat() / 180f
        return SliceAnimSpec(
            axis = axis,
            angleRad = angle,
            matchesSticker = { c, _ -> c.dot(axis) > thresh },
            label = move,
        )
    }

    // Cube (2x2..7x7) and Ghost Cube
    val suffix = when {
        move.endsWith("2") -> "2"
        move.endsWith("'") -> "'"
        else -> ""
    }
    val base = if (suffix.isEmpty()) move else move.dropLast(1)
    val baseDeg = when (suffix) {
        "2" -> -180f
        "'" -> 90f
        else -> -90f
    }
    val angleRad = (baseDeg * PI / 180.0).toFloat()

    val faceChar = when {
        base == "M" -> 'L'
        base == "E" -> 'D'
        base == "S" -> 'F'
        base.startsWith("3") || base.startsWith("2") -> base[1]
        else -> base[0]
    }
    val localAxis = when (faceChar) {
        'U' -> Vec3(0f, 1f, 0f)
        'D' -> Vec3(0f, -1f, 0f)
        'R' -> Vec3(1f, 0f, 0f)
        'L' -> Vec3(-1f, 0f, 0f)
        'F' -> Vec3(0f, 0f, 1f)
        else -> Vec3(0f, 0f, -1f)
    }

    val n = puzzle.nxnSize() ?: 3
    val isSliceM = base == "M" || base == "E" || base == "S"
    val isWide3 = base.startsWith("3") && base.endsWith("w")
    val isWide2 = !isWide3 && base.endsWith("w")
    val isInner2 = base.startsWith("2") && !base.endsWith("w")
    val isInner3 = base.startsWith("3") && !base.endsWith("w")

    val axis = if (puzzle == PuzzleType.GHOST && geometries != null) {
        val g = geometries.ghost
        when (faceChar) {
            'U' -> g.ay
            'D' -> g.ay * -1f
            'R' -> g.ax
            'L' -> g.ax * -1f
            'F' -> g.az
            else -> g.az * -1f
        }.normalized()
    } else {
        localAxis
    }

    return SliceAnimSpec(
        axis = axis,
        angleRad = angleRad,
        matchesSticker = { c, _ ->
            val proj = c.dot(axis)
            val half = 1.0f
            val step = (2.0f * half) / n
            val layerFromOuter = ((half - proj) / step).toInt().coerceIn(0, n - 1)
            when {
                puzzle == PuzzleType.GHOST -> proj > 0.34f
                isSliceM -> layerFromOuter == n / 2
                isWide3 -> layerFromOuter <= 2
                isWide2 -> layerFromOuter <= 1
                isInner2 -> layerFromOuter == 1
                isInner3 -> layerFromOuter == 2
                else -> layerFromOuter == 0
            }
        },
        label = move,
    )
}

private fun buildNxNScene(
    n: Int,
    puzzle: PuzzleType,
    stickers: List<String>,
    yaw: Float,
    pitch: Float,
    cx: Float,
    cy: Float,
    scale: Float,
    sliceSpec: SliceAnimSpec?,
    sliceAngle: Float,
    magTwist: Float,
    showFaceLabels: Boolean,
    outPolys: ArrayList<ProjectedPoly>,
    outLabels: ArrayList<ProjectedLabel>,
) {
    val half = 1.0f
    val step = 2f * half / n
    val perFace = n * n
    val bodyColor = Color(0xFF141923)
    val seamColor = Color(0xFF0A0D12)
    val shellInset = 0.045f

    fun transform(p: Vec3, center: Vec3): Vec3 {
        var out = p
        if (sliceSpec != null && sliceSpec.matchesSticker(center, -1)) {
            out = out.rotateAxisAngle(sliceSpec.axis, sliceAngle)
        } else if (magTwist > 0.001f && center.y > half - step * 1.05f) {
            out = out.rotateAxisAngle(Vec3(0f, 1f, 0f), magTwist)
        }
        return out
    }

    fun emitFace(
        faceIdx: Int,
        normal: Vec3,
        originFor: (Int, Int) -> Vec3,
        uVec: Vec3,
        vVec: Vec3,
        label: String,
    ) {
        val faceCenter = normal * half
        val lblRot = rotateCamera(faceCenter * 1.24f, yaw, pitch)
        if (showFaceLabels && lblRot.z > 0.05f) {
            val (lp, ld) = projectPoint(lblRot, cx, cy, scale)
            outLabels.add(ProjectedLabel(label, lp, ld))
        }

        for (r in 0 until n) {
            for (c in 0 until n) {
                val p0 = originFor(r, c)
                val p1 = p0 + uVec * step
                val p2 = p1 + vVec * step
                val p3 = p0 + vVec * step
                val center = (p0 + p2) * 0.5f - normal * (step * 0.5f)
                val worldNormal = transform(normal, center).normalized()
                val camNormal = rotateCamera(worldNormal, yaw, pitch)
                if (camNormal.z <= -0.06f) continue

                val shellPts = listOf(p0, p1, p2, p3).map { pt ->
                    rotateCamera(transform(pt, center), yaw, pitch)
                }
                val shellProj = shellPts.map { projectPoint(it, cx, cy, scale) }
                val shellDepth = shellProj.sumOf { it.second.toDouble() }.toFloat() / 4f
                outPolys.add(
                    ProjectedPoly(
                        points = shellProj.map { it.first },
                        depth = shellDepth,
                        fill = shadeColor(bodyColor, camNormal, isShell = true),
                        stroke = seamColor,
                        strokeWidth = 1.0f,
                        stickerIndex = -1,
                        isBody = true,
                    ),
                )

                val stickerIdx = faceIdx * perFace + r * n + c
                val rawCol = stickers.getOrNull(stickerIdx) ?: "X"
                val baseCol = PuzzleConstants.colorForSticker(puzzle, rawCol)
                val tilePts3 = roundQuadPoints3D(
                    insetPolygon3D(listOf(p0, p1, p2, p3), 1f - shellInset * 2.1f, 0.014f, normal),
                    cornerFrac = if (n >= 5) 0.14f else 0.18f,
                )
                val tileProj = tilePts3.map { pt ->
                    projectPoint(rotateCamera(transform(pt, center), yaw, pitch), cx, cy, scale)
                }
                val tileDepth = tileProj.sumOf { it.second.toDouble() }.toFloat() / tileProj.size + 0.008f
                outPolys.add(
                    ProjectedPoly(
                        points = tileProj.map { it.first },
                        depth = tileDepth,
                        fill = shadeColor(baseCol, camNormal, isShell = false),
                        stroke = Color(0x280F172A),
                        strokeWidth = 0.8f,
                        stickerIndex = stickerIdx,
                        isBody = false,
                        highlightSpecular = true,
                    ),
                )
            }
        }
    }

    // U (0): row=iz(0..n-1 from -Z to +Z), col=ix(0..n-1 from -X to +X)
    emitFace(0, Vec3(0f, 1f, 0f), { r, c -> Vec3(-half + c * step, half, -half + r * step) }, Vec3(1f, 0f, 0f), Vec3(0f, 0f, 1f), "U")
    // R (1): row=n-1-iy, col=n-1-iz
    emitFace(1, Vec3(1f, 0f, 0f), { r, c -> Vec3(half, half - r * step, half - c * step) }, Vec3(0f, 0f, -1f), Vec3(0f, -1f, 0f), "R")
    // F (2): row=n-1-iy, col=ix
    emitFace(2, Vec3(0f, 0f, 1f), { r, c -> Vec3(-half + c * step, half - r * step, half) }, Vec3(1f, 0f, 0f), Vec3(0f, -1f, 0f), "F")
    // D (3): row=n-1-iz, col=ix
    emitFace(3, Vec3(0f, -1f, 0f), { r, c -> Vec3(-half + c * step, -half, half - r * step) }, Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f), "D")
    // L (4): row=n-1-iy, col=iz
    emitFace(4, Vec3(-1f, 0f, 0f), { r, c -> Vec3(-half, half - r * step, -half + c * step) }, Vec3(0f, 0f, 1f), Vec3(0f, -1f, 0f), "L")
    // B (5): row=n-1-iy, col=n-1-ix
    emitFace(5, Vec3(0f, 0f, -1f), { r, c -> Vec3(half - c * step, half - r * step, -half) }, Vec3(-1f, 0f, 0f), Vec3(0f, -1f, 0f), "B")

    // Internal matte walls + recessed silver/lime GAN magnet capsules during Magnet View or active turns!
    val showCutaway = magTwist > 0.04f || (sliceSpec != null && abs(sliceAngle) > 0.05f && abs(sliceAngle) < 3.05f)
    if (showCutaway) {
        val cutY = half - step
        val wallNormalTop = Vec3(0f, -1f, 0f)
        val wallNormalBot = Vec3(0f, 1f, 0f)
        val wallPts = listOf(
            Vec3(-half, cutY, -half),
            Vec3(half, cutY, -half),
            Vec3(half, cutY, half),
            Vec3(-half, cutY, half),
        )
        // Lower internal face
        val botProj = wallPts.map { projectPoint(rotateCamera(it, yaw, pitch), cx, cy, scale) }
        outPolys.add(
            ProjectedPoly(
                points = botProj.map { it.first },
                depth = botProj.sumOf { it.second.toDouble() }.toFloat() / 4f - 0.04f,
                fill = shadeColor(Color(0xFF1E293B), rotateCamera(wallNormalBot, yaw, pitch), isShell = true),
                stroke = seamColor,
                strokeWidth = 1f,
                stickerIndex = -1,
                isBody = true,
            ),
        )
        // Upper twisted internal face
        val topPts = wallPts.map { pt ->
            val p = if (magTwist > 0.001f) pt.rotateAxisAngle(Vec3(0f, 1f, 0f), magTwist) else pt
            projectPoint(rotateCamera(p, yaw, pitch), cx, cy, scale)
        }
        outPolys.add(
            ProjectedPoly(
                points = topPts.map { it.first },
                depth = topPts.sumOf { it.second.toDouble() }.toFloat() / 4f - 0.03f,
                fill = shadeColor(Color(0xFF0F172A), rotateCamera(wallNormalTop, yaw, pitch), isShell = true),
                stroke = seamColor,
                strokeWidth = 1f,
                stickerIndex = -1,
                isBody = true,
            ),
        )

        // Recessed silver (corner) & lime (edge) magnet capsules
        val magOffsets = listOf(
            Vec3(-0.72f, cutY + 0.01f, 0.72f) to Color(0xFFCBD5E1),
            Vec3(0.0f, cutY + 0.01f, 0.78f) to Color(0xFFBEF264),
            Vec3(0.72f, cutY + 0.01f, 0.72f) to Color(0xFFCBD5E1),
            Vec3(0.78f, cutY + 0.01f, 0.0f) to Color(0xFFBEF264),
            Vec3(0.72f, cutY + 0.01f, -0.72f) to Color(0xFFCBD5E1),
            Vec3(-0.78f, cutY + 0.01f, 0.0f) to Color(0xFFBEF264),
            Vec3(-0.72f, cutY + 0.01f, -0.72f) to Color(0xFFCBD5E1),
        )
        for ((mp, col) in magOffsets) {
            val rotated = rotateCamera(mp, yaw, pitch)
            val (pt, d) = projectPoint(rotated, cx, cy, scale)
            outPolys.add(
                ProjectedPoly(
                    points = listOf(pt + Offset(-4f, -4f), pt + Offset(4f, -4f), pt + Offset(4f, 4f), pt + Offset(-4f, 4f)),
                    depth = d + 0.02f,
                    fill = Color.Transparent,
                    stroke = null,
                    strokeWidth = 0f,
                    stickerIndex = -1,
                    isBody = true,
                    magnetColor = col,
                ),
            )
        }
    }
}

private fun buildPyraminxScene(
    stickers: List<String>,
    yaw: Float,
    pitch: Float,
    cx: Float,
    cy: Float,
    scale: Float,
    sliceSpec: SliceAnimSpec?,
    sliceAngle: Float,
    showFaceLabels: Boolean,
    outPolys: ArrayList<ProjectedPoly>,
    outLabels: ArrayList<ProjectedLabel>,
) {
    val vU = Vec3(0f, 1.38f, 0.25f)
    val vL = Vec3(-1.32f, -0.92f, 0.85f)
    val vR = Vec3(1.32f, -0.92f, 0.85f)
    val vB = Vec3(0f, -0.92f, -1.48f)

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
        Triple("F", Triple(vU, vL, vR), 0),
        Triple("R", Triple(vU, vR, vB), 9),
        Triple("L", Triple(vU, vB, vL), 18),
        Triple("D", Triple(vB, vL, vR), 27),
    )

    for ((label, verts, off) in faces) {
        val (a, b, c) = verts
        val centerFace = (a + b + c) * (1f / 3f)
        val n = ((b - a).cross(c - a)).normalized().let {
            if (it.dot(centerFace) < 0f) it * -1f else it
        }
        val lblCam = rotateCamera(centerFace + n * 0.45f, yaw, pitch)
        if (showFaceLabels && lblCam.z > 0.1f) {
            val (lp, ld) = projectPoint(lblCam, cx, cy, scale)
            outLabels.add(ProjectedLabel(label, lp, ld))
        }

        for (i in 0 until 9) {
            val uvTri = subTriUv[i]
            val pts = uvTri.map { (u, v) -> a * (1f - u - v) + b * u + c * v }
            val triCenter = (pts[0] + pts[1] + pts[2]) * (1f / 3f)
            val rot = sliceSpec != null && sliceSpec.matchesSticker(triCenter, off + i)
            val wn = if (rot) n.rotateAxisAngle(sliceSpec!!.axis, sliceAngle).normalized() else n
            val cn = rotateCamera(wn, yaw, pitch)
            if (cn.z <= -0.05f) continue

            val bodyProj = pts.map { p ->
                val tp = if (rot) p.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else p
                projectPoint(rotateCamera(tp, yaw, pitch), cx, cy, scale)
            }
            outPolys.add(
                ProjectedPoly(
                    points = bodyProj.map { it.first },
                    depth = bodyProj.sumOf { it.second.toDouble() }.toFloat() / 3f,
                    fill = shadeColor(Color(0xFF141923), cn, isShell = true),
                    stroke = Color(0xFF0A0D12),
                    strokeWidth = 1.2f,
                    stickerIndex = -1,
                    isBody = true,
                ),
            )

            val rawCol = stickers.getOrNull(off + i) ?: "X"
            val fill = shadeColor(PuzzleConstants.colorForSticker(PuzzleType.PYRAMINX, rawCol), cn)
            val tileProj = insetPolygon3D(pts, 0.80f, 0.015f, n).map { p ->
                val tp = if (rot) p.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else p
                projectPoint(rotateCamera(tp, yaw, pitch), cx, cy, scale)
            }
            outPolys.add(
                ProjectedPoly(
                    points = tileProj.map { it.first },
                    depth = tileProj.sumOf { it.second.toDouble() }.toFloat() / 3f + 0.01f,
                    fill = fill,
                    stroke = Color(0x280F172A),
                    strokeWidth = 0.8f,
                    stickerIndex = off + i,
                ),
            )
        }
    }
}

private fun buildGhostScene(
    geom: GhostGeomData,
    stickers: List<String>,
    yaw: Float,
    pitch: Float,
    cx: Float,
    cy: Float,
    scale: Float,
    sliceSpec: SliceAnimSpec?,
    sliceAngle: Float,
    showFaceLabels: Boolean,
    outPolys: ArrayList<ProjectedPoly>,
    outLabels: ArrayList<ProjectedLabel>,
) {
    val normScale = 1.0f / geom.shellHalf
    val isTurning = sliceSpec != null && abs(sliceAngle) > 0.001f
    val camAxisZ = if (isTurning) rotateCamera(sliceSpec!!.axis, yaw, pitch).z else 0f

    for (piece in geom.pieces) {
        val pc = piece.centroid * normScale
        val rot = isTurning && sliceSpec!!.matchesSticker(pc, -1)
        val halfSpaceOffset = when {
            !isTurning -> 0f
            rot == (camAxisZ >= 0f) -> 10f
            else -> -10f
        }

        // Only draw interior diagonal cut walls during an active slice turn.
        // Outer bodyTris duplicate the exact 54 facelet quads and caused 24/27 visible
        // stickers to be covered by coplanar black shards due to centroid depth sorting.
        if (isTurning) {
            for (tri in piece.bodyTris) {
                val mx = (tri.first.x + tri.second.x + tri.third.x) / 3f
                val my = (tri.first.y + tri.second.y + tri.third.y) / 3f
                val mz = (tri.first.z + tri.second.z + tri.third.z) / 3f
                val onOuterShell = abs(abs(mx) - geom.shellHalf) < 0.02f ||
                    abs(abs(my) - geom.shellHalf) < 0.02f ||
                    abs(abs(mz) - geom.shellHalf) < 0.02f
                if (onOuterShell) continue

                val pts3 = listOf(tri.first * normScale, tri.second * normScale, tri.third * normScale)
                    .map { if (rot) it.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else it }
                val n = ((pts3[1] - pts3[0]).cross(pts3[2] - pts3[0])).normalized()
                val cn = rotateCamera(n, yaw, pitch)
                if (cn.z <= -0.05f) continue
                val proj = pts3.map { projectPoint(rotateCamera(it, yaw, pitch), cx, cy, scale) }
                outPolys.add(
                    ProjectedPoly(
                        points = proj.map { it.first },
                        depth = halfSpaceOffset - 2f + proj.sumOf { it.second.toDouble() }.toFloat() / 3f,
                        fill = shadeColor(Color(0xFF181D26), cn, isShell = true),
                        stroke = Color(0xFF0A0D12),
                        strokeWidth = 0.7f,
                        stickerIndex = -1,
                        isBody = true,
                    ),
                )
            }
        }

        for (fl in piece.facelets) {
            val n = (if (rot) fl.normal.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else fl.normal).normalized()
            val cn = rotateCamera(n, yaw, pitch)
            if (cn.z <= -0.05f) continue
            val basePts = fl.poly3D.map { it * normScale }
            val rotatedBase = basePts.map { if (rot) it.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else it }
            val bezelProj = rotatedBase.map { projectPoint(rotateCamera(it, yaw, pitch), cx, cy, scale) }
            val baseDepth = halfSpaceOffset + bezelProj.sumOf { it.second.toDouble() }.toFloat() / bezelProj.size

            outPolys.add(
                ProjectedPoly(
                    points = bezelProj.map { it.first },
                    depth = baseDepth,
                    fill = shadeColor(Color(0xFF141923), cn, isShell = true),
                    stroke = Color(0xFF0A0D12),
                    strokeWidth = 0.9f,
                    stickerIndex = -1,
                    isBody = true,
                ),
            )

            val insetPts = insetPolygon3D(basePts, 0.87f, 0.018f, fl.normal)
                .map { if (rot) it.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else it }
            val proj = insetPts.map { projectPoint(rotateCamera(it, yaw, pitch), cx, cy, scale) }
            val rawCol = stickers.getOrNull(fl.stickerIndex) ?: "X"
            outPolys.add(
                ProjectedPoly(
                    points = proj.map { it.first },
                    depth = baseDepth + 0.002f,
                    fill = shadeColor(PuzzleConstants.colorForSticker(PuzzleType.GHOST, rawCol), cn),
                    stroke = Color(0x380F172A),
                    strokeWidth = 0.9f,
                    stickerIndex = fl.stickerIndex,
                ),
            )
        }
    }
    if (showFaceLabels) {
        val centers = listOf(
            "U" to geom.ay * 1.24f, "D" to geom.ay * -1.24f,
            "R" to geom.ax * 1.24f, "L" to geom.ax * -1.24f,
            "F" to geom.az * 1.24f, "B" to geom.az * -1.24f,
        )
        for ((lbl, pos) in centers) {
            val rc = rotateCamera(pos, yaw, pitch)
            if (rc.z > 0.1f) {
                val (lp, ld) = projectPoint(rc, cx, cy, scale)
                outLabels.add(ProjectedLabel(lbl, lp, ld))
            }
        }
    }
}

private fun buildMegaminxScene(
    geom: MegaminxGeomData,
    stickers: List<String>,
    yaw: Float,
    pitch: Float,
    cx: Float,
    cy: Float,
    scale: Float,
    sliceSpec: SliceAnimSpec?,
    sliceAngle: Float,
    showFaceLabels: Boolean,
    outPolys: ArrayList<ProjectedPoly>,
    outLabels: ArrayList<ProjectedLabel>,
) {
    val normScale = 0.96f
    geom.faceOrder.forEachIndexed { fIdx, faceName ->
        val face = geom.faces[faceName] ?: return@forEachIndexed
        val n = face.normal.normalized()
        if (showFaceLabels) {
            val lblCam = rotateCamera(n * 1.24f, yaw, pitch)
            if (lblCam.z > 0.25f) {
                val (lp, ld) = projectPoint(lblCam, cx, cy, scale)
                outLabels.add(ProjectedLabel(faceName, lp, ld))
            }
        }

        // Draw dark pentagon shell face
        face.stickerPolygons3D.forEachIndexed { localIdx, poly ->
            val stickerIdx = fIdx * 11 + localIdx
            var sx = 0f; var sy = 0f; var sz = 0f
            for (p in poly) { sx += p.x; sy += p.y; sz += p.z }
            val centroid = Vec3(sx / poly.size, sy / poly.size, sz / poly.size).normalized()
            val rot = sliceSpec != null && sliceSpec.matchesSticker(centroid, stickerIdx)
            val wn = (if (rot) n.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else n).normalized()
            val cn = rotateCamera(wn, yaw, pitch)
            if (cn.z <= -0.05f) return@forEachIndexed

            val bodyProj = poly.map { p ->
                val tp = (if (rot) p.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else p) * normScale
                projectPoint(rotateCamera(tp, yaw, pitch), cx, cy, scale)
            }
            outPolys.add(
                ProjectedPoly(
                    points = bodyProj.map { it.first },
                    depth = bodyProj.sumOf { it.second.toDouble() }.toFloat() / bodyProj.size,
                    fill = shadeColor(Color(0xFF141923), cn, isShell = true),
                    stroke = Color(0xFF0A0D12),
                    strokeWidth = 0.9f,
                    stickerIndex = -1,
                    isBody = true,
                ),
            )

            val rawCol = stickers.getOrNull(stickerIdx) ?: "X"
            val insetPts = insetPolygon3D(poly, 0.84f, 0.015f, n).map { p ->
                (if (rot) p.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else p) * normScale
            }
            val tileProj = insetPts.map { projectPoint(rotateCamera(it, yaw, pitch), cx, cy, scale) }
            outPolys.add(
                ProjectedPoly(
                    points = tileProj.map { it.first },
                    depth = tileProj.sumOf { it.second.toDouble() }.toFloat() / tileProj.size + 0.01f,
                    fill = shadeColor(PuzzleConstants.colorForSticker(PuzzleType.MEGAMINX, rawCol), cn),
                    stroke = Color(0x280F172A),
                    strokeWidth = 0.7f,
                    stickerIndex = stickerIdx,
                ),
            )
        }
    }
}

private fun buildHelicopterScene(
    geom: HeliGeomData,
    stickers: List<String>,
    yaw: Float,
    pitch: Float,
    cx: Float,
    cy: Float,
    scale: Float,
    sliceSpec: SliceAnimSpec?,
    sliceAngle: Float,
    showFaceLabels: Boolean,
    outPolys: ArrayList<ProjectedPoly>,
    outLabels: ArrayList<ProjectedLabel>,
) {
    val normScale = 1.0f / geom.shellHalf
    for (tri in geom.coreTris) {
        val pts = listOf(tri.first * normScale, tri.second * normScale, tri.third * normScale)
        val c = (pts[0] + pts[1] + pts[2]) * (1f / 3f)
        val rot = sliceSpec != null && sliceSpec.matchesSticker(c, -1)
        val rp = if (rot) pts.map { it.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) } else pts
        val n = ((rp[1] - rp[0]).cross(rp[2] - rp[0])).normalized()
        val cn = rotateCamera(n, yaw, pitch)
        if (cn.z <= -0.08f) continue
        val proj = rp.map { projectPoint(rotateCamera(it, yaw, pitch), cx, cy, scale) }
        outPolys.add(
            ProjectedPoly(
                points = proj.map { it.first },
                depth = proj.sumOf { it.second.toDouble() }.toFloat() / 3f - 0.01f,
                fill = shadeColor(Color(0xFF141923), cn, isShell = true),
                stroke = Color(0xFF0A0D12),
                strokeWidth = 0.7f,
                stickerIndex = -1,
                isBody = true,
            ),
        )
    }

    for (fl in geom.faceletsByIndex) {
        var sx = 0f; var sy = 0f; var sz = 0f
        for (p in fl.poly3D) { sx += p.x; sy += p.y; sz += p.z }
        val c = Vec3(sx / fl.poly3D.size, sy / fl.poly3D.size, sz / fl.poly3D.size) * normScale
        val rot = sliceSpec != null && sliceSpec.matchesSticker(c, fl.stickerIndex)
        val wn = (if (rot) fl.normal.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else fl.normal).normalized()
        val cn = rotateCamera(wn, yaw, pitch)
        if (cn.z <= -0.05f) continue

        val basePts = fl.poly3D.map { it * normScale }
        val insetPts = insetPolygon3D(basePts, 0.85f, 0.018f, fl.normal).map {
            if (rot) it.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else it
        }
        val bodyProj = basePts.map {
            val tp = if (rot) it.rotateAxisAngle(sliceSpec!!.axis, sliceAngle) else it
            projectPoint(rotateCamera(tp, yaw, pitch), cx, cy, scale)
        }
        outPolys.add(
            ProjectedPoly(
                points = bodyProj.map { it.first },
                depth = bodyProj.sumOf { it.second.toDouble() }.toFloat() / bodyProj.size,
                fill = shadeColor(Color(0xFF141923), cn, isShell = true),
                stroke = Color(0xFF0A0D12),
                strokeWidth = 0.8f,
                stickerIndex = -1,
                isBody = true,
            ),
        )

        val tileProj = insetPts.map { projectPoint(rotateCamera(it, yaw, pitch), cx, cy, scale) }
        val rawCol = stickers.getOrNull(fl.stickerIndex) ?: "X"
        outPolys.add(
            ProjectedPoly(
                points = tileProj.map { it.first },
                depth = tileProj.sumOf { it.second.toDouble() }.toFloat() / tileProj.size + 0.012f,
                fill = shadeColor(PuzzleConstants.colorForSticker(PuzzleType.HELICOPTER, rawCol), cn),
                stroke = Color(0x280F172A),
                strokeWidth = 0.8f,
                stickerIndex = fl.stickerIndex,
            ),
        )
    }

    if (showFaceLabels) {
        val centers = listOf(
            "U" to Vec3(0f, 1.25f, 0f), "D" to Vec3(0f, -1.25f, 0f),
            "R" to Vec3(1.25f, 0f, 0f), "L" to Vec3(-1.25f, 0f, 0f),
            "F" to Vec3(0f, 0f, 1.25f), "B" to Vec3(0f, 0f, -1.25f),
        )
        for ((lbl, pos) in centers) {
            val rc = rotateCamera(pos, yaw, pitch)
            if (rc.z > 0.1f) {
                val (lp, ld) = projectPoint(rc, cx, cy, scale)
                outLabels.add(ProjectedLabel(lbl, lp, ld))
            }
        }
    }
}
