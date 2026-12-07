package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.GraphicsQuality
import com.example.data.HudSnapshot
import com.example.data.InventoryItem
import com.example.data.KnowledgeEntry
import com.example.data.MateriaMedicaCatalog
import com.example.data.PlayerProgressState
import com.example.engine.world.VillageWorldData
import com.example.ui.theme.AconitumViolet
import com.example.ui.theme.CrystalCyan
import com.example.ui.theme.EmeraldHealth
import com.example.ui.theme.GoldenBright
import com.example.ui.theme.GoldenMuted
import com.example.ui.theme.GoldenParchment
import com.example.ui.theme.MidnightCard
import com.example.ui.theme.MidnightDeep
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.ParchmentCream
import com.example.ui.theme.ParchmentSubtle
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GameModalHost(
    modal: ActiveModal,
    hud: HudSnapshot,
    progress: PlayerProgressState,
    quality: GraphicsQuality,
    knowledgeEntries: List<KnowledgeEntry>,
    inventoryItems: List<InventoryItem>,
    onAdvanceDialogue: () -> Unit,
    onCloseModal: () -> Unit,
    onSelectQuality: (GraphicsQuality) -> Unit,
    onResetProgress: () -> Unit,
    onReturnToMenu: () -> Unit
) {
    when (modal) {
        ActiveModal.None -> Unit
        is ActiveModal.Dialogue -> {
            DialogueModal(
                modal = modal,
                onNext = onAdvanceDialogue,
                onDismiss = onCloseModal
            )
        }
        ActiveModal.KnowledgeBook -> {
            KnowledgeBookModal(
                entries = knowledgeEntries,
                onDismiss = onCloseModal
            )
        }
        ActiveModal.Inventory -> {
            InventoryModal(
                items = inventoryItems,
                onDismiss = onCloseModal
            )
        }
        ActiveModal.VillageMap -> {
            VillageMapModal(
                hud = hud,
                progress = progress,
                onDismiss = onCloseModal
            )
        }
        ActiveModal.Pause -> {
            PauseModal(
                quality = quality,
                onSelectQuality = onSelectQuality,
                onResume = onCloseModal,
                onResetProgress = onResetProgress,
                onReturnToMenu = onReturnToMenu
            )
        }
        ActiveModal.MissionComplete -> {
            MissionCompleteModal(
                progress = progress,
                onDismiss = onCloseModal
            )
        }
        ActiveModal.Zone02Entered -> {
            Zone02PreviewModal(onDismiss = onCloseModal)
        }
    }
}

