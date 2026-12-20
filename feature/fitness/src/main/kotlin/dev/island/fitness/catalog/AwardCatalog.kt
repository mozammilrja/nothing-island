package dev.island.fitness.catalog

import dev.island.data.ActivityDailyEntity
import dev.island.data.AwardEntity
import dev.island.data.DailyStepsEntity
import dev.island.data.HydrationLogEntity
import dev.island.data.StrengthSetLogEntity
import dev.island.data.WellnessCheckInEntity
import dev.island.data.WorkoutSessionEntity
import dev.island.model.WorkoutType

object AwardCatalog {
    data class Definition(
        val id: String,
        val title: String,
        val description: String,
        val category: String,
        val target: Float,
    )

    val definitions: List<Definition> = listOf(
        Definition("first_workout", "First Workout", "Complete your first recorded workout session.", "Workouts", 1f),
        Definition("steps_5k", "First 5,000 Steps", "Reach 5,000 steps in a single day.", "Steps", 5_000f),
        Definition("steps_10k", "First 10,000 Steps", "Reach 10,000 steps in a single day.", "Steps", 10_000f),
        Definition("first_5k_run", "First 5K Run", "Log an outdoor or indoor run of at least 5 km.", "Workouts", 5_000f),
        Definition("first_cycle", "First Cycling Ride", "Complete an outdoor or indoor cycling workout.", "Workouts", 1f),
        Definition("move_goal", "Move Goal Closed", "Reach 100% of your daily Move calorie goal.", "Rings", 1f),
        Definition("exercise_goal", "Exercise Goal Closed", "Reach 100% of your daily Exercise minutes goal.", "Rings", 1f),
        Definition("all_rings", "All Rings Closed", "Close Move, Exercise and Steps rings on the same day.", "Rings", 1f),
        Definition("perfect_week", "Perfect Week", "Close all 3 rings for 7 consecutive days.", "Streaks", 7f),
        Definition("perfect_month", "Perfect Month", "Close all 3 rings for 30 consecutive days.", "Streaks", 30f),
        Definition("streak_7", "7-Day Streak", "Hit your step or move goal 7 days in a row.", "Streaks", 7f),
        Definition("streak_30", "30-Day Streak", "Hit your step or move goal 30 days in a row.", "Streaks", 30f),
        Definition("streak_100", "100-Day Streak", "Maintain a 100-day active streak.", "Streaks", 100f),
        Definition("personal_best", "Personal Best", "Set a new strength PR or highest single-day step total.", "Milestones", 1f),
        Definition("longest_walk", "Long Distance Walker", "Record a walking workout of at least 4 km.", "Distance", 4_000f),
        Definition("longest_run", "10K Runner", "Record a running workout of at least 10 km.", "Distance", 10_000f),
        Definition("strength_10", "Strength Builder", "Complete 10 strength or calisthenics sessions.", "Strength", 10f),
        Definition("hydration_7", "Hydration Champion", "Meet your daily water target on 7 days.", "Wellness", 7f),
        Definition("mindful_10", "Mindful Presence", "Log 10 meditation or breathing sessions.", "Wellness", 10f),
    )

