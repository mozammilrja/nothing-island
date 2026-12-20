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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import java.text.NumberFormat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.island.data.FoodItemEntity
import dev.island.data.MealLogEntity
import dev.island.fitness.design.FitnessBarChart
import dev.island.fitness.design.FitnessBottomSheet
import dev.island.fitness.design.FitnessEmptyState
import dev.island.fitness.design.FitnessHydrationGrid
import dev.island.fitness.design.FitnessMetricCard
import dev.island.fitness.design.FitnessSectionHeader
import dev.island.fitness.design.FitnessSegmentedProgressBar
import dev.island.fitness.design.FitnessTypography
import dev.island.fitness.design.LocalFitnessColors
import dev.island.fitness.ui.FitnessUiState
import dev.island.model.BeverageType
import dev.island.model.MealType
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun FitnessNutritionScreen(
    state: FitnessUiState,
    onLogFood: (FoodItemEntity, MealType, Float) -> Unit,
    onDeleteMeal: (MealLogEntity) -> Unit,
    onAddCustomFood: (FoodItemEntity) -> Unit,
    onToggleFavorite: (FoodItemEntity) -> Unit,
    onFindBarcode: suspend (String) -> FoodItemEntity?,
    onSaveRecipe: (String, Float, List<Pair<FoodItemEntity, Float>>) -> Unit,
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    val scope = rememberCoroutineScope()
    var activeMeal by remember { mutableStateOf(MealType.BREAKFAST) }
    var search by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("All") } // All, Indian, Fav
    var showCustomSheet by remember { mutableStateOf(false) }
    var showBarcodeSheet by remember { mutableStateOf(false) }
    var showRecipeSheet by remember { mutableStateOf(false) }
    var servingInput by remember { mutableStateOf("1.0") }

    val filteredFoods = remember(state.foods, search, filterMode) {
        val q = search.trim().lowercase()
        state.foods.filter { f ->
            (q.isEmpty() || f.name.lowercase().contains(q) || f.category.lowercase().contains(q)) &&
                when (filterMode) {
                    "Indian" -> f.isIndian
                    "Favorites" -> f.isFavorite
                    else -> true
                }
        }
    }

    val daySeries = remember(state.mealsHistory, state.todayEpochDay) {
        (state.todayEpochDay - 6..state.todayEpochDay).map { day ->
            val lbl = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("E", Locale.getDefault())).take(1)
            val cal = state.mealsHistory.filter { it.epochDay == day }.sumOf { it.calories }.toFloat()
            lbl to cal
        }
    }

    val fiberTotal = state.todayMeals.sumOf { it.fiberG.toDouble() }.roundToInt()
    val sugarTotal = state.todayMeals.sumOf { it.sugarG.toDouble() }.roundToInt()
    val sodiumTotal = state.todayMeals.sumOf { it.sodiumMg.toDouble() }.roundToInt()

    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val mealFmt = remember { SimpleDateFormat("HH:mm", Locale.US) }

    FitnessScaffold(
        title = "NUTRITION",
        onBack = onBack,
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                val calGoal = state.profile.calorieGoalKcal.coerceAtLeast(1)
                val remaining = (calGoal - state.todayCaloriesEaten).coerceAtLeast(0)
                val pct = ((state.todayCaloriesEaten * 100f) / calGoal).roundToInt().coerceIn(0, 999)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("DAILY ENERGY INTAKE", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                        Text("${numFmt.format(remaining)} KCAL LEFT", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textPrimary)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(fontFamily = FitnessTypography.DisplayFont, fontSize = 32.sp, color = fc.textPrimary)) {
                                    append(numFmt.format(state.todayCaloriesEaten))
                                }
                                withStyle(SpanStyle(fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, color = fc.textSecondary)) {
                                    append(" / ${numFmt.format(calGoal)} kcal")
                                }
                            },
                            maxLines = 1,
                        )
                        Text("$pct%", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, color = fc.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    FitnessSegmentedProgressBar(
                        segments = 16,
                        progress = state.todayCaloriesEaten.toFloat() / calGoal,
                        activeColor = fc.textPrimary,
                        trailRedCount = 2,
                        height = 8.dp,
                    )
                    HorizontalDivider(thickness = 1.dp, color = fc.border)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MacroColumn("PROTEIN", state.todayProteinG.roundToInt(), state.profile.proteinGoalG, Modifier.weight(1f))
                        MacroColumn("CARBS", state.todayCarbsG.roundToInt(), state.profile.carbsGoalG, Modifier.weight(1f))
                        MacroColumn("FAT", state.todayFatG.roundToInt(), state.profile.fatGoalG, Modifier.weight(1f))
                    }
                    if (fiberTotal > 0 || sugarTotal > 0 || sodiumTotal > 0) {
                        Text(
                            "Fiber ${fiberTotal}g · Sugar ${sugarTotal}g · Sodium ${sodiumTotal}mg",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 10.sp,
                            color = fc.textSecondary,
                        )
                    }
                }
            }

            // Scan Barcode + Add Meal pills matching Stitch
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(fc.textPrimary)
                            .clickable(role = Role.Button) { showBarcodeSheet = true },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = fc.onPrimaryButton, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text("Scan barcode", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = fc.onPrimaryButton)
                    }
                    Row(
                        Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(99.dp))
                            .clickable(role = Role.Button) { showCustomSheet = true },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = fc.textPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text("Add meal", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = fc.textPrimary)
                    }
                }
            }

            // Today's Meals section matching Stitch card list
            item {
                Text(
                    "TODAY'S MEALS",
                    fontFamily = FitnessTypography.NumericFont,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = fc.textSecondary,
                )
            }
            if (state.todayMeals.isEmpty()) {
                item {
                    FitnessEmptyState(
                        title = "No Meals Logged Today",
                        message = "Tap Add meal or pick a food from the offline catalog below.",
                    )
                }
            } else {
                items(state.todayMeals, key = { it.id }) { log ->
                    val mealPrefix = MealType.entries.firstOrNull { it.name == log.mealType }?.label ?: log.mealType
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                "$mealPrefix · ${log.foodName}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = fc.textPrimary,
                            )
                            Text(
                                "${mealFmt.format(Date(log.loggedAtWallMs))} · P ${log.proteinG.roundToInt()}g · C ${log.carbsG.roundToInt()}g · F ${log.fatG.roundToInt()}g",
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                color = fc.textSecondary,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${log.calories}",
                                fontFamily = FitnessTypography.DisplayFont,
                                fontSize = 22.sp,
                                color = fc.textPrimary,
                            )
                            IconButton(onClick = { onDeleteMeal(log) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete log", tint = fc.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("7-Day Calorie Trend", style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                    FitnessBarChart(
                        labels = daySeries.map { it.first },
                        values = daySeries.map { it.second },
                        barColor = fc.textPrimary,
                        height = 100.dp,
                        unitSuffix = "kcal",
                        goalLine = state.profile.calorieGoalKcal.toFloat(),
                    )
                }
            }

            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MealType.entries.forEach { m ->
                        val sel = m == activeMeal
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(if (sel) fc.nothingRed else fc.cardBg)
                                .border(1.dp, if (sel) fc.nothingRed else fc.border, RoundedCornerShape(50))
                                .clickable(role = Role.Button) { activeMeal = m }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(m.label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = if (sel) fc.onNothingRed else fc.textPrimary)
                        }
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(50))
                            .clickable(role = Role.Button) { showRecipeSheet = true }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) { Text("+ Recipe", style = MaterialTheme.typography.labelMedium, color = fc.textPrimary) }
                }
            }

            item { FitnessSectionHeader("Offline Food Catalog (${filteredFoods.size})") }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            label = { Text("Search Dal, Roti, Oats...") },
                            singleLine = true,
                            modifier = Modifier.weight(2f),
                        )
                        OutlinedTextField(
                            value = servingInput,
                            onValueChange = { servingInput = it },
                            label = { Text("Servings") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("All", "Indian", "Favorites").forEach { fm ->
                            val sel = fm == filterMode
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (sel) fc.secondarySurface else fc.cardBg)
                                    .clickable(role = Role.Button) { filterMode = fm }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(fm, style = MaterialTheme.typography.labelSmall, color = if (sel) fc.nutritionMetric else fc.textSecondary)
                            }
                        }
                    }
                }
            }
            items(filteredFoods, key = { it.id }) { food ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(fc.cardBg)
                        .clickable(role = Role.Button) {
                            onLogFood(food, activeMeal, servingInput.toFloatOrNull() ?: 1f)
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(food.name, style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                        Text(
                            "${food.servingLabel} · ${food.calories} kcal · P ${food.proteinG}g",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FitnessTypography.NumericFont),
                            color = fc.textSecondary,
                        )
                    }
                    IconButton(onClick = { onToggleFavorite(food) }) {
                        Icon(if (food.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = "Favorite", tint = if (food.isFavorite) fc.moveRing else fc.textSecondary)
                    }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(fc.textPrimary)
                            .clickable(role = Role.Button) { onLogFood(food, activeMeal, servingInput.toFloatOrNull() ?: 1f) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) { Text("+ Add", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = fc.onPrimaryButton) }
                }
            }
        }
    }

    if (showCustomSheet) {
        var name by remember { mutableStateOf("") }
        var cal by remember { mutableStateOf("200") }
        var prot by remember { mutableStateOf("10") }
        var carb by remember { mutableStateOf("25") }
        var fat by remember { mutableStateOf("6") }
        FitnessBottomSheet(onDismiss = { showCustomSheet = false }, title = "Create Custom Food") {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Food name") }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = cal, onValueChange = { cal = it }, label = { Text("kcal") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = prot, onValueChange = { prot = it }, label = { Text("P(g)") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = carb, onValueChange = { carb = it }, label = { Text("C(g)") }, modifier = Modifier.weight(1f))
                OutlinedTextField(value = fat, onValueChange = { fat = it }, label = { Text("F(g)") }, modifier = Modifier.weight(1f))
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(fc.nothingRed)
                    .clickable(role = Role.Button) {
                        if (name.isNotBlank()) {
                            val item = FoodItemEntity(
                                id = "custom_${UUID.randomUUID().toString().take(8)}",
                                name = name.trim(),
                                category = "Custom",
                                servingLabel = "1 serving",
                                servingGrams = 100f,
                                calories = cal.toIntOrNull() ?: 0,
                                proteinG = prot.toFloatOrNull() ?: 0f,
                                carbsG = carb.toFloatOrNull() ?: 0f,
                                fatG = fat.toFloatOrNull() ?: 0f,
                                isCustom = true,
                            )
                            onAddCustomFood(item)
                            onLogFood(item, activeMeal, 1f)
                            showCustomSheet = false
                        }
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Save & Log", style = MaterialTheme.typography.labelLarge, color = fc.onNothingRed) }
        }
    }

    if (showBarcodeSheet) {
        var code by remember { mutableStateOf("8901000000035") }
        var matchResult by remember { mutableStateOf<FoodItemEntity?>(null) }
        var statusMsg by remember { mutableStateOf("Enter EAN/UPC barcode (offline catalog lookup)") }
        FitnessBottomSheet(onDismiss = { showBarcodeSheet = false }, title = "Barcode Food Lookup") {
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Barcode digits") }, modifier = Modifier.fillMaxWidth())
            Text(statusMsg, style = MaterialTheme.typography.bodySmall, color = fc.textSecondary)
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(fc.textPrimary)
                    .clickable(role = Role.Button) {
                        scope.launch {
                            val found = onFindBarcode(code)
                            matchResult = found
                            statusMsg = found?.let { "Matched: ${it.name} (${it.calories} kcal)" } ?: "No local food matches barcode $code"
                        }
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Lookup Offline Barcode", style = MaterialTheme.typography.labelLarge, color = fc.onPrimaryButton) }
            matchResult?.let { matched ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                        .background(fc.nothingRed)
                        .clickable(role = Role.Button) {
                            onLogFood(matched, activeMeal, 1f)
                            showBarcodeSheet = false
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("Log ${matched.name}", style = MaterialTheme.typography.labelLarge, color = fc.onNothingRed) }
            }
        }
    }

    if (showRecipeSheet) {
        var recipeName by remember { mutableStateOf("Post-Workout Oats Shake") }
        var yieldStr by remember { mutableStateOf("1") }
        val baseItems = remember(state.foods) { state.foods.take(3).map { it to 1f } }
        FitnessBottomSheet(onDismiss = { showRecipeSheet = false }, title = "Quick Recipe Builder") {
            OutlinedTextField(value = recipeName, onValueChange = { recipeName = it }, label = { Text("Recipe name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = yieldStr, onValueChange = { yieldStr = it }, label = { Text("Servings yield") }, modifier = Modifier.fillMaxWidth())
            Text("Saved recipes: ${state.recipes.size}", style = MaterialTheme.typography.bodySmall, color = fc.textSecondary)
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(fc.textPrimary)
                    .clickable(role = Role.Button) {
                        if (recipeName.isNotBlank() && baseItems.isNotEmpty()) {
                            onSaveRecipe(recipeName.trim(), yieldStr.toFloatOrNull() ?: 1f, baseItems)
                            showRecipeSheet = false
                        }
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Save Recipe", style = MaterialTheme.typography.labelLarge, color = fc.onPrimaryButton) }
        }
    }
}

@Composable
private fun MacroColumn(
    label: String,
    grams: Int,
    goal: Int,
    modifier: Modifier = Modifier,
) {
    val fc = LocalFitnessColors.current
    Column(
        modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
        Text("${grams}g", fontFamily = FitnessTypography.DisplayFont, fontSize = 22.sp, color = fc.textPrimary)
        Text("/ ${goal}g", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
    }
}

@Composable
fun FitnessHydrationScreen(
    state: FitnessUiState,
    onAddWater: (Int, BeverageType) -> Unit,
    onUndo: () -> Unit,
    onDeleteLog: (dev.island.data.HydrationLogEntity) -> Unit,
    onToggleReminders: () -> Unit = {},
    onTriggerReminderPing: () -> Unit = {},
    onBack: () -> Unit,
) {
    val fc = LocalFitnessColors.current
    var selectedBev by remember { mutableStateOf(BeverageType.WATER) }
    var customMl by remember { mutableStateOf("350") }
    val fmt = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    val weekSeries = remember(state.hydrationHistory, state.todayEpochDay) {
        (state.todayEpochDay - 6..state.todayEpochDay).map { day ->
            val lbl = LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("E", Locale.getDefault())).take(1)
            val sum = state.hydrationHistory.filter { it.epochDay == day }.sumOf { it.effectiveMl }.toFloat()
            lbl to sum
        }
    }

    FitnessScaffold(
        title = "HYDRATION",
        onBack = onBack,
    ) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Centered Stitch 10x5 Hydration Card
            item {
                val goalMl = state.profile.waterGoalMl.coerceAtLeast(1)
                val remaining = (goalMl - state.todayWaterMl).coerceAtLeast(0)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        "DAILY WATER INTAKE",
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = fc.textSecondary,
                    )
                    FitnessHydrationGrid(progress = state.todayWaterMl.toFloat() / goalMl)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${numFmt.format(state.todayWaterMl)} ml",
                            fontFamily = FitnessTypography.DisplayFont,
                            fontSize = 32.sp,
                            color = fc.textPrimary,
                        )
                        Text(
                            "${numFmt.format(remaining)} ml remaining · ${numFmt.format(goalMl)} ml goal",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            color = fc.textSecondary,
                        )
                    }
                }
            }

            // Quick Log 3 pill buttons (+250 ML filled white primary, +500 ML, +750 ML)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("QUICK LOG", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
                        Text(
                            "UNDO",
                            fontFamily = FitnessTypography.NumericFont,
                            fontSize = 11.sp,
                            color = fc.nothingRed,
                            modifier = Modifier.clickable(role = Role.Button, onClick = onUndo),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(250, 500, 750).forEachIndexed { idx, ml ->
                            val primary = idx == 0
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (primary) fc.textPrimary else fc.cardBg)
                                    .border(1.dp, if (primary) fc.textPrimary else fc.border, RoundedCornerShape(99.dp))
                                    .clickable(role = Role.Button) { onAddWater(ml, selectedBev) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "+$ml ML",
                                    fontFamily = FitnessTypography.NumericFont,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (primary) fc.onPrimaryButton else fc.textPrimary,
                                )
                            }
                        }
                    }
                }
            }

            // Nothing Island Reminders Card
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(24.dp))
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Nothing Island Reminders", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = fc.textPrimary)
                        Text("Every 2 hours · 08:00 – 21:00", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, color = fc.textSecondary)
                    }
                    Switch(
                        checked = state.profile.hydrationReminders,
                        onCheckedChange = { onToggleReminders() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = fc.onNothingRed,
                            checkedTrackColor = fc.nothingRed,
                            uncheckedThumbColor = fc.textSecondary,
                            uncheckedTrackColor = fc.secondarySurface,
                        ),
                    )
                }
            }

            // Today's Intake History
            item {
                Text("TODAY'S LOG", fontFamily = FitnessTypography.NumericFont, fontSize = 11.sp, letterSpacing = 1.sp, color = fc.textSecondary)
            }
            if (state.todayHydration.isEmpty()) {
                item {
                    FitnessEmptyState(title = "No Water Logged Yet", message = "Tap +250 ML above to log your first drink.")
                }
            } else {
                items(state.todayHydration, key = { it.id }) { log ->
                    val label = BeverageType.entries.firstOrNull { it.name == log.beverageType }?.label ?: log.beverageType
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(fc.cardBg)
                            .border(1.dp, fc.border, RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = fc.textPrimary)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "${log.amountMl} ml · ${fmt.format(Date(log.loggedAtWallMs))}",
                                fontFamily = FitnessTypography.NumericFont,
                                fontSize = 11.sp,
                                color = fc.textSecondary,
                            )
                            IconButton(onClick = { onDeleteLog(log) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete entry", tint = fc.textSecondary, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }

            // Secondary beverage selector, custom ml & 7-day trend
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BeverageType.entries.forEach { b ->
                            val sel = b == selectedBev
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (sel) fc.textPrimary else fc.secondarySurface)
                                    .clickable(role = Role.Button) { selectedBev = b }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            ) { Text(b.label, style = MaterialTheme.typography.labelSmall, color = if (sel) fc.onPrimaryButton else fc.textPrimary) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = customMl, onValueChange = { customMl = it }, label = { Text("Custom ml") }, singleLine = true, modifier = Modifier.weight(1f))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(fc.textPrimary)
                                .clickable(role = Role.Button) { customMl.toIntOrNull()?.let { onAddWater(it, selectedBev) } }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) { Text("Add", fontFamily = FitnessTypography.NumericFont, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = fc.onPrimaryButton) }
                    }
                    Text(
                        "Test Island Hydration Cue →",
                        fontFamily = FitnessTypography.NumericFont,
                        fontSize = 11.sp,
                        color = fc.nothingRed,
                        modifier = Modifier.clickable(role = Role.Button, onClick = onTriggerReminderPing).padding(top = 2.dp),
                    )
                }
            }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(fc.cardBg)
                        .border(1.dp, fc.border, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("7-Day Hydration", style = MaterialTheme.typography.titleSmall, color = fc.textPrimary)
                    FitnessBarChart(
                        labels = weekSeries.map { it.first },
                        values = weekSeries.map { it.second },
                        barColor = fc.hydrationMetric,
                        height = 100.dp,
                        unitSuffix = "ml",
                        goalLine = state.profile.waterGoalMl.toFloat(),
                    )
                }
            }
        }
    }
}
