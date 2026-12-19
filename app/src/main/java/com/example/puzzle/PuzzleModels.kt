package com.example.puzzle

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class PuzzleType(
    val id: String,
    val label: String,
    val shortLabel: String,
    val title: String,
    val subtitle: String,
    val stickerCount: Int,
    val perColorCount: Int,
) {
    CUBE_2X2(
        id = "2x2",
        label = "2x2 Cube",
        shortLabel = "2x2",
        title = "2x2 Cube Solver",
        subtitle = "Paint all 24 stickers on the 2D net or tap the 3D model for an optimal solution in 11 moves or fewer.",
        stickerCount = 24,
        perColorCount = 4,
    ),
    CUBE_3X3(
        id = "3x3",
        label = "3x3 Cube",
        shortLabel = "3x3",
        title = "3x3 Rubik's Cube Solver",
        subtitle = "Color the cube to match your physical puzzle on the 2D net or 3D model, then follow the Kociemba solution.",
        stickerCount = 54,
        perColorCount = 9,
    ),
    CUBE_4X4(
        id = "4x4",
        label = "4x4 Cube",
        shortLabel = "4x4",
        title = "4x4 Rubik's Revenge Solver",
        subtitle = "Enter all 96 stickers (no fixed centers). Groups 6 centers, pairs 12 edge pairs, and resolves OLL/PLL parity.",
        stickerCount = 96,
        perColorCount = 16,
    ),
    CUBE_5X5(
        id = "5x5",
        label = "5x5 Cube",
        shortLabel = "5x5",
        title = "5x5 Professor's Cube Solver",
        subtitle = "Enter all 150 stickers on the 5x5 cube. Solves 6 center clusters, pairs 12 wing edges, and finishes like a 3x3.",
        stickerCount = 150,
        perColorCount = 25,
    ),
    CUBE_6X6(
        id = "6x6",
        label = "6x6 Cube",
        shortLabel = "6x6",
        title = "6x6 Cube Solver",
        subtitle = "Enter all 216 stickers on the 6x6 cube. Solves 4 center orbits, 2 wing-edge orbits, and even-cube parity cases.",
        stickerCount = 216,
        perColorCount = 36,
    ),
    CUBE_7X7(
        id = "7x7",
        label = "7x7 Cube",
        shortLabel = "7x7",
        title = "7x7 Cube Solver",
        subtitle = "Enter all 294 stickers on the 7x7 cube. Solves 6 center orbits, pairs inner/outer wings, and reduces to 3x3.",
        stickerCount = 294,
        perColorCount = 49,
    ),
    GHOST(
        id = "ghost",
        label = "Ghost Cube",
        shortLabel = "Ghost",
        title = "3D Ghost Cube Solver",
        subtitle = "Asymmetric diagonally sliced 3x3 shape mod. Restores all 54 pieces and aligns all 6 center orientations cleanly.",
        stickerCount = 54,
        perColorCount = 9,
    ),
    PYRAMINX(
        id = "pyraminx",
        label = "Pyraminx",
        shortLabel = "Pyraminx",
        title = "Pyraminx Solver",
        subtitle = "Paint all 36 triangular stickers across the 4 pyramid faces to compute the shortest step-by-step solution.",
        stickerCount = 36,
        perColorCount = 9,
    ),
    MEGAMINX(
        id = "megaminx",
        label = "Megaminx",
        shortLabel = "Megaminx",
        title = "12-Face Megaminx Solver",
        subtitle = "Paint all 132 stickers across 12 pentagonal faces, validate solvability, and animate 72° turns step by step.",
        stickerCount = 132,
        perColorCount = 11,
    ),
    HELICOPTER(
        id = "helicopter",
        label = "Helicopter Cube",
        shortLabel = "Helicopter",
        title = "Helicopter Cube Solver",
        subtitle = "12-axis edge-turning cube with 48 triangles (8 corners and 24 center petals). Checks parity and solves back to square.",
        stickerCount = 48,
        perColorCount = 8,
    );

    fun nxnSize(): Int? = when (this) {
        CUBE_2X2 -> 2
        CUBE_3X3 -> 3
        CUBE_4X4 -> 4
        CUBE_5X5 -> 5
        CUBE_6X6 -> 6
        CUBE_7X7 -> 7
        else -> null
    }

    val isBigCube: Boolean
        get() = this == CUBE_4X4 || this == CUBE_5X5 || this == CUBE_6X6 || this == CUBE_7X7

    companion object {
        fun fromId(id: String): PuzzleType = entries.firstOrNull { it.id == id } ?: CUBE_3X3
    }
}

