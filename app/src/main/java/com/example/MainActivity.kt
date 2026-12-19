package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.puzzle.AppTab
import com.example.puzzle.CameraPreset
import com.example.puzzle.PuzzleType
import com.example.puzzle.PuzzleUiState
import com.example.puzzle.PuzzleViewModel
import com.example.ui.components.ManualTurnsDock
import com.example.ui.components.SolutionPlayer
import com.example.ui.net.PuzzleNet2D
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.NotationScreen
import com.example.ui.screens.PatternsScreen
import com.example.ui.theme.AppColors
import com.example.ui.theme.RubikSolverTheme
import com.example.ui.viewport.PuzzleViewport3D

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RubikSolverTheme {
                RubikSolverApp()
            }
        }
    }
}

private data class NavItem(
    val tab: AppTab,
    val labelRes: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val NAV_ITEMS = listOf(
    NavItem(AppTab.SOLVER, R.string.nav_solver, Icons.Outlined.ViewInAr, Icons.Filled.ViewInAr),
    NavItem(AppTab.PATTERNS, R.string.nav_patterns, Icons.Outlined.GridView, Icons.Filled.GridView),
    NavItem(AppTab.NOTATION, R.string.nav_notation, Icons.Outlined.Translate, Icons.Outlined.Translate),
    NavItem(AppTab.GUIDE, R.string.nav_guide, Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
)

@Composable
fun RubikSolverApp(viewModel: PuzzleViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    if (state.activeTab != AppTab.SOLVER) {
        BackHandler { viewModel.selectTab(AppTab.SOLVER) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        Scaffold(
            containerColor = AppColors.Slate50,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Surface(
                    color = Color.White,
                    shadowElevation = 0.dp,
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Rubik Solver 3D",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = AppColors.Slate900,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Button(
                                onClick = { viewModel.solve() },
                                enabled = !state.isSolving,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Blue600),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("top_solve_button"),
                            ) {
                                if (state.isSolving) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Solving…", style = MaterialTheme.typography.labelLarge)
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(stringResource(R.string.action_solve), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        HorizontalDivider(color = AppColors.Slate200)
                    }
                }
            },
            bottomBar = {
                if (!isExpanded) {
                    NavigationBar(
                        containerColor = Color.White,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        for (item in NAV_ITEMS) {
                            val selected = state.activeTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.icon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AppColors.Blue600,
                                    selectedTextColor = AppColors.Blue600,
                                    indicatorColor = AppColors.Blue50,
                                    unselectedIconColor = AppColors.Slate500,
                                    unselectedTextColor = AppColors.Slate500,
                                ),
                                modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isExpanded) {
                    NavigationRail(
                        containerColor = Color.White,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.height(12.dp))
                        for (item in NAV_ITEMS) {
                            val selected = state.activeTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.icon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Puzzle Selector Strip (always visible so users can switch between all 10 puzzles on every tab)
                    PuzzleSelectorStrip(
                        selected = state.puzzle,
                        onSelect = viewModel::selectPuzzle,
                    )

                    when (state.activeTab) {
                        AppTab.SOLVER -> SolverWorkspace(
                            state = state,
                            isExpanded = isExpanded,
                            viewModel = viewModel,
                        )
                        AppTab.PATTERNS -> PatternsScreen(
                            puzzle = state.puzzle,
                            onApplyPattern = viewModel::applyPattern,
                        )
                        AppTab.NOTATION -> NotationScreen(
                            puzzle = state.puzzle,
                            onDemoMove = { mv -> viewModel.applyManualMove(mv, switchToSolver = true) },
                        )
                        AppTab.GUIDE -> GuideScreen(puzzle = state.puzzle)
                    }

                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun PuzzleSelectorStrip(
    selected: PuzzleType,
    onSelect: (PuzzleType) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (item in PuzzleType.entries) {
                val active = item == selected
                Surface(
                    onClick = { onSelect(item) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) AppColors.Slate900 else Color.Transparent,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("puzzle_tab_${item.id}"),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) Color.White else AppColors.Slate600,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SolverWorkspace(
    state: PuzzleUiState,
    isExpanded: Boolean,
    viewModel: PuzzleViewModel,
) {
    // Title & Quick Actions
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = state.puzzle.title,
                style = MaterialTheme.typography.displaySmall,
                color = AppColors.Slate900,
            )
            Text(
                text = state.puzzle.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.Slate600,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = viewModel::scramble,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, AppColors.Slate200),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = AppColors.Slate800),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("scramble_button"),
            ) {
                Icon(Icons.Outlined.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_scramble))
            }
            OutlinedButton(
                onClick = viewModel::clearToBlank,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, AppColors.Slate200),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = AppColors.Slate800),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("clear_button"),
            ) {
                Icon(Icons.Outlined.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_clear))
            }
            OutlinedButton(
                onClick = viewModel::reset,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, AppColors.Slate200),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = AppColors.Slate800),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("reset_button"),
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_reset))
            }
        }
    }

    if (isExpanded) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            ViewportCard(state = state, viewModel = viewModel, modifier = Modifier.weight(1.3f))
            NetCard(state = state, viewModel = viewModel, modifier = Modifier.weight(1f))
        }
    } else {
        ViewportCard(state = state, viewModel = viewModel, modifier = Modifier.fillMaxWidth())
        NetCard(state = state, viewModel = viewModel, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ViewportCard(
    state: PuzzleUiState,
    viewModel: PuzzleViewModel,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Viewport Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToggleToolChip(
                    label = if (state.paintOn3D) "3D Paint" else "Orbit only",
                    icon = Icons.Outlined.Brush,
                    active = state.paintOn3D,
                    activeBg = AppColors.Blue50,
                    activeBorder = AppColors.Blue200,
                    activeContent = AppColors.Blue700,
                    onClick = viewModel::togglePaintOn3D,
                    testTag = "toggle_paint_3d",
                )
                if (state.puzzle.nxnSize() != null) {
                    ToggleToolChip(
                        label = "Magnets",
                        icon = Icons.Outlined.Layers,
                        active = state.magnetView,
                        activeBg = AppColors.Sky50,
                        activeBorder = AppColors.Sky200,
                        activeContent = AppColors.Sky700,
                        onClick = viewModel::toggleMagnetView,
                        testTag = "toggle_magnets",
                    )
                }
                ToggleToolChip(
                    label = "Arrows",
                    icon = Icons.Outlined.Navigation,
                    active = state.showTurnArrows,
                    activeBg = AppColors.Orange50,
                    activeBorder = AppColors.Orange200,
                    activeContent = AppColors.Orange700,
                    onClick = viewModel::toggleTurnArrows,
                    testTag = "toggle_arrows",
                )
                ToggleToolChip(
                    label = "Labels",
                    icon = if (state.showFaceLabels) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    active = state.showFaceLabels,
                    activeBg = AppColors.Slate100,
                    activeBorder = AppColors.Slate300,
                    activeContent = AppColors.Slate900,
                    onClick = viewModel::toggleFaceLabels,
                    testTag = "toggle_labels",
                )
                IconButton(
                    onClick = viewModel::toggleMagnetSound,
                    modifier = Modifier.testTag("toggle_sound"),
                ) {
                    Icon(
                        imageVector = if (state.magnetSound) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                        contentDescription = stringResource(R.string.cd_toggle_sound),
                        tint = if (state.magnetSound) AppColors.Slate800 else AppColors.Slate400,
                    )
                }

                // Camera presets
                listOf(
                    CameraPreset.ISO to "Iso",
                    CameraPreset.FRONT to "Front",
                    CameraPreset.BACK to "Back",
                ).forEach { (preset, lbl) ->
                    Surface(
                        onClick = { viewModel.setCameraPreset(preset) },
                        shape = RoundedCornerShape(8.dp),
                        color = AppColors.Slate50,
                        border = BorderStroke(1.dp, AppColors.Slate200),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (preset == CameraPreset.ISO) {
                                Icon(
                                    imageVector = Icons.Outlined.CameraAlt,
                                    contentDescription = null,
                                    tint = AppColors.Slate500,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(lbl, style = MaterialTheme.typography.labelMedium, color = AppColors.Slate700)
                        }
                    }
                }
            }

            HorizontalDivider(color = AppColors.Slate200)

            // Native 3D Canvas Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(330.dp),
            ) {
                PuzzleViewport3D(
                    puzzle = state.puzzle,
                    stickers = state.stickers,
                    ghostCenterOri = state.ghostCenterOri,
                    geometries = state.geometries,
                    paintModeEnabled = state.paintOn3D && !state.isPlaying,
                    showFaceLabels = state.showFaceLabels,
                    showTurnArrows = state.showTurnArrows,
                    magnetView = state.magnetView,
                    previewMove = state.previewMove,
                    animRequest = state.animRequest,
                    cameraPresetRequest = state.cameraPresetRequest,
                    onStickerClick = { idx -> viewModel.paintSticker(idx, fromViewport3D = true) },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("puzzle_viewport_3d"),
                )

                // Subtle gesture hint pill
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = Color(0xCCFFFFFF),
                    border = BorderStroke(1.dp, AppColors.Slate200),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = null,
                            tint = AppColors.Slate600,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = if (state.paintOn3D) "Drag to orbit · Tap to paint" else "Drag to orbit",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate700,
                        )
                    }
                }
            }

            HorizontalDivider(color = AppColors.Slate200)

            // Primary Solve Action + Banners + Solution Player
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = { viewModel.solve() },
                    enabled = !state.isSolving,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Blue600),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("solve_puzzle_button"),
                ) {
                    if (state.isSolving) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_solving), style = MaterialTheme.typography.titleSmall)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Solve ${state.puzzle.label}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }

                state.errorMsg?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Red50,
                        border = BorderStroke(1.dp, AppColors.Red200),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = AppColors.Red600,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.Red900,
                            )
                        }
                    }
                }

                if (state.errorMsg == null && state.infoMsg != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Slate100,
                        border = BorderStroke(1.dp, AppColors.Slate200),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = AppColors.Blue600,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = state.infoMsg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.Slate800,
                            )
                        }
                    }
                }

                if (state.hasSolution) {
                    SolutionPlayer(
                        puzzle = state.puzzle,
                        moves = state.solutionMoves,
                        phases = state.solutionPhases,
                        currentStep = state.currentStep,
                        isPlaying = state.isPlaying,
                        speedMultiplier = state.speedMultiplier,
                        onTogglePlay = viewModel::togglePlay,
                        onStepForward = viewModel::stepForward,
                        onStepBackward = viewModel::stepBackward,
                        onJumpToStep = viewModel::jumpToStep,
                        onSelectMove = viewModel::selectSolutionMove,
                        onChangeSpeed = viewModel::setSpeedMultiplier,
                    )
                }
            }

            HorizontalDivider(color = AppColors.Slate200)

            ManualTurnsDock(
                puzzle = state.puzzle,
                sliceModeNxN = state.sliceModeNxN,
                megaDoubleTurn = state.megaDoubleTurn,
                disabled = state.isPlaying,
                onSelectSliceMode = viewModel::setSliceModeNxN,
                onToggleMegaDouble = viewModel::setMegaDoubleTurn,
                onMove = { mv -> viewModel.applyManualMove(mv) },
            )
        }
    }
}

@Composable
private fun NetCard(
    state: PuzzleUiState,
    viewModel: PuzzleViewModel,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        modifier = modifier,
    ) {
        PuzzleNet2D(
            puzzle = state.puzzle,
            stickers = state.stickers,
            geometries = state.geometries,
            selectedColor = state.selectedColor,
            disabled = state.isPlaying,
            onSelectColor = viewModel::selectColor,
            onPaintSticker = { idx -> viewModel.paintSticker(idx, fromViewport3D = false) },
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
private fun ToggleToolChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    activeBg: Color,
    activeBorder: Color,
    activeContent: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (active) activeBg else Color.White,
        border = BorderStroke(1.dp, if (active) activeBorder else AppColors.Slate200),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) activeContent else AppColors.Slate600,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) activeContent else AppColors.Slate700,
                maxLines = 1,
            )
        }
    }
}
