package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
fun LoadingScreen(
    state: LoadingProgressState,
    onSafeModeSkip: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightVoid)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            color = MidnightCard,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.2.dp, GoldenParchment.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "ENTERING ANCIENT VILLAGE",
                    style = MaterialTheme.typography.headlineMedium,
                    color = GoldenParchment
                )
                Text(
                    text = "Streaming & optimizing 3D GLB assets (256px texture cap, static mesh flattening)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ParchmentSubtle
                )

                // Progress bar + percentage
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${state.loadedCount}/${state.totalCount} Models",
                        style = MaterialTheme.typography.labelLarge,
                        color = ParchmentCream
                    )
                    Text(
                        text = "${state.progressPercent}%",
                        style = MaterialTheme.typography.titleLarge,
                        color = GoldenBright
                    )
                }

                LinearProgressIndicator(
                    progress = { state.progressPercent / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = GoldenParchment,
                    trackColor = MidnightSurface
                )

                // Elapsed, Speed/MB & Estimated Remaining Time
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "Elapsed: %.1fs • %.1f MB (%.1f MB/s)",
                            state.elapsedSeconds,
                            state.downloadedMb,
                            state.speedMbps
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = ParchmentCream
                    )
                    val etaText = if (state.loadedCount == 0) {
                        "ETA: calculating..."
                    } else {
                        String.format(Locale.US, "ETA: %.1fs", state.estimatedRemainingSeconds)
                    }
                    Text(
                        text = etaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldenBright
                    )
                }

                // Live 4-line status/error log
                Surface(
                    color = MidnightDeep,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val lines = state.statusLines.takeLast(4)
                        lines.forEach { line ->
                            Text(
                                text = "> $line",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (line.contains("Fallback", ignoreCase = true)) GoldenBright else ParchmentSubtle,
                                maxLines = 1
                            )
                        }
                        repeat((4 - lines.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.height(14.dp))
                        }
                    }
                }

                OutlinedButton(
                    onClick = onSafeModeSkip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("safe_mode_skip_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, GoldenParchment),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldenBright)
                ) {
                    Icon(imageVector = Icons.Rounded.Bolt, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Safe Mode / Skip",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