enum class AppTab { SOLVER, PATTERNS, NOTATION, GUIDE }

enum class CameraPreset { ISO, FRONT, BACK }

enum class SliceModeNxN(val label: String) {
    OUTER("Outer"),
    WIDE("2-wide"),
    WIDE3("3-wide"),
    INNER("Inner 2"),
    INNER3("Inner 3"),
}

data class ColorMeta(
    val id: String,
    val name: String,
    val faceLabel: String,
    val color: Color,
    val textOnColor: Color,
    val borderColor: Color,
)

data class SolutionPhase(
    val name: String,
    val start: Int,
    val count: Int,
)

data class SolveResponse(
    val ok: Boolean,
    val moves: List<String> = emptyList(),
    val phases: List<SolutionPhase> = emptyList(),
    val error: String? = null,
)

data class ValidationResponse(
    val valid: Boolean,
    val error: String? = null,
)

data class ScrambleResponse(
    val moves: List<String>,
    val stickers: List<String>,
    val centerOri: IntArray,
)

data class ApplyResponse(
    val stickers: List<String>,
    val centerOri: IntArray,
)

data class PuzzlePattern(
    val id: String,
    val name: String,
    val subtitle: String,
    val moves: List<String>,
)

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x,
    )
    fun length(): Float = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
    }
    fun rotateAxisAngle(axis: Vec3, rad: Float): Vec3 {
        val k = axis.normalized()
        val c = cos(rad)
        val s = sin(rad)
        val kCrossV = k.cross(this)
        val kDotV = k.dot(this)
        return Vec3(
            x * c + kCrossV.x * s + k.x * kDotV * (1f - c),
            y * c + kCrossV.y * s + k.y * kDotV * (1f - c),
            z * c + kCrossV.z * s + k.z * kDotV * (1f - c),
        )
    }
}

data class Vec2(val x: Float, val y: Float)

data class GhostFaceletGeom(
    val stickerIndex: Int,
    val face: String,
    val ix: Int,
    val iy: Int,
    val iz: Int,
    val normal: Vec3,
    val poly3D: List<Vec3>,
    val poly2D: List<Vec2>,
)

data class GhostPieceGeom(
    val ix: Int,
    val iy: Int,
    val iz: Int,
    val centroid: Vec3,
    val isCenterFace: String?,
    val bodyTris: List<Triple<Vec3, Vec3, Vec3>>,
    val facelets: List<GhostFaceletGeom>,
)

data class GhostGeomData(
    val shellHalf: Float,
    val ax: Vec3,
    val ay: Vec3,
    val az: Vec3,
    val pieces: List<GhostPieceGeom>,
    val faceletsByIndex: List<GhostFaceletGeom>,
)

data class MegaFaceGeom(
    val face: String,
    val normal: Vec3,
    val right: Vec3,
    val up: Vec3,
    val vertices2D: List<Vec2>,
    val vertices3D: List<Vec3>,
    val stickerPolygons2D: List<List<Vec2>>,
    val stickerPolygons3D: List<List<Vec3>>,
    val neighborsCW: List<String>,
)

data class MegaminxGeomData(
    val faceOrder: List<String>,
    val faces: Map<String, MegaFaceGeom>,
    val centroids: List<Vec3>,
)

data class HeliFaceletGeom(
    val stickerIndex: Int,
    val face: String,
    val normal: Vec3,
    val poly3D: List<Vec3>,
    val poly2D: List<Vec2>,
    val pieceIndex: Int,
)

data class HeliGeomData(
    val shellHalf: Float,
    val edgeAxes: Map<String, Vec3>,
    val moves: List<String>,
    val faceletsByIndex: List<HeliFaceletGeom>,
    val coreTris: List<Triple<Vec3, Vec3, Vec3>>,
)

data class PuzzleGeometries(
    val ghost: GhostGeomData,
    val megaminx: MegaminxGeomData,
    val helicopter: HeliGeomData,
)

data class AnimRequest(
    val id: Long,
    val move: String,
    val fromStickers: List<String>,
    val fromCenterOri: IntArray,
    val nextStickers: List<String>,
    val nextCenterOri: IntArray,
    val durationMs: Long,
)

