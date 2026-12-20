# Nothing Island — Apple Fitness-Inspired Native Fitness Module

Implemented inside the existing `dev.island` application as `:feature:fitness`, integrated into `core/model`, `core/data` (Room v3), `core/overlay`, `core/designsystem`, and `:app` under a single primary bottom navigation tab (**Fitness**).

## 1. Architecture & Module Structure

- **`core/model`**:
  - `Fitness.kt`: `WorkoutType` (21 modalities), `WorkoutGoalType`, `MuscleGroup`, `EquipmentType`, `SetType`, `MealType`, `BeverageType`, `MoodLevel`, `FitnessCardId`, `DashboardLayoutConfig`, `WeekdayGoalOverride`, `RingGoals`.
  - `Activity.kt`: `ActivityType.WORKOUT`, `PriorityClass.WORKOUT`, and 9 new `Glyph` symbols (`WALK`, `RUN`, `BIKE`, `DUMBBELL`, `FLAME`, `DROP`, `LOTUS`, `TROPHY`, `HEART_PULSE`).
  - `Widgets.kt`: Extended `WidgetCategory.FITNESS` from 3 to 15 widgets (`52` `WidgetKind`s total across all 10 launcher categories).
- **`core/data` (Room Schema v3 + `MIGRATION_2_3`)**:
  - Added 18 tables (`fitness_profile`, `hourly_steps`, `activity_daily`, `workout_sessions`, `workout_splits`, `gps_points`, `exercise_library`, `workout_routines`, `strength_sets`, `food_items`, `meal_logs`, `recipes`, `meal_plans`, `hydration_logs`, `sleep_logs`, `body_metrics`, `wellness_checkins`, `awards`) with 11 DAOs in `FitnessDaos.kt`.
- **`feature/fitness`**:
  - `design/FitnessTheme.kt` & `design/FitnessComponents.kt`: Dark (`#000000` / `#1C1C1E` / `#2C2C2E`, rings `#FF174D`, `#B8F521`, `#00D9EF`, metrics `#B69AF5`, `#30B9FF`, `#FF9F43`) + Light theme tokens, and 18 reusable components (`FitnessActivityRings`, `FitnessMetricCard`, `FitnessBarChart`, `FitnessLineChart`, `FitnessWeeklyRings`, `FitnessSectionHeader`, `FitnessWorkoutCard`, `FitnessAwardCard`, `FitnessTrendCard`, `FitnessCalendar`, `FitnessProgressIndicator`, `FitnessGoalEditor`, `FitnessEmptyState`, `FitnessPermissionState`, `FitnessBottomSheet`, `FitnessLiveTimer`, `FitnessMuscleMap`).
  - `sensors/FitnessTrackerEngine.kt`: `TYPE_STEP_COUNTER` & `TYPE_STEP_DETECTOR` capability detection, hourly bucketing, active calories & resting BMR estimation (Mifflin-St Jeor), midnight rollover/reboot handling, weekday-specific goal overrides, optional Android Health Connect (`android.health.connect` API 34+) check without fabricating unavailable biometrics.
  - `workout/WorkoutEngine.kt` & `WorkoutTrackingService.kt`: 21 workout types, countdown, pause/resume/finish/discard, active session restoration, `LocationManager` GPS tracking with accuracy filtering, auto-pause, km splits, GPX XML export, Epley 1RM estimation, progressive overload suggestions, and `location|health` foreground service.
  - `catalog/`: Offline catalogs (`ExerciseCatalog` 30+ exercises & 4 routines, `FoodCatalog` 42 Indian & international foods with micronutrients/barcodes, `AwardCatalog` 19 data-driven achievements).
  - `island/FitnessIslandProvider.kt`: Native `ActivityProvider` publishing active workout, rest/HIIT countdown, meditation/breathing timer, goal celebration, and hydration reminder activities to `IslandRuntime`.
- **`app` & `widgets`**:
  - Single `Fitness` tab in `Nav.kt` (`Routes.FITNESS`) with nested composable routes (`FitnessRoutes.*`) and zero secondary fitness bottom bars.
  - `WidgetSnapshotBuilder`, `RenderersProdFitIsland`, and `Widgets` extended for all 15 Fitness home-screen widgets including interactive `+250 ml` / `+500 ml` hydration buttons and deep links.

## 2. Screen Inventory

