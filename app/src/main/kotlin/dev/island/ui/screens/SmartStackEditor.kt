package dev.island.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.island.designsystem.DotMatrix
import dev.island.designsystem.SearchField
import dev.island.designsystem.SwitchRow
import dev.island.model.SmartStackConfig
import dev.island.model.WidgetKind
import kotlin.math.roundToInt

/** Shared by the launcher's configuration screen and Widget Studio. The parent owns the draft. */
@Composable
internal fun SmartStackEditor(
    config: SmartStackConfig,
    onChange: (SmartStackConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cards = remember(config.cards) { config.kinds() }
    var adding by rememberSaveable { mutableStateOf(false) }
    fun update(next: List<WidgetKind>) {
        onChange(config.copy(cards = next.map { it.name }).normalized())
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SwitchRow(
            "Smart Rotate", config.smartRotate,
            onChange = { onChange(config.copy(smartRotate = it)) },
            subtitle = "Bring timers, music, upcoming events and charging to the front when relevant.",
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Card order", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Touch and hold a card, then drag to reorder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (cards.size < SmartStackConfig.MAX_CARDS) {
                        StudioActionButton("Add card", { adding = true }, primary = true, height = 48.dp)
                    } else {
                        Text("Stack full", style = MaterialTheme.typography.labelMedium)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                StackCardRows(
                    cards = cards,
                    onMove = { from, to -> update(cards.toMutableList().apply { add(to, removeAt(from)) }) },
                    onRemove = { update(cards - it) },
                )
            }
        }
    }
    if (adding && cards.size < SmartStackConfig.MAX_CARDS) {
        StackCardPicker(cards, onDismiss = { adding = false }) { kind ->
            adding = false
            update(cards + kind)
        }
    }
}

@Composable
private fun StackCardRows(
    cards: List<WidgetKind>,
    onMove: (Int, Int) -> Unit,
    onRemove: (WidgetKind) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val move by rememberUpdatedState(onMove)
    val lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
    val rowHeight = with(LocalDensity.current) { maxOf(52.dp, lineHeight.toDp() * 2 + 8.dp) }
    val step = with(LocalDensity.current) { rowHeight.roundToPx() }
    var dragging by remember(cards, step) { mutableIntStateOf(-1) }
    var dragY by remember(cards, step) { mutableFloatStateOf(0f) }
    fun target() = (dragging + (dragY / step).roundToInt()).coerceIn(cards.indices)
    val destination = target()

    // Touch-and-hold any card to pick it up, then drag; neighbors slide out of the way.
    // Only the final drop writes to Studio.
    cards.forEachIndexed { index, kind ->
        key(kind) {
            val held = index == dragging
            val shift = when {
                dragging < 0 -> 0
                index in (dragging + 1)..destination -> -step
                index in destination until dragging -> step
                else -> 0
            }
            val slide by animateFloatAsState(shift.toFloat(), label = "Card position")
            val lift by animateFloatAsState(if (held) 1.03f else 1f, label = "Card lift")
            val label = if (held) "Holding ${kind.title} at position ${destination + 1}" else null
            Row(
                Modifier.fillMaxWidth().height(rowHeight)
                    .zIndex(if (held) 1f else 0f)
                    .graphicsLayer {
                        scaleX = lift
                        scaleY = lift
                    }
                    .offset {
                        val y = when {
                            held -> dragY.roundToInt()
                            dragging >= 0 -> slide.roundToInt()
                            else -> 0
                        }
                        IntOffset(0, y)
                    }
                    .background(
                        if (held) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
                        RoundedCornerShape(if (held) 12.dp else 0.dp),
                    )
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).fillMaxHeight()
                        .semantics {
                            contentDescription = "Reorder ${kind.title}"
                            if (label != null) stateDescription = label
                            customActions = listOf(
                                CustomAccessibilityAction("Move ${kind.title} up") {
                                    if (index > 0) move(index, index - 1)
                                    true
                                },
                                CustomAccessibilityAction("Move ${kind.title} down") {
                                    if (index < cards.lastIndex) move(index, index + 1)
                                    true
                                },
                            )
                        }
                        .pointerInput(index, cards, step) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragY = 0f
                                    dragging = index
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDragCancel = {
                                    dragging = -1
                                    dragY = 0f
                                },
                                onDragEnd = {
                                    val to = target()
                                    dragging = -1
                                    dragY = 0f
                                    if (index != to) move(index, to)
                                },
                            ) { change, delta ->
                                change.consume()
                                val before = target()
                                dragY = (dragY + delta.y).coerceIn(-index * step.toFloat(), (cards.lastIndex - index) * step.toFloat())
                                if (target() != before) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        Modifier.width(48.dp).height(rowHeight),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        val slot = if (held) destination else index + shift / step
                        Text(
                            (slot + 1).toString().padStart(2, '0'),
                            fontFamily = DotMatrix, fontSize = 18.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold,
                            color = if (held) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                        )
                        Icon(
                            Icons.Default.DragHandle, null, Modifier.size(18.dp),
                            tint = if (held) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        kind.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { onRemove(kind) },
                    enabled = cards.size > SmartStackConfig.MIN_CARDS,
                ) {
                    Icon(Icons.Outlined.RemoveCircleOutline, "Remove ${kind.title}", Modifier.size(20.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StackCardPicker(
    cards: List<WidgetKind>,
    onDismiss: () -> Unit,
    onPick: (WidgetKind) -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    val groups = remember(cards, search) {
        val query = search.trim()
        WidgetKind.entries.filter { kind ->
            kind != WidgetKind.SMART_STACK && kind !in cards &&
                (kind.title.contains(query, ignoreCase = true) || kind.category.label.contains(query, ignoreCase = true))
        }.groupBy { it.category }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ADD CARD", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                Text("${cards.size} / ${SmartStackConfig.MAX_CARDS}", style = MaterialTheme.typography.labelLarge)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, "Close card picker")
                }
            }
            SearchField(search, { search = it }, "Search widgets")
            key(search) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                    if (groups.isEmpty()) {
                        item { Text("No more matching widgets.", Modifier.padding(16.dp)) }
                    }
                    groups.forEach { (category, kinds) ->
                        item {
                            Text(
                                category.label.uppercase(),
                                Modifier.padding(start = 12.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        items(kinds, key = { it.name }) { kind ->
                            Row(
                                Modifier.fillMaxWidth().clickable(
                                    role = Role.Button, onClickLabel = "Add ${kind.title}", onClick = { onPick(kind) },
                                ).heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(kind.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                Icon(Icons.Default.Add, null, Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
