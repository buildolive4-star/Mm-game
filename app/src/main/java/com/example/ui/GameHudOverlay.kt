package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Backpack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.HudSnapshot
import com.example.data.MissionTask
import com.example.data.PlayerProgressState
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
import com.example.ui.theme.SapphireXp
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

@Composable
fun GameHudOverlay(
    hud: HudSnapshot,
    progress: PlayerProgressState,
    tasks: List<MissionTask>,
    isMissionExpanded: Boolean,
    toastMessage: String?,
    onJoystickMove: (Float, Float) -> Unit,
    onCameraDrag: (Float, Float) -> Unit,
    onJumpClick: () -> Unit,
    onInteractClick: () -> Unit,
    onOpenKnowledgeBook: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenPause: () -> Unit,
    onToggleMissionTracker: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Right-side touch-drag camera look surface (behind HUD buttons)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(0.55f)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val dxNorm = dragAmount.x / size.width.coerceAtLeast(1)
                        val dyNorm = dragAmount.y / size.height.coerceAtLeast(1)
                        onCameraDrag(dxNorm, dyNorm)
                    }
                }
        )

        // Safe-area padded HUD content
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            // TOP-LEFT: Player Card ("Aryaveer Lv.X", Health Bar, XP Bar)
            PlayerStatusCard(
                progress = progress,
                fps = hud.fps,
                modifier = Modifier.align(Alignment.TopStart)
            )

            // TOP-RIGHT: Toolbar + Collapsible "Mission 01 (0/5)"
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HudToolbarButton(
                        icon = Icons.Rounded.MenuBook,
                        label = "Knowledge Book",
                        tag = "toolbar_knowledge_book",
                        onClick = onOpenKnowledgeBook
                    )
                    HudToolbarButton(
                        icon = Icons.Rounded.Backpack,
                        label = "Bag & Inventory",
                        tag = "toolbar_inventory",
                        onClick = onOpenInventory
                    )
                    HudToolbarButton(
                        icon = Icons.Rounded.Map,
                        label = "Village Map",
                        tag = "toolbar_village_map",
                        onClick = onOpenMap
                    )
                    HudToolbarButton(
                        icon = Icons.Rounded.Pause,
                        label = "Pause Game",
                        tag = "toolbar_pause",
                        onClick = onOpenPause
                    )
                }

                MissionTrackerCard(
                    tasks = tasks,
                    completedCount = progress.completedCount,
                    expanded = isMissionExpanded,
                    onToggle = onToggleMissionTracker
                )
            }

            // TOP-CENTER: XP / Quest Toast Banner
            AnimatedVisibility(
                visible = toastMessage != null,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 62.dp)
            ) {
                Surface(
                    color = MidnightDeep.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(99.dp),
                    border = BorderStroke(1.2.dp, GoldenParchment)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Explore,
                            contentDescription = null,
                            tint = GoldenBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = toastMessage.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = ParchmentCream
                        )
                    }
                }
            }

            // BOTTOM-LEFT: Responsive Floating Virtual Joystick (deadzone 0.16 + straight-axis cone)
            FloatingVirtualJoystick(
                onMove = onJoystickMove,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 4.dp, bottom = 6.dp)
            )

            // BOTTOM-RIGHT: Context-sensitive INTERACT + JUMP buttons
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val prompt = hud.nearbyInteractable
                AnimatedVisibility(
                    visible = prompt != null,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    if (prompt != null) {
                        Button(
                            onClick = onInteractClick,
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("interact_button"),
                            shape = RoundedCornerShape(99.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GoldenParchment,
                                contentColor = MidnightVoid
                            ),
                            border = BorderStroke(1.5.dp, GoldenBright)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TouchApp,
                                contentDescription = prompt.actionLabel,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = prompt.actionLabel,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                                )
                                Text(
                                    text = prompt.title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MidnightVoid.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Button(
                    onClick = onJumpClick,
                    modifier = Modifier
                        .size(72.dp)
                        .testTag("jump_button"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MidnightCard,
                        contentColor = GoldenBright
                    ),
                    border = BorderStroke(1.8.dp, GoldenParchment)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "Jump",
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "JUMP",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = ParchmentCream
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerStatusCard(
    progress: PlayerProgressState,
    fps: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.widthIn(min = 165.dp, max = 215.dp),
        color = MidnightCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Aryaveer Lv.${progress.level}",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                    color = GoldenBright
                )
                Text(
                    text = "${fps} FPS",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = ParchmentSubtle
                )
            }

            // Health Bar
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("HP", style = MaterialTheme.typography.labelSmall, color = EmeraldHealth)
                LinearProgressIndicator(
                    progress = { progress.health.toFloat() / progress.maxHealth.toFloat() },
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = EmeraldHealth,
                    trackColor = MidnightSurface
                )
            }

            // XP Bar
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("XP", style = MaterialTheme.typography.labelSmall, color = SapphireXp)
                LinearProgressIndicator(
                    progress = { progress.xpIntoLevel.toFloat() / progress.xpPerLevel.toFloat() },
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = SapphireXp,
                    trackColor = MidnightSurface
                )
            }
        }
    }
}