All screens live inside the single **Fitness** tab navigation hierarchy:
1. `FitnessRoutes.SUMMARY` (`FitnessSummaryScreen`): Date + Fitness heading, Calendar & Profile buttons, 3 animated concentric Activity Rings, Step Count / Step Distance / Active Calories / Exercise Minutes cards, Weekly Rings strip, Recent Workouts + Start Workout, Training Load / Recovery, Nutrition, Hydration, Sleep, Body Weight, Trends preview, Awards preview, Mindfulness summary, **See All Categories**, and **Edit Summary** sheet.
2. `FitnessRoutes.DETAIL` (`FitnessMetricDetailScreen`): Drill-down charts & goal breakdown for Steps, Move, Exercise, Distance, Workout Frequency, and Strength Volume.
3. `FitnessRoutes.CALENDAR` (`FitnessCalendarScreen`): Monthly ring completion calendar + daily breakdown.
4. `FitnessRoutes.WORKOUTS` (`FitnessWorkoutsHubScreen`): Category filters, 21 workout types, open/time/distance/calorie goals, routine loader, completed history.
5. `FitnessRoutes.ACTIVE_WORKOUT` (`FitnessActiveWorkoutScreen`): Live workout timer, GPS status/route trace, distance/pace/calories metrics, strength set logger (Warm-up/Working/Drop/Superset, RPE/RIR, PR badges, rest timer, exercise swap/reorder), HIIT round timer, Pause/Resume/Finish/Discard.
6. `FitnessRoutes.WORKOUT_DETAIL` (`FitnessWorkoutDetailScreen`): Post-workout summary, splits, GPS path preview, strength sets, GPX share export.
7. `FitnessRoutes.EXERCISES` (`FitnessExerciseLibraryScreen`): 30+ exercises, interactive 12-region `FitnessMuscleMap`, equipment filters, custom exercise creator, favorites, routine builder.
8. `FitnessRoutes.NUTRITION` (`FitnessNutritionScreen`): Daily macro/micronutrient targets, 7-day trend chart, Breakfast/Lunch/Dinner/Snacks tabs, offline Indian & international food search, recipe builder, barcode lookup sheet, custom food creator.
9. `FitnessRoutes.HYDRATION` (`FitnessHydrationScreen`): Effective fluid goal tracker, beverage type multipliers, quick add (`+200/+250/+500/+750 ml`), custom ml input, undo, delete, 7-day chart.
10. `FitnessRoutes.SLEEP` (`FitnessSleepScreen`): Manual bedtime/wake time & nap logging, quality rating, consistency & bedtime goal, clear source labeling (never fabricates sleep stages).
11. `FitnessRoutes.BODY` (`FitnessBodyScreen`): Weight, BMI, target weight progression, waist/chest/arm/thigh measurements, optional manual body fat/muscle mass.
12. `FitnessRoutes.RECOVERY` (`FitnessRecoveryScreen`): Training load ratio, readiness score with explicit input/non-medical disclosure, fatigue & soreness check-ins with sore-muscle map, Box Breathing / Mindful Meditation / Deep Focus live Nothing Island sessions.
13. `FitnessRoutes.TRENDS` (`FitnessTrendsScreen`): Multi-metric trend cards & metric detail navigation.
14. `FitnessRoutes.AWARDS` (`FitnessAwardsScreen`): 19 automatic metallic/etched badges calculated from persisted activity data.
15. `FitnessRoutes.CATEGORIES` (`FitnessCategoriesScreen`): Directory of all fitness modules.
16. `FitnessRoutes.PROFILE` (`FitnessProfileScreen`): Personal profile, ring goal sliders, Health Connect status check, JSON backup export/import, full fitness data clear.

## 3. Sensors & Permissions

| Permission / Sensor | Usage | Behavior When Denied / Unavailable |
|---|---|---|
| `ACTIVITY_RECOGNITION` + `TYPE_STEP_COUNTER` / `TYPE_STEP_DETECTOR` | Always-on hardware-batched (`30s` FIFO) step counting & 15-min `FitnessStepSyncWorker` + screen-wake / boot sync | In-card `FitnessPermissionState` prompt; never invents missing step history |
| `ACCESS_FINE_LOCATION` + `FOREGROUND_SERVICE_LOCATION` | Outdoor GPS distance, pace, splits & GPX export | Prompted only on Workout Hub when starting outdoor GPS workouts; indoor/strength/manual flows remain usable |
| `POST_NOTIFICATIONS` + `FOREGROUND_SERVICE_HEALTH` | Workout tracking & hydration notifications | App & Island overlay continue working locally |
| Native Android Health Connect (`healthconnect` API 34+) | Optional local sync / capability check | Reports availability cleanly; never fabricates HR, SpO2, ECG, blood pressure, or sleep stages |

## 4. Performance Measurements & Remaining Platform Limitations

- **Verified Device Memory (`dumpsys meminfo dev.island` on Nothing Phone (2a), API 37)**:
  - `TOTAL PSS: 178,766 KB`, `TOTAL RSS: 313,492 KB`, `TOTAL SWAP PSS: 346 KB`, `WebViews: 0`, `Crashed services: {}`.
- **APKs Built**:
  - Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (`73M`)
  - Release APK (unsigned): `app/build/outputs/apk/release/app-release-unsigned.apk` (`4.9M`)
- **Platform Limitations**:
  - Phone hardware does not measure heart rate, blood oxygen, ECG, blood pressure, or sleep stages without an external sensor or Health Connect data source; unavailable vitals are never fabricated.
  - Step count does not capture historical steps from before `ACTIVITY_RECOGNITION` is granted.
  - Widget Launcher pinning relies on the 10 category AppWidget providers (`Fitness` provider exposes all 15 `FITNESS_*` kinds via `WidgetConfigureActivity` and Widget Studio).