object PuzzleConstants {
    val BLANK_COLOR = Color(0xFFCBD5E1)
    val CUBE_FACE_ORDER = listOf("U", "R", "F", "D", "L", "B")
    val PYRAMINX_FACE_ORDER = listOf("F", "R", "L", "D")
    val MEGAMINX_FACE_ORDER = listOf("U", "F", "R", "BR", "BL", "L", "DL", "DR", "DBR", "DB", "DBL", "D")
    val HELICOPTER_MOVES = listOf("UF", "UR", "UB", "UL", "FR", "FL", "BR", "BL", "DF", "DR", "DB", "DL")

    val CENTER_3X3 = setOf(4, 13, 22, 31, 40, 49)
    val ANCHOR_2X2 = setOf(14, 18, 23)
    val CENTER_5X5 = setOf(12, 37, 62, 87, 112, 137)
    val CENTER_7X7 = setOf(24, 73, 122, 171, 220, 269)
    val CENTER_MEGAMINX = (0 until 12).map { it * 11 + 10 }.toSet()

    val CUBE_PALETTE: Map<String, ColorMeta> = mapOf(
        "U" to ColorMeta("U", "White", "Top (U)", Color(0xFFFFFFFF), Color(0xFF0F172A), Color(0xFFCBD5E1)),
        "R" to ColorMeta("R", "Red", "Right (R)", Color(0xFFDC2626), Color.White, Color(0xFFB91C1C)),
        "F" to ColorMeta("F", "Green", "Front (F)", Color(0xFF16A34A), Color.White, Color(0xFF15803D)),
        "D" to ColorMeta("D", "Yellow", "Bottom (D)", Color(0xFFFACC15), Color(0xFF0F172A), Color(0xFFCA8A04)),
        "L" to ColorMeta("L", "Orange", "Left (L)", Color(0xFFEA580C), Color.White, Color(0xFFC2410C)),
        "B" to ColorMeta("B", "Blue", "Back (B)", Color(0xFF2563EB), Color.White, Color(0xFF1D4ED8)),
    )

    val PYRAMINX_PALETTE: Map<String, ColorMeta> = mapOf(
        "F" to ColorMeta("F", "Green", "Front (F)", Color(0xFF16A34A), Color.White, Color(0xFF15803D)),
        "R" to ColorMeta("R", "Red", "Right (R)", Color(0xFFDC2626), Color.White, Color(0xFFB91C1C)),
        "L" to ColorMeta("L", "Blue", "Left (L)", Color(0xFF2563EB), Color.White, Color(0xFF1D4ED8)),
        "D" to ColorMeta("D", "Yellow", "Bottom (D)", Color(0xFFFACC15), Color(0xFF0F172A), Color(0xFFCA8A04)),
    )

    val MEGAMINX_PALETTE: Map<String, ColorMeta> = mapOf(
        "U" to ColorMeta("U", "White", "Top (U)", Color(0xFFFFFFFF), Color(0xFF0F172A), Color(0xFFCBD5E1)),
        "F" to ColorMeta("F", "Green", "Front (F)", Color(0xFF16A34A), Color.White, Color(0xFF15803D)),
        "R" to ColorMeta("R", "Red", "Upper-Right (R)", Color(0xFFDC2626), Color.White, Color(0xFFB91C1C)),
        "BR" to ColorMeta("BR", "Blue", "Back-Right (BR)", Color(0xFF2563EB), Color.White, Color(0xFF1D4ED8)),
        "BL" to ColorMeta("BL", "Purple", "Back-Left (BL)", Color(0xFF7C3AED), Color.White, Color(0xFF6D28D9)),
        "L" to ColorMeta("L", "Orange", "Upper-Left (L)", Color(0xFFEA580C), Color.White, Color(0xFFC2410C)),
        "DL" to ColorMeta("DL", "Sky", "Down-Left (DL)", Color(0xFF0EA5E9), Color.White, Color(0xFF0284C7)),
        "DR" to ColorMeta("DR", "Lime", "Down-Right (DR)", Color(0xFF84CC16), Color(0xFF0F172A), Color(0xFF65A30D)),
        "DBR" to ColorMeta("DBR", "Pink", "Down-Back-R (DBR)", Color(0xFFEC4899), Color.White, Color(0xFFDB2777)),
        "DB" to ColorMeta("DB", "Cream", "Down-Back (DB)", Color(0xFFFDE68A), Color(0xFF0F172A), Color(0xFFD97706)),
        "DBL" to ColorMeta("DBL", "Teal", "Down-Back-L (DBL)", Color(0xFF14B8A6), Color(0xFF0F172A), Color(0xFF0D9488)),
        "D" to ColorMeta("D", "Yellow", "Bottom (D)", Color(0xFFFACC15), Color(0xFF0F172A), Color(0xFFCA8A04)),
    )