@Composable
private fun DialogueModal(
    modal: ActiveModal.Dialogue,
    onNext: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(20.dp)
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            color = MidnightDeep.copy(alpha = 0.96f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.5.dp, GoldenParchment)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = modal.dialogue.npcName,
                            style = MaterialTheme.typography.titleLarge,
                            color = GoldenBright
                        )
                        Text(
                            text = modal.dialogue.roleTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = ParchmentSubtle
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ParchmentCream)
                    }
                }

                HorizontalDivider(color = GoldenMuted.copy(alpha = 0.4f))

                Text(
                    text = modal.dialogue.lines[modal.pageIndex],
                    style = MaterialTheme.typography.bodyLarge,
                    color = ParchmentCream
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${modal.pageIndex + 1} / ${modal.dialogue.lines.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ParchmentSubtle
                    )
                    Button(
                        onClick = onNext,
                        modifier = Modifier.testTag("dialogue_next_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldenParchment,
                            contentColor = MidnightVoid
                        )
                    ) {
                        val isLast = modal.pageIndex + 1 >= modal.dialogue.lines.size
                        Text(if (isLast) "Finish" else "Next", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgeBookModal(
    entries: List<KnowledgeEntry>,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .heightIn(max = 640.dp),
            color = MidnightDeep,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, GoldenParchment)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Materia Medica Knowledge Book",
                        style = MaterialTheme.typography.titleLarge,
                        color = GoldenParchment
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ParchmentCream)
                    }
                }
                HorizontalDivider(color = GoldenMuted.copy(alpha = 0.4f))
                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    entries.forEach { entry ->
                        if (!entry.unlocked) {
                            Surface(
                                color = MidnightSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = GoldenMuted, modifier = Modifier.size(32.dp))
                                    Text(
                                        text = "Entry Locked: Knowledge Scroll #01",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = GoldenBright
                                    )
                                    Text(
                                        text = "Visit the Knowledge House in North-East (24, -24) and open the Optical Crystal Case to unlock Aconitum napellus L.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = ParchmentSubtle,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else {
                            Surface(
                                color = MidnightSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, AconitumViolet.copy(alpha = 0.6f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_aconitum_specimen_1796670114202),
                                        contentDescription = "Botanical illustration of Aconitum napellus",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(185.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                    Text(
                                        text = entry.scientificName,
                                        style = MaterialTheme.typography.headlineMedium.copy(fontStyle = FontStyle.Italic),
                                        color = GoldenBright
                                    )
                                    Text(
                                        text = "${entry.commonNames}\nFamily: ${entry.family} • ${entry.sanskritName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = CrystalCyan
                                    )
                                    Text(entry.summary, style = MaterialTheme.typography.bodyMedium, color = ParchmentCream)
                                    InfoSection("Botanical Morphology", entry.morphology)
                                    InfoSection("Historical & Materia Medica", entry.historicalNote)
                                    InfoSection("Alkaloids & Chemistry", entry.activePrinciples)
                                    Surface(
                                        color = MidnightVoid,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.4f))
                                    ) {
                                        Text(
                                            text = entry.safetyNote,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = GoldenBright,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = GoldenParchment)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = ParchmentSubtle)
    }
}

@Composable
private fun InventoryModal(
    items: List<InventoryItem>,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(18.dp)
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            color = MidnightDeep,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, GoldenParchment)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Aryaveer's Bag", style = MaterialTheme.typography.titleLarge, color = GoldenParchment)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ParchmentCream)
                    }
                }
                HorizontalDivider(color = GoldenMuted.copy(alpha = 0.4f))

                items.forEach { item ->
                    Surface(
                        color = MidnightSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(item.name, style = MaterialTheme.typography.titleMedium, color = GoldenBright)
                                Text("x${item.quantity}", style = MaterialTheme.typography.labelLarge, color = ParchmentCream)
                            }
                            Text(item.subtitle, style = MaterialTheme.typography.labelSmall, color = CrystalCyan)
                            Text(item.description, style = MaterialTheme.typography.bodyMedium, color = ParchmentSubtle)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VillageMapModal(
    hud: HudSnapshot,
    progress: PlayerProgressState,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .padding(18.dp)
                .fillMaxWidth()
                .widthIn(max = 540.dp),
            color = MidnightDeep,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, GoldenParchment)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Ancient Village Map (150m x 150m)", style = MaterialTheme.typography.titleLarge, color = GoldenParchment)
                        Text(
                            text = "Pos: (${hud.playerX.toInt()}, ${hud.playerZ.toInt()}) • North Gate: ${if (progress.isMission01Complete) "UNLOCKED" else "LOCKED"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (progress.isMission01Complete) EmeraldHealth else GoldenBright
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = ParchmentCream)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0A1633))
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val w = size.width
                        val h = size.height
                        fun toMap(wx: Float, wz: Float): Offset {
                            val nx = (wx + 75f) / 150f
                            val nz = (wz + 75f) / 150f
                            return Offset(nx * w, nz * h)
                        }

                        // Border
                        drawRect(color = GoldenMuted, style = Stroke(width = 3f))

                        // Main sandstone roads
                        drawLine(Color(0xFFC29B59), toMap(0f, 62f), toMap(0f, -68f), strokeWidth = 10f)
                        drawLine(Color(0xFFC29B59), toMap(0f, 0f), toMap(-28f, -14f), strokeWidth = 8f)
                        drawLine(Color(0xFFC29B59), toMap(0f, 0f), toMap(30f, 8f), strokeWidth = 8f)
                        drawLine(Color(0xFFC29B59), toMap(0f, -14f), toMap(24f, -24f), strokeWidth = 7f)

                        // Central square & Kund Pond
                        drawCircle(Color(0xFFE6B84D), radius = (11f / 150f) * w, center = toMap(0f, 0f))
                        drawCircle(Color(0xFF28A4B8), radius = (6.8f / 150f) * w, center = toMap(8.5f, -45f))

                        // Landmarks
                        MateriaMedicaCatalog.landmarks.forEach { lm ->
                            val c = toMap(lm.worldX, lm.worldZ)
                            drawCircle(Color(0xFFFFD670), radius = 9f, center = c)
                            drawCircle(MidnightVoid, radius = 4f, center = c)
                        }

                        // NPCs
                        VillageWorldData.npcs.forEach { npc ->
                            drawCircle(Color(0xFF67E8F9), radius = 6f, center = toMap(npc.x, npc.z))
                        }

                        // Moving Cow
                        drawCircle(Color(0xFFFDE68A), radius = 6f, center = toMap(hud.cowX, hud.cowZ))

                        // Aryaveer player marker + facing triangle
                        val pPos = toMap(hud.playerX, hud.playerZ)
                        val fx = sin(hud.playerYawRad)
                        val fz = cos(hud.playerYawRad)
                        val tip = Offset(pPos.x + fx * 16f, pPos.y + fz * 16f)
                        val left = Offset(pPos.x - fz * 8f - fx * 6f, pPos.y + fx * 8f - fz * 6f)
                        val right = Offset(pPos.x + fz * 8f - fx * 6f, pPos.y - fx * 8f - fz * 6f)
                        val path = Path().apply {
                            moveTo(tip.x, tip.y)
                            lineTo(left.x, left.y)
                            lineTo(right.x, right.y)
                            close()
                        }
                        drawPath(path, color = EmeraldHealth)
                    }
                }

                Text(
                    text = "Green Arrow: Aryaveer • Gold: Landmarks • Cyan: NPCs • Blue: Sacred Kund",
                    style = MaterialTheme.typography.labelSmall,
                    color = ParchmentSubtle
                )
            }
        }
    }
}

