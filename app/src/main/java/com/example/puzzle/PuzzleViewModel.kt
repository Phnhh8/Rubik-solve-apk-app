package com.example.puzzle

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToLong

data class PuzzleUiState(
    val activeTab: AppTab = AppTab.SOLVER,
    val puzzle: PuzzleType = PuzzleType.CUBE_3X3,
    val stickers: List<String> = PuzzleConstants.createSolvedLocal(PuzzleType.CUBE_3X3),
    val ghostCenterOri: IntArray = IntArray(6),
    val selectedColor: String = "R",
    val paintOn3D: Boolean = true,
    val showFaceLabels: Boolean = true,
    val showTurnArrows: Boolean = true,
    val magnetView: Boolean = false,
    val magnetSound: Boolean = true,
    val sliceModeNxN: SliceModeNxN = SliceModeNxN.OUTER,
    val megaDoubleTurn: Boolean = false,
    val isSolving: Boolean = false,
    val errorMsg: String? = null,
    val infoMsg: String? = null,
    val solutionMoves: List<String> = emptyList(),
    val solutionPhases: List<SolutionPhase> = emptyList(),
    val solutionStates: List<List<String>> = emptyList(),
    val solutionCenterOris: List<IntArray> = emptyList(),
    val currentStep: Int = 0,
    val isPlaying: Boolean = false,
    val speedMultiplier: Float = 1.0f,
    val geometries: PuzzleGeometries? = null,
    val animRequest: AnimRequest? = null,
    val cameraPresetRequest: Pair<Long, CameraPreset>? = null,
    val engineReady: Boolean = false,
) {
    val hasSolution: Boolean get() = solutionMoves.isNotEmpty()
    val previewMove: String?
        get() = when {
            !hasSolution -> null
            currentStep == 0 -> solutionMoves.firstOrNull()
            currentStep < solutionMoves.size -> solutionMoves[currentStep - 1]
            else -> null
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PuzzleUiState) return false
        return activeTab == other.activeTab &&
            puzzle == other.puzzle &&
            stickers == other.stickers &&
            ghostCenterOri.contentEquals(other.ghostCenterOri) &&
            selectedColor == other.selectedColor &&
            paintOn3D == other.paintOn3D &&
            showFaceLabels == other.showFaceLabels &&
            showTurnArrows == other.showTurnArrows &&
            magnetView == other.magnetView &&
            magnetSound == other.magnetSound &&
            sliceModeNxN == other.sliceModeNxN &&
            megaDoubleTurn == other.megaDoubleTurn &&
            isSolving == other.isSolving &&
            errorMsg == other.errorMsg &&
            infoMsg == other.infoMsg &&
            solutionMoves == other.solutionMoves &&
            solutionPhases == other.solutionPhases &&
            currentStep == other.currentStep &&
            isPlaying == other.isPlaying &&
            speedMultiplier == other.speedMultiplier &&
            geometries == other.geometries &&
            animRequest == other.animRequest &&
            cameraPresetRequest == other.cameraPresetRequest &&
            engineReady == other.engineReady
    }

    override fun hashCode(): Int {
        var r = activeTab.hashCode()
        r = 31 * r + puzzle.hashCode()
        r = 31 * r + stickers.hashCode()
        r = 31 * r + ghostCenterOri.contentHashCode()
        r = 31 * r + selectedColor.hashCode()
        r = 31 * r + currentStep
        r = 31 * r + isPlaying.hashCode()
        r = 31 * r + isSolving.hashCode()
        r = 31 * r + (animRequest?.id?.hashCode() ?: 0)
        return r
    }
}

class PuzzleViewModel(application: Application) : AndroidViewModel(application) {
    private val engine = PuzzleEngineBridge(application.applicationContext)
    private val _uiState = MutableStateFlow(PuzzleUiState())
    val uiState: StateFlow<PuzzleUiState> = _uiState.asStateFlow()

    private var playJob: Job? = null
    private var nextAnimId = 1L
    private var nextCamId = 1L

