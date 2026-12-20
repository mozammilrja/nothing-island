package dev.island.fitness.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.island.data.ExerciseDefinitionEntity
import dev.island.fitness.design.FitnessBottomSheet
import dev.island.fitness.design.FitnessEmptyState
import dev.island.fitness.design.FitnessMuscleMap
import dev.island.fitness.design.FitnessSectionHeader
import dev.island.fitness.design.FitnessTypography
import dev.island.fitness.design.LocalFitnessColors
import dev.island.fitness.ui.FitnessUiState
import dev.island.fitness.workout.WorkoutEngine
import dev.island.model.EquipmentType
import dev.island.model.MuscleGroup
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun FitnessExerciseLibraryScreen(
    state: FitnessUiState,
    onToggleFav: (ExerciseDefinitionEntity) -> Unit,
    onAddCustomExercise: (ExerciseDefinitionEntity) -> Unit,
    onCreateRoutine: (String, String, List<String>, Int, Int) -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    var search by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var selectedMuscle by remember { mutableStateOf<MuscleGroup?>(null) }
    var selectedEquipment by remember { mutableStateOf<EquipmentType?>(null) }
    var detailExercise by remember { mutableStateOf<ExerciseDefinitionEntity?>(null) }
    var showCreateExercise by remember { mutableStateOf(false) }
    var showCreateRoutine by remember { mutableStateOf(false) }

    val bestPrByExercise = remember(state.allSets) {
        state.allSets.groupBy { it.exerciseId }.mapValues { (_, sets) ->
            sets.maxOfOrNull { WorkoutEngine.estimateOneRm(it.weightKg, it.reps) } ?: 0f
        }
    }

    val filtered = remember(state.exercises, search, favoritesOnly, selectedMuscle, selectedEquipment) {
        val q = search.trim().lowercase(Locale.US)
        state.exercises.filter { ex ->
            (!favoritesOnly || ex.isFavorite) &&
                (q.isEmpty() || ex.name.lowercase(Locale.US).contains(q) || ex.primaryMuscle.lowercase(Locale.US).contains(q)) &&
                (selectedMuscle == null || ex.primaryMuscle == selectedMuscle!!.name || ex.secondaryMuscles.contains(selectedMuscle!!.name)) &&
                (selectedEquipment == null || ex.equipment == selectedEquipment!!.name)
        }
    }

    FitnessScaffold(
        title = "Exercise Library",
        onBack = onBack,
        trailing = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(fc.cardBg)
                    .border(1.dp, fc.border, CircleShape)
                    .clickable(role = Role.Button) { showCreateExercise = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Add, contentDescription = "New custom exercise", tint = fc.nothingRed, modifier = Modifier.size(18.dp))
            }
        },
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search ${state.exercises.size} exercises...", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = fc.textSecondary, modifier = Modifier.size(18.dp)) },
                        trailingIcon = if (search.isNotEmpty()) {
                            {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = fc.textSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = fc.cardBg,
                            unfocusedContainerColor = fc.cardBg,
                            focusedBorderColor = fc.nothingRed,
                            unfocusedBorderColor = fc.border,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (favoritesOnly) fc.nothingRed else fc.cardBg)
                            .border(1.dp, if (favoritesOnly) fc.nothingRed else fc.border, RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button) { favoritesOnly = !favoritesOnly }
                            .padding(horizontal = 12.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (favoritesOnly) "★ FAV" else "ALL",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (favoritesOnly) fc.onNothingRed else fc.textPrimary,
                        )
                    }
                }
            }

            item {
                FitnessMuscleMap(
                    highlighted = selectedMuscle?.let { setOf(it) } ?: emptySet(),
                    onToggleMuscle = { m -> selectedMuscle = if (selectedMuscle == m) null else m },
                )
            }

            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (selectedEquipment == null) fc.textPrimary else fc.cardBg)
                            .border(1.dp, if (selectedEquipment == null) fc.textPrimary else fc.border, RoundedCornerShape(99.dp))
                            .clickable(role = Role.Button) { selectedEquipment = null }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            "ALL GEAR",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selectedEquipment == null) fc.onPrimaryButton else fc.textPrimary,
                        )
                    }
                    EquipmentType.entries.forEach { eq ->
                        val sel = eq == selectedEquipment
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .background(if (sel) fc.nothingRed else fc.cardBg)
                                .border(1.dp, if (sel) fc.nothingRed else fc.border, RoundedCornerShape(99.dp))
                                .clickable(role = Role.Button) { selectedEquipment = if (sel) null else eq }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                eq.label.uppercase(Locale.US),
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) fc.onNothingRed else fc.textPrimary,
                            )
                        }
                    }
                }
            }

            item {
                FitnessSectionHeader(
                    title = "Routines (${state.routines.size})",
                    actionLabel = "+ Routine",
                    onAction = { showCreateRoutine = true },
                )
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.routines.forEach { r ->
                        Column(
                            Modifier
                                .width(210.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(fc.cardBg)
                                .border(1.dp, fc.border, RoundedCornerShape(18.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    r.programName.uppercase(Locale.US),
                                    fontFamily = FitnessTypography.NumericFont,
                                    fontSize = 9.sp,
                                    letterSpacing = 1.2.sp,
                                    color = fc.nothingRed,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "${r.defaultSets}×${r.defaultReps}",
                                    fontFamily = FitnessTypography.DisplayFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = fc.textPrimary,
                                )
                            }
                            Text(
                                r.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = fc.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item { FitnessSectionHeader("Exercises (${filtered.size})") }
            if (filtered.isEmpty()) {
                item {
                    FitnessEmptyState(
                        title = "No Matching Exercises",
                        message = "Clear active muscle, gear, or favorites filters or add a custom exercise.",
                        actionLabel = "Reset Filters",
                        onAction = {
                            search = ""
                            favoritesOnly = false
                            selectedMuscle = null
                            selectedEquipment = null
                        },
                    )
                }
            } else {
                items(filtered, key = { it.id }) { ex ->
                    val pr = bestPrByExercise[ex.id] ?: 0f
                    val muscleLabel = runCatching { MuscleGroup.valueOf(ex.primaryMuscle).label }.getOrDefault(ex.primaryMuscle)
                    val equipLabel = runCatching { EquipmentType.valueOf(ex.equipment).label }.getOrDefault(ex.equipment)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(18.dp))
                            .clickable(role = Role.Button) { detailExercise = ex }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(fc.elevatedSurface)
                                .border(1.dp, if (pr > 0f) fc.nothingRed else fc.border, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                muscleLabel.take(3).uppercase(Locale.US),
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (pr > 0f) fc.nothingRed else fc.textPrimary,
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                ex.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = fc.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${muscleLabel.uppercase(Locale.US)} · ${equipLabel.uppercase(Locale.US)}",
                                    fontFamily = FitnessTypography.NumericFont,
                                    fontSize = 10.sp,
                                    color = fc.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (pr > 0f) {
                                    Text(
                                        "· PR ${pr.roundToInt()}KG",
                                        fontFamily = FitnessTypography.NumericFont,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = fc.nothingRed,
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { onToggleFav(ex) }) {
                            Icon(
                                if (ex.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (ex.isFavorite) fc.nothingRed else fc.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }

    detailExercise?.let { ex ->
        val exHistory = state.allSets.filter { it.exerciseId == ex.id }
        val pr1Rm = exHistory.maxOfOrNull { WorkoutEngine.estimateOneRm(it.weightKg, it.reps) } ?: 0f
        val primary = runCatching { MuscleGroup.valueOf(ex.primaryMuscle) }.getOrNull()
        val sec = ex.secondaryMuscles.split(',').mapNotNull { runCatching { MuscleGroup.valueOf(it.trim()) }.getOrNull() }
        FitnessBottomSheet(onDismiss = { detailExercise = null }, title = ex.name) {
            FitnessMuscleMap(highlighted = (listOfNotNull(primary) + sec).toSet())
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(fc.elevatedSurface)
                    .border(1.dp, fc.border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("INSTRUCTIONS", fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, letterSpacing = 1.3.sp, color = fc.textSecondary)
                Text(ex.instructions, style = MaterialTheme.typography.bodyMedium, color = fc.textPrimary)
                if (ex.cues.isNotBlank()) {
                    Text("Form cues: ${ex.cues}", style = MaterialTheme.typography.bodySmall, color = fc.textSecondary)
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(fc.secondaryBg)
                    .border(1.dp, fc.border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(0.9f)) {
                    Text("ESTIMATED 1RM PR", fontFamily = FitnessTypography.NumericFont, fontSize = 10.sp, color = fc.textSecondary)
                    Text(
                        if (pr1Rm > 0f) "${pr1Rm.roundToInt()} KG" else "NO PR",
                        fontFamily = FitnessTypography.DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = if (pr1Rm > 0f) fc.nothingRed else fc.textSecondary,
                    )
                }
                Text(
                    WorkoutEngine.progressiveOverloadHint(exHistory),
                    modifier = Modifier.weight(1.1f),
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 11.sp,
                    color = fc.textPrimary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
        }
    }

    if (showCreateExercise) {
        var name by remember { mutableStateOf("") }
        var muscle by remember { mutableStateOf(MuscleGroup.CHEST) }
        var eq by remember { mutableStateOf(EquipmentType.DUMBBELL) }
        var inst by remember { mutableStateOf("") }
        FitnessBottomSheet(onDismiss = { showCreateExercise = false }, title = "Custom Exercise") {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Exercise name") }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MuscleGroup.entries.forEach { m ->
                    val sel = m == muscle
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (sel) fc.nothingRed else fc.secondaryBg)
                            .border(1.dp, if (sel) fc.nothingRed else fc.border, RoundedCornerShape(99.dp))
                            .clickable { muscle = m }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(m.label, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = if (sel) fc.onNothingRed else fc.textPrimary)
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EquipmentType.entries.forEach { e ->
                    val sel = e == eq
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (sel) fc.textPrimary else fc.secondaryBg)
                            .border(1.dp, if (sel) fc.textPrimary else fc.border, RoundedCornerShape(99.dp))
                            .clickable { eq = e }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(e.label, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = if (sel) fc.onPrimaryButton else fc.textPrimary)
                    }
                }
            }
            OutlinedTextField(value = inst, onValueChange = { inst = it }, label = { Text("Instructions") }, modifier = Modifier.fillMaxWidth())
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(99.dp))
                    .background(fc.nothingRed)
                    .clickable(role = Role.Button) {
                        if (name.isNotBlank()) {
                            onAddCustomExercise(
                                ExerciseDefinitionEntity(
                                    id = "custom_${UUID.randomUUID().toString().take(8)}",
                                    name = name.trim(),
                                    primaryMuscle = muscle.name,
                                    equipment = eq.name,
                                    instructions = inst.ifBlank { "Perform controlled repetitions with full range of motion." },
                                    isCustom = true,
                                ),
                            )
                            showCreateExercise = false
                        }
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Save Exercise", fontFamily = FitnessTypography.NumericFont, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fc.onNothingRed) }
        }
    }

    if (showCreateRoutine) {
        var rName by remember { mutableStateOf("") }
        var programName by remember { mutableStateOf("Custom Split") }
        var setsCount by remember { mutableIntStateOf(3) }
        var repsCount by remember { mutableIntStateOf(10) }
        val chosenIds = remember { state.exercises.take(4).map { it.id } }
        FitnessBottomSheet(onDismiss = { showCreateRoutine = false }, title = "New Workout Routine") {
            OutlinedTextField(value = rName, onValueChange = { rName = it }, label = { Text("Routine name (e.g. Upper Body A)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = programName, onValueChange = { programName = it }, label = { Text("Program split") }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 4, 5).forEach { s ->
                    val sel = s == setsCount
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) fc.nothingRed else fc.secondaryBg)
                            .border(1.dp, if (sel) fc.nothingRed else fc.border, RoundedCornerShape(12.dp))
                            .clickable { setsCount = s }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("$s Sets", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, color = if (sel) fc.onNothingRed else fc.textPrimary) }
                }
                listOf(8, 10, 12).forEach { r ->
                    val sel = r == repsCount
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) fc.textPrimary else fc.secondaryBg)
                            .border(1.dp, if (sel) fc.textPrimary else fc.border, RoundedCornerShape(12.dp))
                            .clickable { repsCount = r }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("$r Reps", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, color = if (sel) fc.onPrimaryButton else fc.textPrimary) }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(99.dp))
                    .background(fc.nothingRed)
                    .clickable(role = Role.Button) {
                        if (rName.isNotBlank() && chosenIds.isNotEmpty()) {
                            onCreateRoutine(rName.trim(), programName.trim().ifBlank { "Custom" }, chosenIds, setsCount, repsCount)
                            showCreateRoutine = false
                        }
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Create Routine", fontFamily = FitnessTypography.NumericFont, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = fc.onNothingRed) }
        }
    }
}