    val DEFAULT_PATTERNS: Map<PuzzleType, List<PuzzlePattern>> = mapOf(
        PuzzleType.CUBE_2X2 to listOf(
            PuzzlePattern("checker-2", "2x2 Checkerboard", "Symmetric alternating two-color faces", "R2 F2 U2 R2 U2".split(" ")),
            PuzzlePattern("orb-2", "3-Corner Twist", "Quick diagonal 3-corner orientation twist", "R U R' U R U2 R' U2".split(" ")),
            PuzzlePattern("t-perm-2", "T-Perm Swap", "Classic adjacent 2-corner permutation", "R U R' U' R' F R2 U' R' U' R U R' F'".split(" ")),
        ),
        PuzzleType.CUBE_3X3 to listOf(
            PuzzlePattern("checkerboard", "Checkerboard", "Symmetric alternating pattern on all 6 faces", "U2 D2 R2 L2 F2 B2".split(" ")),
            PuzzlePattern("cube-in-cube", "Cube in a Cube", "Nested 3D inner-cube illusion", "F L F U' R U F2 L2 U' L' B D' B' L2 U".split(" ")),
            PuzzlePattern("six-spots", "Six Spots", "Cycles all 6 center stickers", "U D' R L' F B' U D'".split(" ")),
            PuzzlePattern("superflip", "Superflip", "Flips all 12 edge pieces in place", "U R2 F B R B2 R U2 L B2 R U' D' R2 F R' L B2 U2 F2".split(" ")),
        ),
        PuzzleType.CUBE_4X4 to listOf(
            PuzzlePattern("checker-4", "4x4 Checkerboard", "Symmetric checkerboard across 16 stickers per face", "Uw2 Rw2 Fw2 U2 D2 R2 L2 F2 B2".split(" ")),
            PuzzlePattern("cube-in-cube-4", "4-Layer Cube in Cube", "Nested 3D inner-cube effect", "F L F U' R U F2 L2 U' L' B D' B' L2 U 2F 2L 2F 2U' 2R 2U 2F2 2L2 2U' 2L' 2B 2D' 2B' 2L2 2U".split(" ")),
            PuzzlePattern("oll-parity-4", "4x4 OLL Edge Parity", "Classic single-dedge flip found only on even cubes", "2R2 B2 U2 2L U2 2R' U2 2R U2 F2 2R F2 2L' B2 2R2".split(" ")),
        ),
        PuzzleType.CUBE_5X5 to listOf(
            PuzzlePattern("checker-5", "5x5 Checkerboard", "Symmetric checkerboard across 25 stickers per face", "Uw2 Dw2 Rw2 Lw2 Fw2 Bw2 U2 D2 R2 L2 F2 B2".split(" ")),
            PuzzlePattern("cube-in-cube-5", "5-Layer Cube in Cube", "Nested 3D inner-cube effect on the 5x5", "F L F U' R U F2 L2 U' L' B D' B' L2 U 2F 2L 2F 2U' 2R 2U 2F2 2L2 2U' 2L' 2B 2D' 2B' 2L2 2U".split(" ")),
            PuzzlePattern("dots-5", "3x3 Center Dots", "Swaps the full 3x3 center cluster across all 6 faces", "Uw Dw' Rw Lw' Fw Bw' Uw Dw'".split(" ")),
        ),
        PuzzleType.CUBE_6X6 to listOf(
            PuzzlePattern("checker-6", "6x6 Checkerboard", "Alternating checkerboard across 36 stickers per face", "3Uw2 3Rw2 3Fw2 2U2 2D2 2R2 2L2 2F2 2B2 U2 D2 R2 L2 F2 B2".split(" ")),
            PuzzlePattern("rings-6", "6x6 Concentric Rings", "Swaps the 4x4 inner center clusters across faces", "3U 3D' 3R 3L' 3F 3B' 3U 3D' 2U 2D' 2R 2L' 2F 2B' 2U 2D'".split(" ")),
            PuzzlePattern("cube-in-cube-6", "6-Layer Cube in Cube", "Multi-layered nested cube illusion on the 6x6", "Uw Dw' Rw Lw' Fw Bw' Uw Dw' 3U2 3D2 3R2 3L2 3F2 3B2".split(" ")),
        ),
        PuzzleType.CUBE_7X7 to listOf(
            PuzzlePattern("checker-7", "7x7 Checkerboard", "Symmetric checkerboard across 49 stickers per face", "3Uw2 3Dw2 3Rw2 3Lw2 3Fw2 3Bw2 2U2 2D2 2R2 2L2 2F2 2B2 U2 D2 R2 L2 F2 B2".split(" ")),
            PuzzlePattern("flowers-7", "7x7 3-Tier Flower", "Cycles the nested 5x5 center rings across faces", "3Uw 3Dw' 3Rw 3Lw' 3Fw 3Bw' 3Uw 3Dw' 2U 2D' 2R 2L' 2F 2B' 2U 2D'".split(" ")),
            PuzzlePattern("cross-7", "7x7 Multi-Layer Cross", "Symmetric cross pattern across all 6 faces", "M2 E2 S2 3U2 3D2 3R2 3L2 3F2 3B2".split(" ")),
        ),
        PuzzleType.GHOST to listOf(
            PuzzlePattern("ghost-checker", "Ghost Checkerboard", "Swaps opposite edges & corners into a symmetric polyhedron", "U2 D2 R2 L2 F2 B2".split(" ")),
            PuzzlePattern("ghost-spikes", "Asymmetric Spikes", "Turns all 6 faces for maximum shape-shifting effect", "R U' F L' D B'".split(" ")),
            PuzzlePattern("ghost-cube-in-cube", "Ghost Cube-in-Cube", "Layered corner-and-edge shape transformation", "F L F U' R U F2 L2 U' L' B D' B' L2 U".split(" ")),
            PuzzlePattern("ghost-center-twist", "180° Center Twist", "Rotates the top center 180° while all other pieces align", "R L U2 R' L' U R L U2 R' L' U".split(" ")),
        ),
        PuzzleType.PYRAMINX to listOf(
            PuzzlePattern("pyr-3edge", "3-Edge Cycle", "Cycles 3 edges on the top layer", "R U R' U R U R'".split(" ")),
            PuzzlePattern("pyr-flip2", "2-Edge Flip", "Symmetric flip of two front edges", "R L' R L U' L U' L'".split(" ")),
            PuzzlePattern("pyr-tips", "4-Tip Twist", "Twists all 4 triangular tips", "u l r b".split(" ")),
        ),
        PuzzleType.MEGAMINX to listOf(
            PuzzlePattern("mega-superflip", "5-Pointed Star", "Symmetric star pattern on the top and bottom faces", "U F R U F' R' D DR DB DR' DB' D'".split(" ")),
            PuzzlePattern("mega-checker", "Chromatic Checkerboard", "Permutes all 12 pentagonal faces for vibrant stripes", "U2 D2 F2 DB2 R2 DBL2 BR2 DL2 BL2 DR2 L2 DBR2".split(" ")),
            PuzzlePattern("mega-ring", "Pentagonal Spiral", "Cycles the upper ring into a continuous 5-color swirl", "F R BR BL L U' L' BL' BR' R' F' U".split(" ")),
            PuzzlePattern("mega-3cycle", "3-Corner Cycle", "Pure 3-corner permutation on the top face", "R' DR R U R' DR' R U'".split(" ")),
        ),
        PuzzleType.HELICOPTER to listOf(
            PuzzlePattern("heli-checker", "Petal Checkerboard", "Swaps center petals diagonally across symmetric orbits", "UF UR UF UR UF UR DF DR DF DR DF DR".split(" ")),
            PuzzlePattern("heli-wings", "3-Petal Chopper Cycle", "Preserves 8 corners while cycling 3 top center petals", "UF UL UF FL UF UL UF FL".split(" ")),
            PuzzlePattern("heli-cross", "4-Edge Cross", "Alternating top and bottom edge turns for a cross", "UF UB DF DB FR BL".split(" ")),
            PuzzlePattern("heli-twist", "Opposite Corner Twist", "Contrasting corner twists across diagonal edges", "UF DR FR BL UR DL".split(" ")),
        ),
    )

