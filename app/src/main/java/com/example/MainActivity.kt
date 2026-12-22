package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.StreamStatus
import com.example.ui.BrainViewModel
import com.example.ui.FoundryTab
import com.example.ui.components.StatusDotPill
import com.example.ui.components.Tug777FlatWatermark
import com.example.ui.screens.CortexVaultScreen
import com.example.ui.screens.FleetDistroScreen
import com.example.ui.screens.GhostRadarScreen
import com.example.ui.screens.MarketArchiveScreen
import com.example.ui.screens.RedTeamAuditScreen
import com.example.ui.screens.WarcoreFoundryScreen
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.DisplayFont
import com.example.ui.theme.MonoFont
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PanelBorder
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.StealthHull
import com.example.ui.theme.TacticalEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TugBrainTheme

class MainActivity : ComponentActivity() {
    private val viewModel: BrainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TugBrainTheme {
                TugBrainApp(viewModel)
            }
        }
    }
}

@Composable
private fun TugBrainApp(viewModel: BrainViewModel) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val counts by viewModel.counts.collectAsStateWithLifecycle()
    val strategies by viewModel.strategies.collectAsStateWithLifecycle()
    val corpus by viewModel.corpus.collectAsStateWithLifecycle()
    val newsImpact by viewModel.newsImpact.collectAsStateWithLifecycle()
    val recentBars by viewModel.recentBars.collectAsStateWithLifecycle()
    val recentFunding by viewModel.recentFunding.collectAsStateWithLifecycle()
    val realTrades by viewModel.realTrades.collectAsStateWithLifecycle()
    val streamStatus by viewModel.streamStatus.collectAsStateWithLifecycle()
    val streamMessage by viewModel.streamMessage.collectAsStateWithLifecycle()
    val activeCoin by viewModel.activeCoin.collectAsStateWithLifecycle()
    val latestVector by viewModel.latestVector.collectAsStateWithLifecycle()
    val liveRegime by viewModel.liveRegime.collectAsStateWithLifecycle()
    val recentPrices by viewModel.recentPrices.collectAsStateWithLifecycle()
    val tickCount by viewModel.tickCount.collectAsStateWithLifecycle()
    val flushedCount by viewModel.flushedCount.collectAsStateWithLifecycle()
    val shadowReport by viewModel.shadowReport.collectAsStateWithLifecycle()
    val currentArtifact by viewModel.currentArtifact.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val bpeSummary by viewModel.bpeSummary.collectAsStateWithLifecycle()
    val bpeTestTokens by viewModel.bpeTestTokens.collectAsStateWithLifecycle()
    val openAiOutput by viewModel.openAiOutput.collectAsStateWithLifecycle()
    val signalPreview by viewModel.liveSignalPreview.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearBanner()
    }

    if (activeTab != FoundryTab.GHOST_RADAR) {
        BackHandler {
            viewModel.selectTab(FoundryTab.GHOST_RADAR)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        // Subtle Aviónica Furtiva schematic radar background
        Image(
            painter = painterResource(id = R.drawable.img_stealth_hud_bg_1797876374487),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.24f,
            modifier = Modifier.fillMaxSize()
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    AvionicsTopBar(
                        streamStatus = streamStatus,
                        auditPassed = currentArtifact?.auditMetrics?.passed
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        StealthBottomBar(
                            activeTab = activeTab,
                            onSelect = viewModel::selectTab
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = StealthHull.copy(alpha = 0.94f),
                            modifier = Modifier
                                .fillMaxHeight()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            FoundryTab.entries.forEach { tab ->
                                val selected = tab == activeTab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tab.fullName
                                        )
                                    },
                                    label = {
                                        Text(
                                            tab.shortLabel,
                                            fontFamily = MonoFont,
                                            fontSize = 10.sp
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = RadarCyan,
                                        selectedTextColor = RadarCyan,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted,
                                        indicatorColor = RadarCyan.copy(alpha = 0.14f)
                                    ),
                                    modifier = Modifier.testTag("rail_tab_${tab.code}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Crossfade(targetState = activeTab, label = "tab_crossfade") { tab ->
                            when (tab) {
                                FoundryTab.GHOST_RADAR -> GhostRadarScreen(
                                    activeCoin = activeCoin,
                                    streamStatus = streamStatus,
                                    streamMessage = streamMessage,
                                    vector = latestVector,
                                    regime = liveRegime,
                                    recentPrices = recentPrices,
                                    tickCount = tickCount,
                                    flushedCount = flushedCount,
                                    auditRunning = shadowReport.running,
                                    signalPreview = signalPreview,
                                    onSelectCoin = viewModel::switchCoin,
                                    onReconnect = viewModel::reconnectStream,
                                    onDisconnect = viewModel::disconnectStream
                                )

                                FoundryTab.CORTEX_VAULT -> CortexVaultScreen(
                                    counts = counts,
                                    bpeSummary = bpeSummary,
                                    bpeTestTokens = bpeTestTokens,
                                    strategies = strategies,
                                    newsEvents = newsImpact,
                                    corpusEntries = corpus,
                                    openAiOutput = openAiOutput,
                                    busy = busy,
                                    onRunIngestion = viewModel::runIngestion,
                                    onTestBpeEncode = viewModel::testBpeEncode,
                                    onRunOpenAiInference = viewModel::runOpenAiInferenceTest,
                                    onSubmitFeedback = viewModel::submitClosedLoopFeedback
                                )

                                FoundryTab.MARKET_ARCHIVE -> MarketArchiveScreen(
                                    counts = counts,
                                    recentBars = recentBars,
                                    recentFunding = recentFunding,
                                    realTrades = realTrades,
                                    busy = busy,
                                    onRunIngestion = viewModel::runIngestion,
                                    onLookupPublicFills = viewModel::ingestPublicFills,
                                    onImportExternalFills = viewModel::importExternalFills
                                )

                                FoundryTab.WARCORE_FOUNDRY -> WarcoreFoundryScreen(
                                    artifact = currentArtifact,
                                    logs = logs,
                                    busy = busy,
                                    onRunTrain = viewModel::runTraining
                                )

                                FoundryTab.RED_TEAM_AUDIT -> RedTeamAuditScreen(
                                    report = shadowReport,
                                    onStartAudit = viewModel::startShadowAudit,
                                    onStopAudit = viewModel::stopShadowAudit,
                                    onSealAudit = viewModel::sealShadowAudit
                                )

                                FoundryTab.FLEET_DISTRO -> FleetDistroScreen(
                                    artifact = currentArtifact,
                                    onExportJsonRequested = viewModel::getExportableJson,
                                    onNotify = viewModel::notify
                                )
                            }
                        }

                        // Persistent flat tug777 watermark in lower-right cockpit corner (NO box, NO border)
                        Tug777FlatWatermark(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 14.dp, bottom = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AvionicsTopBar(
    streamStatus: StreamStatus,
    auditPassed: Boolean?
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StealthHull.copy(alpha = 0.92f))
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "TUG777",
                    fontFamily = DisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    letterSpacing = 1.6.sp,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Tug777FlatWatermark()
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusDotPill(
                    label = if (streamStatus == StreamStatus.LIVE) "HL WS" else streamStatus.label,
                    color = when (streamStatus) {
                        StreamStatus.LIVE -> TacticalEmerald
                        StreamStatus.CONNECTING, StreamStatus.RECONNECTING -> AmberAlert
                        else -> TextMuted
                    }
                )
                if (auditPassed == true) {
                    StatusDotPill("SEALED", TacticalEmerald)
                }
            }
        }
        HorizontalDivider(color = PanelBorder)
    }
}

@Composable
private fun StealthBottomBar(
    activeTab: FoundryTab,
    onSelect: (FoundryTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(StealthHull.copy(alpha = 0.96f))
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = PanelBorder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FoundryTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val tint = if (selected) RadarCyan else TextMuted
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable { onSelect(tab) }
                        .testTag("bottom_tab_${tab.code}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(2.dp)
                            .background(if (selected) RadarCyan else Color.Transparent)
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Icon(
                        imageVector = tabIcon(tab, selected),
                        contentDescription = tab.fullName,
                        tint = tint,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.shortLabel,
                        fontFamily = MonoFont,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 9.sp,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }
    }
}

private fun tabIcon(tab: FoundryTab, selected: Boolean): ImageVector = when (tab) {
    FoundryTab.GHOST_RADAR -> if (selected) Icons.Filled.Radar else Icons.Outlined.Radar
    FoundryTab.CORTEX_VAULT -> if (selected) Icons.Filled.Memory else Icons.Outlined.Memory
    FoundryTab.MARKET_ARCHIVE -> if (selected) Icons.Filled.Storage else Icons.Outlined.Storage
    FoundryTab.WARCORE_FOUNDRY -> if (selected) Icons.Filled.Tune else Icons.Outlined.Tune
    FoundryTab.RED_TEAM_AUDIT -> if (selected) Icons.Filled.Shield else Icons.Outlined.Shield
    FoundryTab.FLEET_DISTRO -> if (selected) Icons.Filled.CloudDownload else Icons.Outlined.CloudDownload
}
