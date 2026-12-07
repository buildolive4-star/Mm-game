package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GraphicsQuality
import com.example.data.PlayerProgressState
import com.example.engine.glb.CacheSummary
import com.example.engine.glb.LoadingProgressState
import com.example.ui.theme.GoldenBright
import com.example.ui.theme.GoldenMuted
import com.example.ui.theme.GoldenParchment
import com.example.ui.theme.MidnightCard
import com.example.ui.theme.MidnightDeep
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.ParchmentCream
import com.example.ui.theme.ParchmentSubtle
import java.util.Locale

@Composable
fun MainMenuScreen(
    selectedQuality: GraphicsQuality,
    progress: PlayerProgressState,
    cacheSummary: CacheSummary,
    isPreDownloading: Boolean,
    downloadProgress: LoadingProgressState,
    onSelectQuality: (GraphicsQuality) -> Unit,
    onPreDownloadAssets: () -> Unit,
    onClearCache: () -> Unit,
    onPlayClick: () -> Unit,
    onQuickSafeModeClick: () -> Unit,
    onResetProgress: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightVoid)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_mindverse_backdrop_1796670096962),
            contentDescription = "Ancient Village twilight panorama",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.36f)
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MidnightVoid.copy(alpha = 0.88f),
                            MidnightDeep.copy(alpha = 0.72f),
                            MidnightVoid.copy(alpha = 0.96f)
                        )
                    )
                )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            val isWide = maxWidth > 680.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TitleCrestSection(
                        progress = progress,
                        modifier = Modifier.weight(1f),
                        centered = false
                    )
                    MenuControlsCard(
                        selectedQuality = selectedQuality,
                        progress = progress,
                        cacheSummary = cacheSummary,
                        isPreDownloading = isPreDownloading,
                        downloadProgress = downloadProgress,
                        onSelectQuality = onSelectQuality,
                        onPreDownloadAssets = onPreDownloadAssets,
                        onClearCache = onClearCache,
                        onPlayClick = onPlayClick,
                        onQuickSafeModeClick = onQuickSafeModeClick,
                        onResetProgress = onResetProgress,
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = 480.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    TitleCrestSection(
                        progress = progress,
                        modifier = Modifier.fillMaxWidth(),
                        centered = true
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    MenuControlsCard(
                        selectedQuality = selectedQuality,
                        progress = progress,
                        cacheSummary = cacheSummary,
                        isPreDownloading = isPreDownloading,
                        downloadProgress = downloadProgress,
                        onSelectQuality = onSelectQuality,
                        onPreDownloadAssets = onPreDownloadAssets,
                        onClearCache = onClearCache,
                        onPlayClick = onPlayClick,
                        onQuickSafeModeClick = onQuickSafeModeClick,
                        onResetProgress = onResetProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 480.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun TitleCrestSection(
    progress: PlayerProgressState,
    modifier: Modifier = Modifier,
    centered: Boolean
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    ) {
        Surface(
            color = MidnightSurface.copy(alpha = 0.85f),
            shape = RoundedCornerShape(99.dp),
            border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = GoldenParchment,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "3D EDUCATIONAL ADVENTURE RPG",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldenBright
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "MINDVERSE",
            style = MaterialTheme.typography.displayLarge.copy(fontSize = 42.sp),
            color = GoldenParchment,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Materia Medica – Level 01: Aconitum Napellus\nZone 01: Ancient Village",
            style = MaterialTheme.typography.titleMedium,
            color = ParchmentCream,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start
        )

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            color = MidnightCard,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column {
                    Text(
                        text = "ARYAVEER • LV.${progress.level}",
                        style = MaterialTheme.typography.labelLarge,
                        color = GoldenBright
                    )
                    Text(
                        text = "${progress.xp} XP • Mission 01: ${progress.completedCount}/5 Tasks",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ParchmentSubtle
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuControlsCard(
    selectedQuality: GraphicsQuality,
    progress: PlayerProgressState,
    cacheSummary: CacheSummary,
    isPreDownloading: Boolean,
    downloadProgress: LoadingProgressState,
    onSelectQuality: (GraphicsQuality) -> Unit,
    onPreDownloadAssets: () -> Unit,
    onClearCache: () -> Unit,
    onPlayClick: () -> Unit,
    onQuickSafeModeClick: () -> Unit,
    onResetProgress: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MidnightCard,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, GoldenParchment.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Graphics Quality",
                    tint = GoldenParchment,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Graphics Quality",
                    style = MaterialTheme.typography.titleMedium,
                    color = ParchmentCream
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GraphicsQuality.entries.forEach { q ->
                    val selected = q == selectedQuality
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectQuality(q) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quality_${q.name.lowercase()}"),
                        label = {
                            Text(
                                text = q.label,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GoldenParchment,
                            selectedLabelColor = MidnightVoid,
                            containerColor = MidnightSurface,
                            labelColor = ParchmentCream
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = GoldenMuted.copy(alpha = 0.5f),
                            selectedBorderColor = GoldenBright
                        )
                    )
                }
            }

            Text(
                text = "Draw Distance: ${selectedQuality.drawDistanceMeters.toInt()}m • Animation LOD: ${selectedQuality.animPauseDistanceMeters.toInt()}m • Texture Cap: 256px (Hero 384px)",
                style = MaterialTheme.typography.labelSmall,
                color = ParchmentSubtle
            )

            // 3D Asset Download & Cache Workflow Card
            Surface(
                color = MidnightDeep,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "3D GLB Asset Cache",
                                style = MaterialTheme.typography.labelLarge,
                                color = GoldenBright
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Cached: %d / %d Models (%.1f MB)",
                                    cacheSummary.cachedFiles,
                                    cacheSummary.totalFiles,
                                    cacheSummary.totalSizeMb
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = ParchmentCream
                            )
                        }
                        if (cacheSummary.cachedFiles > 0 && !isPreDownloading) {
                            IconButton(
                                onClick = onClearCache,
                                modifier = Modifier.testTag("clear_cache_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Clear 3D Asset Cache",
                                    tint = ParchmentSubtle
                                )
                            }
                        }
                    }

                    if (isPreDownloading) {
                        LinearProgressIndicator(
                            progress = { downloadProgress.progressPercent / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = GoldenParchment,
                            trackColor = MidnightSurface
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "%d/%d (%d%%) • %.1f MB (%.1f MB/s)",
                                downloadProgress.loadedCount,
                                downloadProgress.totalCount,
                                downloadProgress.progressPercent,
                                downloadProgress.downloadedMb,
                                downloadProgress.speedMbps
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldenBright
                        )
                    } else {
                        OutlinedButton(
                            onClick = onPreDownloadAssets,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pre_download_assets_button"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, GoldenParchment.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldenBright)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (cacheSummary.cachedFiles >= cacheSummary.totalFiles) {
                                    "Verify All 3D Assets (15/15 Ready)"
                                } else {
                                    "Download & Cache All 3D Assets"
                                },
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onPlayClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("enter_village_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldenParchment,
                    contentColor = MidnightVoid
                )
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ENTER ANCIENT VILLAGE (PLAY)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            }

            OutlinedButton(
                onClick = onQuickSafeModeClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("quick_safe_mode_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldenBright)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Quick Play (Offline Safe Mode)")
            }

            if (progress.xp > 0 || progress.completedCount > 0) {
                OutlinedButton(
                    onClick = onResetProgress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("reset_progress_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ParchmentCream)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reset Saved Progress")
                }
            }
        }
    }
}