    fun paletteFor(puzzle: PuzzleType): Map<String, ColorMeta> = when (puzzle) {
        PuzzleType.PYRAMINX -> PYRAMINX_PALETTE
        PuzzleType.MEGAMINX -> MEGAMINX_PALETTE
        else -> CUBE_PALETTE
    }

    fun faceOrderFor(puzzle: PuzzleType): List<String> = when (puzzle) {
        PuzzleType.PYRAMINX -> PYRAMINX_FACE_ORDER
        PuzzleType.MEGAMINX -> MEGAMINX_FACE_ORDER
        else -> CUBE_FACE_ORDER
    }

    fun lockedIndicesFor(puzzle: PuzzleType): Set<Int> = when (puzzle) {
        PuzzleType.CUBE_2X2 -> ANCHOR_2X2
        PuzzleType.CUBE_3X3, PuzzleType.GHOST -> CENTER_3X3
        PuzzleType.CUBE_5X5 -> CENTER_5X5
        PuzzleType.CUBE_7X7 -> CENTER_7X7
        PuzzleType.MEGAMINX -> CENTER_MEGAMINX
        else -> emptySet()
    }

    fun colorForSticker(puzzle: PuzzleType, sticker: String): Color {
        if (sticker == "X") return BLANK_COLOR
        return paletteFor(puzzle)[sticker]?.color ?: BLANK_COLOR
    }