    fun evaluate(
        existing: Map<String, AwardEntity>,
        steps: List<DailyStepsEntity>,
        daily: List<ActivityDailyEntity>,
        workouts: List<WorkoutSessionEntity>,
        sets: List<StrengthSetLogEntity>,
        hydration: List<HydrationLogEntity>,
        waterGoalMl: Int,
        wellness: List<WellnessCheckInEntity>,
        nowMs: Long,
    ): List<AwardEntity> {
        val completedWorkouts = workouts.filter { it.status == "COMPLETED" }
        val maxSteps = steps.maxOfOrNull { it.steps } ?: 0
        val maxRunDist = completedWorkouts.filter {
            it.type == WorkoutType.OUTDOOR_RUN.name || it.type == WorkoutType.INDOOR_RUN.name
        }.maxOfOrNull { it.distanceMeters } ?: 0f
        val maxWalkDist = completedWorkouts.filter {
            it.type == WorkoutType.OUTDOOR_WALK.name || it.type == WorkoutType.INDOOR_WALK.name || it.type == WorkoutType.HIKING.name
        }.maxOfOrNull { it.distanceMeters } ?: 0f
        val cycleCount = completedWorkouts.count {
            it.type == WorkoutType.OUTDOOR_CYCLE.name || it.type == WorkoutType.INDOOR_CYCLE.name
        }
        val strengthCount = completedWorkouts.count {
            it.type == WorkoutType.STRENGTH.name || it.type == WorkoutType.FUNCTIONAL.name || it.type == WorkoutType.CALISTHENICS.name
        }
        val prCount = sets.count { it.isPr && it.completed }
        val stepsMap = steps.associateBy { it.epochDay }
        val moveClosedDays = daily.count { it.moveGoalKcal > 0 && it.moveKcal >= it.moveGoalKcal }
        val exClosedDays = daily.count { it.exerciseGoalMin > 0 && it.exerciseMinutes >= it.exerciseGoalMin }
        val allClosedDays = daily.filter { d ->
            val st = stepsMap[d.epochDay]?.steps ?: 0
            d.moveKcal >= d.moveGoalKcal && d.exerciseMinutes >= d.exerciseGoalMin && st >= d.stepsGoal
        }.map { it.epochDay }.sorted()

        val maxAllClosedStreak = longestConsecutive(allClosedDays)
        val activeDays = daily.filter { d ->
            val st = stepsMap[d.epochDay]?.steps ?: 0
            st >= d.stepsGoal || d.moveKcal >= d.moveGoalKcal
        }.map { it.epochDay }.sorted()
        val maxStreak = longestConsecutive(activeDays)

        val hydrationDays = hydration.groupBy { it.epochDay }
            .count { (_, logs) -> logs.sumOf { it.effectiveMl } >= waterGoalMl.coerceAtLeast(500) }
        val mindfulSessions = wellness.count { it.kind == "MINDFULNESS" }

        return definitions.map { def ->
            val prog = when (def.id) {
                "first_workout" -> completedWorkouts.size.toFloat()
                "steps_5k", "steps_10k" -> maxSteps.toFloat()
                "first_5k_run", "longest_run" -> maxRunDist
                "first_cycle" -> cycleCount.toFloat()
                "move_goal" -> moveClosedDays.toFloat()
                "exercise_goal" -> exClosedDays.toFloat()
                "all_rings" -> allClosedDays.size.toFloat()
                "perfect_week", "perfect_month" -> maxAllClosedStreak.toFloat()
                "streak_7", "streak_30", "streak_100" -> maxStreak.toFloat()
                "personal_best" -> if (prCount > 0 || maxSteps >= 5_000) 1f else 0f
                "longest_walk" -> maxWalkDist
                "strength_10" -> strengthCount.toFloat()
                "hydration_7" -> hydrationDays.toFloat()
                "mindful_10" -> mindfulSessions.toFloat()
                else -> 0f
            }
            val prev = existing[def.id]
            val unlocked = prev?.unlockedAtWallMs ?: if (prog >= def.target) nowMs else null
            AwardEntity(
                id = def.id,
                title = def.title,
                description = def.description,
                category = def.category,
                unlockedAtWallMs = unlocked,
                progressValue = prog.coerceAtMost(def.target),
                targetValue = def.target,
            )
        }
    }

    internal fun longestConsecutive(sortedDays: List<Long>): Int {
        if (sortedDays.isEmpty()) return 0
        var best = 1
        var cur = 1
        for (i in 1 until sortedDays.size) {
            if (sortedDays[i] == sortedDays[i - 1] + 1L) {
                cur++
                if (cur > best) best = cur
            } else if (sortedDays[i] > sortedDays[i - 1] + 1L) {
                cur = 1
            }
        }
        return best
    }
}