    init {
        viewModelScope.launch {
            try {
                val geom = engine.loadGeometries()
                _uiState.update { it.copy(geometries = geom, engineReady = geom != null) }
            } catch (err: Throwable) {
                android.util.Log.e("PuzzleViewModel", "Failed to load puzzle geometries", err)
                _uiState.update { it.copy(engineReady = false) }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectPuzzle(next: PuzzleType) {
        if (next == _uiState.value.puzzle) return
        stopPlayback()
        _uiState.update {
            it.copy(
                puzzle = next,
                stickers = PuzzleConstants.createSolvedLocal(next),
                ghostCenterOri = IntArray(6),
                selectedColor = if (next == PuzzleType.PYRAMINX || next == PuzzleType.MEGAMINX) "F" else "R",
                sliceModeNxN = SliceModeNxN.OUTER,
                megaDoubleTurn = false,
                errorMsg = null,
                infoMsg = null,
                solutionMoves = emptyList(),
                solutionPhases = emptyList(),
                solutionStates = emptyList(),
                solutionCenterOris = emptyList(),
                currentStep = 0,
                isPlaying = false,
                animRequest = null,
            )
        }
    }

    fun selectColor(colorId: String) {
        _uiState.update { it.copy(selectedColor = colorId) }
    }

    fun togglePaintOn3D() = _uiState.update { it.copy(paintOn3D = !it.paintOn3D) }
    fun toggleFaceLabels() = _uiState.update { it.copy(showFaceLabels = !it.showFaceLabels) }
    fun toggleTurnArrows() = _uiState.update { it.copy(showTurnArrows = !it.showTurnArrows) }
    fun toggleMagnetView() = _uiState.update { it.copy(magnetView = !it.magnetView) }
    fun toggleMagnetSound() = _uiState.update { it.copy(magnetSound = !it.magnetSound) }
    fun setSliceModeNxN(mode: SliceModeNxN) = _uiState.update { it.copy(sliceModeNxN = mode) }
    fun setMegaDoubleTurn(enabled: Boolean) = _uiState.update { it.copy(megaDoubleTurn = enabled) }

    fun setCameraPreset(preset: CameraPreset) {
        _uiState.update { it.copy(cameraPresetRequest = nextCamId++ to preset) }
    }

    fun setSpeedMultiplier(speed: Float) {
        _uiState.update { it.copy(speedMultiplier = speed.coerceIn(0.5f, 3.0f)) }
    }

    fun paintSticker(index: Int, fromViewport3D: Boolean = false) {
        val state = _uiState.value
        if (state.isPlaying) return
        if (index < 0 || index >= state.stickers.size) return

        val locked = PuzzleConstants.lockedIndicesFor(state.puzzle)
        if (index in locked) {
            if (fromViewport3D) {
                val msg = when (state.puzzle) {
                    PuzzleType.GHOST -> "The 6 Ghost Cube center colors are fixed; their orientation aligns automatically when solved."
                    PuzzleType.CUBE_2X2 -> "The Down-Back-Left (DBL) corner is fixed as the orientation anchor for the 2x2 cube."
                    PuzzleType.MEGAMINX -> "The 12 pentagonal center stickers are fixed as color orientation references."
                    PuzzleType.CUBE_5X5 -> "The 6 middle center stickers are fixed as orientation references for the 5x5 cube."
                    PuzzleType.CUBE_7X7 -> "The 6 middle center stickers are fixed as orientation references for the 7x7 cube."
                    else -> "The 6 center stickers are fixed as color orientation references for the 3x3 cube."
                }
                _uiState.update { it.copy(infoMsg = msg, errorMsg = null) }
            }
            return
        }

        stopPlayback()
        val next = state.stickers.toMutableList()
        next[index] = state.selectedColor
        _uiState.update {
            it.copy(
                stickers = next,
                errorMsg = null,
                infoMsg = null,
                solutionMoves = emptyList(),
                solutionPhases = emptyList(),
                solutionStates = emptyList(),
                solutionCenterOris = emptyList(),
                currentStep = 0,
            )
        }
    }

    fun applyManualMove(move: String, switchToSolver: Boolean = false) {
        val state = _uiState.value
        if (state.isPlaying) return
        stopPlayback()
        viewModelScope.launch {
            runCatching {
                val fromStickers = state.stickers
                val fromOri = state.ghostCenterOri.copyOf()
                val res = engine.applyMoves(state.puzzle, fromStickers, listOf(move), fromOri)
                val isBig = state.puzzle.isBigCube || state.puzzle == PuzzleType.MEGAMINX
                val isDouble = move.endsWith("2") || move.endsWith("2'") || state.puzzle == PuzzleType.HELICOPTER
                val anim = AnimRequest(
                    id = nextAnimId++,
                    move = move,
                    fromStickers = fromStickers,
                    fromCenterOri = fromOri,
                    nextStickers = res.stickers,
                    nextCenterOri = res.centerOri,
                    durationMs = if (isBig) 210L else 230L,
                )
                if (state.magnetSound) MagneticAudio.playSnap(isDouble, isBig)
                _uiState.update {
                    it.copy(
                        activeTab = if (switchToSolver) AppTab.SOLVER else it.activeTab,
                        stickers = res.stickers,
                        ghostCenterOri = res.centerOri,
                        errorMsg = null,
                        infoMsg = null,
                        solutionMoves = emptyList(),
                        solutionPhases = emptyList(),
                        solutionStates = emptyList(),
                        solutionCenterOris = emptyList(),
                        currentStep = 0,
                        animRequest = anim,
                    )
                }
            }
        }
    }

    fun scramble() {
        stopPlayback()
        val p = _uiState.value.puzzle
        viewModelScope.launch {
            runCatching {
                val res = engine.scramble(p)
                _uiState.update {
                    it.copy(
                        stickers = res.stickers,
                        ghostCenterOri = res.centerOri,
                        errorMsg = null,
                        infoMsg = "Randomly scrambled (${res.moves.joinToString(" ")})",
                        solutionMoves = emptyList(),
                        solutionPhases = emptyList(),
                        solutionStates = emptyList(),
                        solutionCenterOris = emptyList(),
                        currentStep = 0,
                        animRequest = null,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMsg = err.message ?: "Unable to scramble puzzle.") }
            }
        }
    }

    fun reset() {
        stopPlayback()
        val p = _uiState.value.puzzle
        _uiState.update {
            it.copy(
                stickers = PuzzleConstants.createSolvedLocal(p),
                ghostCenterOri = IntArray(6),
                errorMsg = null,
                infoMsg = null,
                solutionMoves = emptyList(),
                solutionPhases = emptyList(),
                solutionStates = emptyList(),
                solutionCenterOris = emptyList(),
                currentStep = 0,
                animRequest = null,
            )
        }
    }

    fun clearToBlank() {
        stopPlayback()
        val p = _uiState.value.puzzle
        val msg = when (p) {
            PuzzleType.CUBE_2X2 -> "Cleared stickers. Paint all 24 stickers (DBL anchor corner stays fixed)."
            PuzzleType.CUBE_5X5 -> "Cleared stickers. Paint all 150 stickers to match your physical 5x5 cube."
            PuzzleType.CUBE_7X7 -> "Cleared stickers. Paint all 294 stickers to match your physical 7x7 cube."
            PuzzleType.CUBE_4X4, PuzzleType.CUBE_6X6 -> "Cleared all ${p.stickerCount} stickers. Select a color and paint your ${p.shortLabel} cube."
            PuzzleType.GHOST -> "Cleared Ghost Cube pieces. Paint all 54 asymmetric pieces."
            PuzzleType.MEGAMINX -> "Cleared stickers. Paint all 132 stickers across 12 faces."
            PuzzleType.HELICOPTER -> "Cleared all 48 triangles. Select a color and paint your Helicopter Cube."
            PuzzleType.PYRAMINX -> "Cleared all 36 triangles. Select a color and paint your Pyraminx."
            PuzzleType.CUBE_3X3 -> "Cleared outer stickers. Select a color and paint your 3x3 cube."
        }
        _uiState.update {
            it.copy(
                stickers = PuzzleConstants.createBlankLocal(p),
                ghostCenterOri = IntArray(6),
                errorMsg = null,
                infoMsg = msg,
                solutionMoves = emptyList(),
                solutionPhases = emptyList(),
                solutionStates = emptyList(),
                solutionCenterOris = emptyList(),
                currentStep = 0,
                animRequest = null,
            )
        }
    }

    fun applyPattern(pattern: PuzzlePattern) {
        stopPlayback()
        val p = _uiState.value.puzzle
        viewModelScope.launch {
            runCatching {
                val base = PuzzleConstants.createSolvedLocal(p)
                val res = engine.applyMoves(p, base, pattern.moves, IntArray(6))
                _uiState.update {
                    it.copy(
                        activeTab = AppTab.SOLVER,
                        stickers = res.stickers,
                        ghostCenterOri = res.centerOri,
                        errorMsg = null,
                        infoMsg = "Applied pattern \"${pattern.name}\". Tap \"Solve ${p.label}\" to find the solution.",
                        solutionMoves = emptyList(),
                        solutionPhases = emptyList(),
                        solutionStates = emptyList(),
                        solutionCenterOris = emptyList(),
                        currentStep = 0,
                        animRequest = null,
                    )
                }
            }
        }
    }

    fun solve() {
        stopPlayback()
        val state = _uiState.value
        if (state.isSolving) return
        val p = state.puzzle
        val snapshot = state.stickers.toList()
        val oriSnapshot = state.ghostCenterOri.copyOf()

        viewModelScope.launch {
            _uiState.update { it.copy(isSolving = true, errorMsg = null, infoMsg = null, activeTab = AppTab.SOLVER) }
            try {
                val validation = engine.validate(p, snapshot)
                if (!validation.valid) {
                    _uiState.update {
                        it.copy(isSolving = false, errorMsg = validation.error ?: "Invalid ${p.label} state.")
                    }
                    return@launch
                }
                if (engine.isSolved(p, snapshot, oriSnapshot)) {
                    _uiState.update {
                        it.copy(isSolving = false, infoMsg = "The ${p.label} is already solved!")
                    }
                    return@launch
                }

                val sol = engine.solve(p, snapshot, oriSnapshot)
                if (!sol.ok) {
                    _uiState.update {
                        it.copy(isSolving = false, errorMsg = sol.error ?: "Unable to find a solution.")
                    }
                    return@launch
                }
                if (sol.moves.isEmpty()) {
                    _uiState.update {
                        it.copy(isSolving = false, infoMsg = "The puzzle is already in a solved state!")
                    }
                    return@launch
                }

                // Precompute state timeline for instant scrubbing & step animations
                val states = mutableListOf(snapshot)
                val oris = mutableListOf(oriSnapshot)
                var cur = snapshot
                var curOri = oriSnapshot
                for (m in sol.moves) {
                    val stepRes = engine.applyMoves(p, cur, listOf(m), curOri)
                    cur = stepRes.stickers
                    curOri = stepRes.centerOri
                    states.add(cur)
                    oris.add(curOri)
                }

                _uiState.update {
                    it.copy(
                        isSolving = false,
                        solutionMoves = sol.moves,
                        solutionPhases = sol.phases,
                        solutionStates = states,
                        solutionCenterOris = oris,
                        currentStep = 0,
                        animRequest = null,
                    )
                }
            } catch (err: Throwable) {
                _uiState.update {
                    it.copy(isSolving = false, errorMsg = err.message ?: "Solver encountered an unexpected error.")
                }
            }
        }
    }

    private fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        _uiState.update { it.copy(isPlaying = false) }
    }

    private fun triggerStepForward(stepIdx: Int): Long {
        val state = _uiState.value
        if (stepIdx < 0 || stepIdx >= state.solutionMoves.size || state.solutionStates.isEmpty()) return 0L
        val move = state.solutionMoves[stepIdx]
        val nextStep = stepIdx + 1
        val fromS = state.solutionStates[stepIdx]
        val fromO = state.solutionCenterOris[stepIdx]
        val nextS = state.solutionStates[nextStep]
        val nextO = state.solutionCenterOris[nextStep]
        val isDouble = move.endsWith("2") || move.endsWith("2'")
        val isBig = state.puzzle.isBigCube || state.puzzle == PuzzleType.MEGAMINX
        val baseMs = if (isBig) {
            if (isDouble) 220f else 160f
        } else {
            if (isDouble) 340f else 260f
        }
        val durationMs = max(55L, (baseMs / state.speedMultiplier).roundToLong())
        if (state.magnetSound) MagneticAudio.playSnap(isDouble, isBig)

        _uiState.update {
            it.copy(
                stickers = nextS,
                ghostCenterOri = nextO,
                currentStep = nextStep,
                animRequest = AnimRequest(
                    id = nextAnimId++,
                    move = move,
                    fromStickers = fromS,
                    fromCenterOri = fromO,
                    nextStickers = nextS,
                    nextCenterOri = nextO,
                    durationMs = durationMs,
                ),
            )
        }
        val pauseMs = max(25L, ((if (isBig) 55f else 135f) / state.speedMultiplier).roundToLong())
        return durationMs + pauseMs
    }

    fun togglePlay() {
        val state = _uiState.value
        if (state.solutionMoves.isEmpty() || state.solutionStates.isEmpty()) return
        if (state.isPlaying) {
            stopPlayback()
            return
        }
        if (state.currentStep >= state.solutionMoves.size) {
            _uiState.update {
                it.copy(
                    currentStep = 0,
                    stickers = it.solutionStates.first(),
                    ghostCenterOri = it.solutionCenterOris.first(),
                )
            }
        }
        _uiState.update { it.copy(isPlaying = true) }
        playJob = viewModelScope.launch {
            while (_uiState.value.isPlaying && _uiState.value.currentStep < _uiState.value.solutionMoves.size) {
                val waitMs = triggerStepForward(_uiState.value.currentStep)
                if (waitMs <= 0L) break
                delay(waitMs)
            }
            _uiState.update { it.copy(isPlaying = false) }
        }
    }

    fun stepForward() {
        stopPlayback()
        val state = _uiState.value
        if (state.currentStep >= state.solutionMoves.size) return
        triggerStepForward(state.currentStep)
    }

    fun stepBackward() {
        stopPlayback()
        val state = _uiState.value
        if (state.currentStep <= 0 || state.solutionStates.isEmpty()) return
        val prevStep = state.currentStep - 1
        val origMove = state.solutionMoves[prevStep]
        viewModelScope.launch {
            val inv = runCatching { engine.invertMove(state.puzzle, origMove) }.getOrDefault(origMove)
            val fromS = state.solutionStates[state.currentStep]
            val fromO = state.solutionCenterOris[state.currentStep]
            val prevS = state.solutionStates[prevStep]
            val prevO = state.solutionCenterOris[prevStep]
            val durationMs = max(75L, (220f / state.speedMultiplier).roundToLong())
            if (state.magnetSound) MagneticAudio.playSnap(origMove.endsWith("2"), state.puzzle.isBigCube)
            _uiState.update {
                it.copy(
                    stickers = prevS,
                    ghostCenterOri = prevO,
                    currentStep = prevStep,
                    animRequest = AnimRequest(
                        id = nextAnimId++,
                        move = inv,
                        fromStickers = fromS,
                        fromCenterOri = fromO,
                        nextStickers = prevS,
                        nextCenterOri = prevO,
                        durationMs = durationMs,
                    ),
                )
            }
        }
    }

    fun jumpToStep(step: Int) {
        stopPlayback()
        val state = _uiState.value
        if (state.solutionStates.isEmpty()) return
        val clamped = step.coerceIn(0, state.solutionMoves.size)
        _uiState.update {
            it.copy(
                currentStep = clamped,
                stickers = it.solutionStates[clamped],
                ghostCenterOri = it.solutionCenterOris[clamped],
                animRequest = null,
            )
        }
    }

    fun selectSolutionMove(moveIdx: Int) {
        stopPlayback()
        if (moveIdx < 0 || moveIdx >= _uiState.value.solutionMoves.size) return
        triggerStepForward(moveIdx)
    }

    override fun onCleared() {
        super.onCleared()
        playJob?.cancel()
        engine.destroy()
    }
}