    fun createSolvedLocal(puzzle: PuzzleType): List<String> {
        val faces = faceOrderFor(puzzle)
        val perFace = puzzle.stickerCount / faces.size
        return faces.flatMap { f -> List(perFace) { f } }
    }

    fun createBlankLocal(puzzle: PuzzleType): List<String> {
        val faces = faceOrderFor(puzzle)
        val perFace = puzzle.stickerCount / faces.size
        val locked = lockedIndicesFor(puzzle)
        val solved = createSolvedLocal(puzzle)
        return List(puzzle.stickerCount) { idx ->
            if (idx in locked) solved[idx] else "X"
        }
    }

    fun easeMagneticTurn(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        val smooth = if (t < 0.5f) {
            4f * t * t * t
        } else {
            1f - (-2f * t + 2f).pow(3) / 2f
        }
        if (t > 0.72f) {
            val u = (t - 0.72f) / 0.28f
            val snap = sin(u * PI.toFloat()) * exp(-u * 1.9f) * 0.048f
            return smooth + snap
        }
        return smooth
    }

    fun describeMoveFallback(puzzle: PuzzleType, move: String): String {
        val suffix = when {
            move.endsWith("2'") -> "2'"
            move.endsWith("2") -> "2"
            move.endsWith("'") -> "'"
            else -> ""
        }
        val base = if (suffix.isEmpty()) move else move.dropLast(suffix.length)
        return when (puzzle) {
            PuzzleType.PYRAMINX -> {
                val names = mapOf("u" to "Top", "l" to "Left", "r" to "Right", "b" to "Back")
                val v = names[base.lowercase()] ?: base
                val part = if (base.first().isLowerCase()) "$v tip" else "$v layer"
                val dir = if (suffix == "'") "counter-clockwise 120°" else "clockwise 120°"
                "Rotate $part $dir"
            }
            PuzzleType.MEGAMINX -> {
                val deg = if (suffix.startsWith("2")) "144°" else "72°"
                val dir = if (suffix.endsWith("'")) "counter-clockwise" else "clockwise"
                "Rotate $base face $dir $deg"
            }
            PuzzleType.HELICOPTER -> "Flip $base edge 180°"
            else -> {
                val faceNames = mapOf(
                    "U" to "Top (White)", "R" to "Right (Red)", "F" to "Front (Green)",
                    "D" to "Bottom (Yellow)", "L" to "Left (Orange)", "B" to "Back (Blue)",
                )
                val dir = when (suffix) {
                    "2" -> "180°"
                    "'" -> "counter-clockwise 90°"
                    else -> "clockwise 90°"
                }
                when {
                    base == "M" -> "Rotate middle slice (L) $dir"
                    base == "E" -> "Rotate equator slice (D) $dir"
                    base == "S" -> "Rotate standing slice (F) $dir"
                    base.startsWith("3") && base.endsWith("w") -> "Rotate 3 outer layers of ${faceNames[base[1].toString()] ?: base} $dir"
                    base.endsWith("w") -> "Rotate 2 outer layers of ${faceNames[base[0].toString()] ?: base} $dir"
                    base.startsWith("2") -> "Rotate 2nd inner slice of ${faceNames[base[1].toString()] ?: base} $dir"
                    base.startsWith("3") -> "Rotate 3rd inner slice of ${faceNames[base[1].toString()] ?: base} $dir"
                    else -> "Rotate ${faceNames[base] ?: base} face $dir"
                }
            }
        }
    }
}
