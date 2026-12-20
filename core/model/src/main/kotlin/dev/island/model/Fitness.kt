package dev.island.model

import kotlinx.serialization.Serializable

/** All 21 supported workout modalities across outdoor GPS, indoor cardio, strength, mobility and mindfulness. */
@Serializable
enum class WorkoutType(
    val label: String,
    val isOutdoorGps: Boolean = false,
    val isStrength: Boolean = false,
    val metValue: Float = 4.5f,
    val glyph: Glyph = Glyph.WALK,
) {
    OUTDOOR_WALK("Outdoor Walk", isOutdoorGps = true, metValue = 3.8f, glyph = Glyph.WALK),
    INDOOR_WALK("Indoor Walk", metValue = 3.5f, glyph = Glyph.WALK),
    OUTDOOR_RUN("Outdoor Run", isOutdoorGps = true, metValue = 9.0f, glyph = Glyph.RUN),
    INDOOR_RUN("Indoor Run", metValue = 8.5f, glyph = Glyph.RUN),
    OUTDOOR_CYCLE("Outdoor Cycling", isOutdoorGps = true, metValue = 7.5f, glyph = Glyph.BIKE),
    INDOOR_CYCLE("Indoor Cycling", metValue = 7.0f, glyph = Glyph.BIKE),
    STRENGTH("Strength Training", isStrength = true, metValue = 5.0f, glyph = Glyph.DUMBBELL),
    FUNCTIONAL("Functional Training", isStrength = true, metValue = 5.8f, glyph = Glyph.DUMBBELL),
    HIIT("HIIT", metValue = 8.5f, glyph = Glyph.FLAME),
    YOGA("Yoga", metValue = 2.8f, glyph = Glyph.LOTUS),
    PILATES("Pilates", metValue = 3.2f, glyph = Glyph.LOTUS),
    STRETCHING("Stretching", metValue = 2.3f, glyph = Glyph.LOTUS),
    CORE("Core Training", isStrength = true, metValue = 4.2f, glyph = Glyph.DUMBBELL),
    CALISTHENICS("Calisthenics", isStrength = true, metValue = 5.5f, glyph = Glyph.DUMBBELL),
    HIKING("Hiking", isOutdoorGps = true, metValue = 6.0f, glyph = Glyph.WALK),
    JUMP_ROPE("Jump Rope", metValue = 10.0f, glyph = Glyph.FLAME),
    DANCE("Dance", metValue = 5.5f, glyph = Glyph.FLAME),
    AEROBICS("Aerobics", metValue = 6.5f, glyph = Glyph.FLAME),
    BOXING("Boxing", metValue = 7.8f, glyph = Glyph.FLAME),
    MEDITATION("Meditation", metValue = 1.3f, glyph = Glyph.LOTUS),
    CUSTOM("Custom Workout", metValue = 4.8f, glyph = Glyph.DUMBBELL),
}

@Serializable
enum class WorkoutGoalType(val label: String) {
    OPEN("Open Goal"),
    TIME("Time"),
    DISTANCE("Distance"),
    CALORIES("Calories"),
}

@Serializable
enum class MuscleGroup(val label: String) {
    CHEST("Chest"),
    BACK("Back"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    GLUTES("Glutes"),
    CALVES("Calves"),
    CORE("Core"),
    FOREARMS("Forearms"),
    FULL_BODY("Full Body"),
}

@Serializable
enum class EquipmentType(val label: String) {
    BARBELL("Barbell"),
    DUMBBELL("Dumbbell"),
    CABLE("Cable"),
    MACHINE("Machine"),
    BODYWEIGHT("Bodyweight"),
    KETTLEBELL("Kettlebell"),
    BAND("Resistance Band"),
    OTHER("Other"),
}

@Serializable
enum class SetType(val label: String, val shortCode: String) {
    WARMUP("Warm-up", "W"),
    WORKING("Working", "S"),
    DROP("Drop Set", "D"),
    FAILURE("To Failure", "F"),
}

@Serializable
enum class MealType(val label: String) {
    BREAKFAST("Breakfast"),
    LUNCH("Lunch"),
    DINNER("Dinner"),
    SNACK("Snacks"),
}

@Serializable
enum class BeverageType(val label: String, val factor: Float) {
    WATER("Water", 1.0f),
    SPARKLING("Sparkling Water", 1.0f),
    TEA("Tea", 0.95f),
    COFFEE("Coffee", 0.85f),
    MILK("Milk", 0.90f),
    ELECTROLYTES("Electrolytes", 1.05f),
    JUICE("Juice", 0.80f),
}

@Serializable
enum class MoodLevel(val label: String) {
    GREAT("Energized"),
    GOOD("Steady"),
    NEUTRAL("Neutral"),
    LOW("Tired"),
    STRESSED("Stressed"),
}

@Serializable
enum class FitnessCardId(val title: String) {
    RINGS("Activity Rings"),
    STEPS_DISTANCE("Steps & Distance"),
    WEEKLY_RINGS("Weekly Rings"),
    RECENT_WORKOUTS("Recent Workouts"),
    TRAINING_LOAD("Training Load"),
    NUTRITION("Nutrition"),
    HYDRATION("Hydration"),
    SLEEP("Sleep"),
    BODY_WEIGHT("Body Weight"),
    RECOVERY("Recovery & Load"),
    TRENDS("Trends"),
    AWARDS("Awards"),
    MINDFULNESS("Mindfulness"),
}

@Serializable
data class DashboardLayoutConfig(
    val visibleOrder: List<FitnessCardId> = FitnessCardId.entries.toList(),
)

@Serializable
data class WeekdayGoalOverride(
    val isoDayOfWeek: Int, // 1=Mon..7=Sun
    val moveKcal: Int,
    val exerciseMin: Int,
    val steps: Int,
)

@Serializable
data class RingGoals(
    val moveKcal: Int = 500,
    val exerciseMin: Int = 30,
    val steps: Int = 8_000,
) {
    fun moveProgress(kcal: Float): Float = if (moveKcal > 0) (kcal / moveKcal).coerceAtLeast(0f) else 0f
    fun exerciseProgress(min: Float): Float = if (exerciseMin > 0) (min / exerciseMin).coerceAtLeast(0f) else 0f
    fun stepsProgress(actual: Int): Float = if (steps > 0) (actual.toFloat() / steps).coerceAtLeast(0f) else 0f
}