@Composable
private fun PauseModal(
    quality: GraphicsQuality,
    onSelectQuality: (GraphicsQuality) -> Unit,
    onResume: () -> Unit,
    onResetProgress: () -> Unit,
    onReturnToMenu: () -> Unit
) {
    Dialog(onDismissRequest = onResume) {
        Surface(
            color = MidnightDeep,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, GoldenParchment)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Game Paused", style = MaterialTheme.typography.headlineMedium, color = GoldenParchment)

                Text("Graphics Quality", style = MaterialTheme.typography.labelLarge, color = ParchmentCream)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GraphicsQuality.entries.forEach { q ->
                        val sel = q == quality
                        FilterChip(
                            selected = sel,
                            onClick = { onSelectQuality(q) },
                            modifier = Modifier.weight(1f),
                            label = { Text(q.label, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoldenParchment,
                                selectedLabelColor = MidnightVoid,
                                containerColor = MidnightSurface,
                                labelColor = ParchmentCream
                            )
                        )
                    }
                }

                Button(
                    onClick = onResume,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldenParchment, contentColor = MidnightVoid)
                ) {
                    Text("Resume Adventure", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onResetProgress,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    border = BorderStroke(1.dp, GoldenMuted),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ParchmentCream)
                ) {
                    Text("Reset Mission 01 Progress")
                }

                OutlinedButton(
                    onClick = onReturnToMenu,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    border = BorderStroke(1.dp, GoldenMuted),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldenBright)
                ) {
                    Text("Save & Main Menu")
                }
            }
        }
    }
}

@Composable
private fun MissionCompleteModal(
    progress: PlayerProgressState,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MidnightDeep,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(2.dp, GoldenBright)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = GoldenBright, modifier = Modifier.size(44.dp))
                Text(
                    text = "MISSION 01 COMPLETE!",
                    style = MaterialTheme.typography.headlineMedium,
                    color = GoldenParchment,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "The Awakening • +100 Bonus XP Awarded",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmeraldHealth
                )
                Text(
                    text = "Aryaveer is now Level ${progress.level} (${progress.xp} Total XP). The Northern Gate at (0, -68) leading to Zone 02: Mystery Forest is now UNSEALED!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ParchmentCream,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldenParchment, contentColor = MidnightVoid)
                ) {
                    Text("Continue Exploring", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun Zone02PreviewModal(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MidnightDeep,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.5.dp, EmeraldHealth)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Zone 02: Mystery Forest Gate", style = MaterialTheme.typography.titleLarge, color = EmeraldHealth)
                Text(
                    text = "The ancient crystal seal dissolves! Beyond this threshold await new Materia Medica botanical specimens in Level 02.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ParchmentCream,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldenParchment, contentColor = MidnightVoid)
                ) {
                    Text("Stay in Ancient Village", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
