package dev.island.designsystem

import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Screen frame: dot-matrix title, back arrow, and a lazy list of content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IslandScreen(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title.uppercase(), style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(0.85.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = { actions() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        // The list starts below the (opaque) top bar rather than under it, so pinned headers are never covered.
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = pad.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

/** Uppercase small label above a group of rows. */
fun LazyListScope.section(title: String, note: String? = null) {
    item(key = "section-$title") {
        Column(Modifier.padding(top = 22.dp, bottom = 8.dp, start = 4.dp)) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
fun RowCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(0.85.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) { content() }
}

@Composable
private fun RowText(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, enabled: Boolean = true) {
    RowCard(Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowText(title, subtitle, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked, onCheckedChange = null, enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = MaterialTheme.colorScheme.secondary,
                    checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                ),
            )
        }
    }
}

@Composable
fun NavRow(title: String, subtitle: String? = null, icon: ImageVector? = null, trailing: String? = null, onClick: () -> Unit) {
    RowCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
            }
            RowText(title, subtitle, Modifier.weight(1f))
            if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun InfoRow(title: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    RowCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor)
        }
    }
}

/** Status line with a coloured dot: green when ok, red when action is needed. */
@Composable
fun StatusRow(title: String, ok: Boolean, detail: String? = null, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    RowCard(onClick = onAction) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (ok) IslandColors.Green else IslandColors.Red))
            Spacer(Modifier.width(14.dp))
            RowText(title, detail, Modifier.weight(1f))
            if (actionLabel != null && !ok) Text(actionLabel.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    steps: Int = 0,
    format: (Float) -> String = { "%.2f".format(it) },
    subtitle: String? = null,
) {
    // Local state while dragging; commit on release so we don't write DataStore on every frame.
    var local by remember(value) { mutableFloatStateOf(value) }
    RowCard {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RowText(title, subtitle, Modifier.weight(1f))
                Text(format(local), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Slider(
                value = local, onValueChange = { local = it }, onValueChangeFinished = { onChange(local) },
                valueRange = range, steps = steps,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.secondary,
                    activeTrackColor = MaterialTheme.colorScheme.secondary,
                    inactiveTrackColor = MaterialTheme.colorScheme.outline,
                    activeTickColor = MaterialTheme.colorScheme.onSecondary,
                    inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
fun IntSliderRow(title: String, value: Int, range: IntRange, onChange: (Int) -> Unit, unit: String = "", subtitle: String? = null) =
    SliderRow(
        title, value.toFloat(), range.first.toFloat()..range.last.toFloat(), { onChange(it.roundToInt()) },
        steps = (range.last - range.first - 1).coerceIn(0, 100), format = { "${it.roundToInt()}$unit" }, subtitle = subtitle,
    )

/** A row that opens a single-choice dialog. */
@Composable
fun <T> ChoiceRow(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, subtitle: String? = null) {
    var open by remember { mutableStateOf(false) }
    NavRow(title = title, subtitle = subtitle, trailing = label(selected), onClick = { open = true })
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
            title = { Text(title) },
            text = {
                Column {
                    options.forEach { o ->
                        Row(
                            Modifier.fillMaxWidth().selectable(o == selected, role = Role.RadioButton) { onSelect(o); open = false }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = o == selected, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(label(o))
                        }
                    }
                }
            },
        )
    }
}

/** Capsule button in the Nothing style: outlined, uppercase label; filled when [primary]. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true) {
    val shape = RoundedCornerShape(50)
    val bg = if (primary) MaterialTheme.colorScheme.onBackground else Color.Transparent
    val fg = if (primary) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground
    Box(
        modifier
            .height(52.dp)
            .clip(shape)
            .background(if (primary) bg.copy(alpha = if (enabled) 1f else 0.4f) else Color.Transparent)
            .border(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = if (enabled) 0.9f else 0.3f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelLarge, color = fg.copy(alpha = if (enabled) 1f else 0.5f))
    }
}

/** Decorative field of dots that pulse gently, used on onboarding screens. */
@Composable
fun DotField(modifier: Modifier = Modifier, dot: Dp = 3.dp, gap: Dp = 14.dp, color: Color = MaterialTheme.colorScheme.onBackground, highlight: Float = 0f) {
    val h by animateFloatAsState(highlight, label = "dots")
    Canvas(modifier) {
        val step = gap.toPx()
        val r = dot.toPx() / 2
        val cols = (size.width / step).toInt()
        val rows = (size.height / step).toInt()
        val cx = size.width / 2; val cy = size.height / 2
        val maxD = kotlin.math.hypot(cx, cy)
        for (i in 0..cols) for (j in 0..rows) {
            val x = i * step + (size.width - cols * step) / 2
            val y = j * step + (size.height - rows * step) / 2
            val d = kotlin.math.hypot(x - cx, y - cy) / maxD
            val a = (0.12f + 0.6f * (1f - d) * (0.4f + 0.6f * h)).coerceIn(0.05f, 0.9f)
            drawCircle(color.copy(alpha = a), r, Offset(x, y))
        }
    }
}

/** A row of colour swatches; the selected one is ringed. Each swatch is a labelled radio button for TalkBack. */
@Composable
fun SwatchRow(title: String, colors: List<Pair<String, Long>>, selected: Long, onSelect: (Long) -> Unit) {
    RowCard {
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((name, argb) in colors) {
                    val isSel = argb == selected
                    Box(
                        Modifier.size(36.dp).clip(CircleShape)
                            .border(if (isSel) 3.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, CircleShape)
                            .padding(5.dp).clip(CircleShape).background(Color(argb))
                            .selectable(isSel, role = Role.RadioButton, onClick = { onSelect(argb) })
                            .semantics { contentDescription = name },
                    )
                }
            }
        }
    }
}

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

