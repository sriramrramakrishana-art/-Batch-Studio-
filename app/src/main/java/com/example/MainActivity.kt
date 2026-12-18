package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesomeMosaic
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.ai.configureAppCheck
import com.example.ui.BatchStudioViewModel
import com.example.ui.StudioTab
import com.example.ui.screens.CompareExportScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.BatchStudioTheme
import com.example.ui.theme.CyanPulse

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase ops
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            BatchStudioTheme(darkTheme = true) {
                BatchStudioApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchStudioApp(
    viewModel: BatchStudioViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addPickedUris(uris)
        }
    }

    LaunchedEffect(uiState.toastMessage) {
        val message = uiState.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeToast()
    }

    BackHandler(enabled = uiState.activeTab != StudioTab.STUDIO) {
        viewModel.selectTab(StudioTab.STUDIO)
    }

    val readyCount = remember(uiState.items) {
        uiState.items.count { it.processedFilePath != null }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = uiState.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        readyCount = readyCount
                                    )
                                },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        StudioTab.entries.forEach { tab ->
                            val selected = uiState.activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        readyCount = readyCount
                                    )
                                },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (uiState.activeTab) {
                        StudioTab.STUDIO -> StudioScreen(
                            uiState = uiState,
                            onPickPhotos = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onLoadSamples = viewModel::loadSampleBatch,
                            onRemoveItem = viewModel::removeItem,
                            onClearQueue = viewModel::clearQueue,
                            onSelectOperation = viewModel::selectOperation,
                            onSelectBackdrop = viewModel::selectBackdrop,
                            onUpdateCustomPrompt = viewModel::updateCustomScenePrompt,
                            onSelectAspectRatio = viewModel::selectAspectRatio,
                            onUpdateAdjustments = viewModel::updateAdjustments,
                            onResetAdjustments = viewModel::resetAdjustments,
                            onRecommendPreset = viewModel::recommendSmartPreset,
                            onDismissError = viewModel::dismissAiError,
                            onProcessBatch = viewModel::processBatch,
                            onCancelBatch = viewModel::cancelBatch,
                            onInspectItem = viewModel::selectCompareItem
                        )

                        StudioTab.EXPORT -> CompareExportScreen(
                            uiState = uiState,
                            onSelectCompareItem = viewModel::selectCompareItem,
                            onGenerateProductCopy = viewModel::generateCopyForItem,
                            onDismissError = viewModel::dismissAiError,
                            onUpdateExportSettings = viewModel::updateExportSettings,
                            onSaveAllToGallery = viewModel::saveAllToGallery,
                            onShareBatch = {
                                viewModel.shareCurrentBatch { shareIntent ->
                                    context.startActivity(shareIntent)
                                }
                            },
                            onGoToStudio = { viewModel.selectTab(StudioTab.STUDIO) }
                        )

                        StudioTab.HISTORY -> HistoryScreen(
                            entries = uiState.historyEntries,
                            onShareEntry = { entry ->
                                viewModel.shareHistoryEntry(entry) { shareIntent ->
                                    context.startActivity(shareIntent)
                                }
                            },
                            onClearHistory = viewModel::clearHistory
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: StudioTab,
    selected: Boolean,
    readyCount: Int
) {
    val icon = when (tab) {
        StudioTab.STUDIO -> if (selected) Icons.Filled.AutoAwesomeMosaic else Icons.Outlined.AutoAwesomeMosaic
        StudioTab.EXPORT -> if (selected) Icons.Filled.Compare else Icons.Outlined.Compare
        StudioTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
    }
    if (tab == StudioTab.EXPORT && readyCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = CyanPulse, contentColor = MaterialTheme.colorScheme.onPrimary) {
                    Text(readyCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tabLabel(tab))
        }
    } else {
        Icon(imageVector = icon, contentDescription = tabLabel(tab))
    }
}

@Composable
private fun tabLabel(tab: StudioTab): String = when (tab) {
    StudioTab.STUDIO -> stringResource(R.string.nav_studio)
    StudioTab.EXPORT -> stringResource(R.string.nav_compare_export)
    StudioTab.HISTORY -> stringResource(R.string.nav_history)
}