@Composable
private fun HudToolbarButton(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        color = MidnightCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.65f))
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .minimumInteractiveComponentSize()
                .testTag(tag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = GoldenParchment,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun MissionTrackerCard(
    tasks: List<MissionTask>,
    completedCount: Int,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        onClick = onToggle,
        modifier = Modifier
            .widthIn(min = 165.dp, max = 235.dp)
            .testTag("mission_tracker_card"),
        color = MidnightCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, GoldenMuted.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mission 01 ($completedCount/5)",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    color = GoldenBright
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse Mission Tracker" else "Expand Mission Tracker",
                    tint = GoldenParchment,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tasks.forEach { task ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (task.completed) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (task.completed) EmeraldHealth else GoldenMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = task.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                                color = if (task.completed) ParchmentSubtle else ParchmentCream,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingVirtualJoystick(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var baseCenter by remember { mutableStateOf<Offset?>(null) }
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val deadzone = 0.16f
    // ±22 degrees forward/backward straight-axis stabilization cone (tan(22°) ≈ 0.404)
    val coneSlope = 0.404f

    Box(
        modifier = modifier
            .size(168.dp)
            .testTag("virtual_joystick")
            .pointerInput(Unit) {
                val maxRadiusPx = size.width * 0.34f
                val defaultCenter = Offset(size.width * 0.5f, size.height * 0.5f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    val anchor = down.position
                    baseCenter = anchor
                    knobOffset = Offset.Zero
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            baseCenter = null
                            knobOffset = Offset.Zero
                            onMove(0f, 0f)
                            break
                        }
                        change.consume()
                        val delta = change.position - anchor
                        val dist = sqrt(delta.x * delta.x + delta.y * delta.y)
                        val clampedDist = min(dist, maxRadiusPx)
                        val scale = if (dist > 1e-4f) clampedDist / dist else 0f
                        val clamped = Offset(delta.x * scale, delta.y * scale)
                        knobOffset = clamped

                        var nx = clamped.x / maxRadiusPx
                        var ny = -clamped.y / maxRadiusPx // up on screen = +Y forward
                        val normLen = sqrt(nx * nx + ny * ny)
                        if (normLen < deadzone) {
                            onMove(0f, 0f)
                        } else {
                            // Rescale smoothly outside deadzone
                            val rescaled = ((normLen - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
                            nx = (nx / normLen) * rescaled
                            ny = (ny / normLen) * rescaled

                            // Forward/backward straight-axis stabilization cone
                            if (abs(ny) > 0.1f && abs(nx) <= abs(ny) * coneSlope) {
                                nx = 0f
                            }
                            onMove(nx, ny)
                        }
                    }
                    // Reset default center visually
                    if (baseCenter == null && defaultCenter.x < 0f) Unit
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = baseCenter ?: Offset(size.width * 0.45f, size.height * 0.55f)
            val outerR = size.width * 0.34f
            val deadzoneR = outerR * deadzone
            val knobPos = center + knobOffset

            drawCircle(
                color = Color(0x660D1838),
                radius = outerR,
                center = center
            )
            drawCircle(
                color = Color(0xAAE6B84D),
                radius = outerR,
                center = center,
                style = Stroke(width = 2.5f)
            )
            drawCircle(
                color = Color(0x44E6B84D),
                radius = deadzoneR,
                center = center,
                style = Stroke(width = 1.5f)
            )
            drawCircle(
                color = Color(0xFFE6B84D),
                radius = outerR * 0.36f,
                center = knobPos
            )
            drawCircle(
                color = Color(0xFFFFE599),
                radius = outerR * 0.22f,
                center = knobPos
            )
        }
    }
}