/** One destination of [NothingNavigationBar]. */
data class NavTab(val route: String, val label: String, val icon: ImageVector)

/** Bottom navigation shared by the four top-level tabs: monochrome, with the selected tab in the accent colour. */
@Composable
fun NothingNavigationBar(tabs: List<NavTab>, selected: String?, onSelect: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val compact = tabs.size >= 6
    val labelStyle = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium
    Column(Modifier.fillMaxWidth().background(cs.background)) {
        Box(Modifier.fillMaxWidth().height(0.85.dp).background(cs.outline))
        androidx.compose.material3.NavigationBar(containerColor = cs.background, tonalElevation = 0.dp) {
            tabs.forEach { t ->
                val isSel = t.route == selected
                NavigationBarItem(
                    selected = isSel,
                    onClick = { if (!isSel) onSelect(t.route) },
                    icon = { Icon(t.icon, contentDescription = null) },
                    label = {
                        Text(
                            t.label,
                            style = labelStyle,
                            maxLines = 1,
                            softWrap = false,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    },
                    colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                        selectedIconColor = cs.secondary,
                        selectedTextColor = cs.onBackground,
                        indicatorColor = cs.surfaceContainerHigh,
                        unselectedIconColor = cs.onSurfaceVariant,
                        unselectedTextColor = cs.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}

/** Pill-shaped segmented control (one choice of a few), shared by the timer tabs and list modes. */
@Composable
fun SegmentedControl(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp),
    ) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            val bg by androidx.compose.animation.animateColorAsState(if (on) MaterialTheme.colorScheme.onBackground else Color.Transparent, label = "segment")
            Box(
                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50)).background(bg)
                    .selectable(selected = on, role = Role.Tab) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(o.uppercase(), style = MaterialTheme.typography.labelLarge, maxLines = 1,
                    color = if (on) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Rounded search box used above long lists. */
@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    androidx.compose.material3.TextField(
        value = value, onValueChange = onChange, singleLine = true,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(androidx.compose.material.icons.Icons.Default.Search, contentDescription = null) },
        trailingIcon = if (value.isNotEmpty()) { { IconButton(onClick = { onChange("") }) { Icon(androidx.compose.material.icons.Icons.Default.Close, contentDescription = "Clear search") } } } else null,
        shape = RoundedCornerShape(50),
        colors = androidx.compose.material3.TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}
