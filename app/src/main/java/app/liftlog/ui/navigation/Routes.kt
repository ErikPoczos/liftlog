package app.liftlog.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object WorkoutTab

@Serializable
object HistoryTab

@Serializable
object ExercisesTab

/**
 * Create (no ID) or rename an exercise. With [addToWorkout] the new exercise is also added
 * to the active workout (the picker's "New exercise" button, SPEC 3.2).
 */
@Serializable
data class ExerciseForm(val exerciseId: Long? = null, val addToWorkout: Boolean = false)

/** A finished workout from History. */
@Serializable
data class WorkoutDetail(val workoutId: Long)

/** Pick an exercise to add to the active workout. */
@Serializable
object ExercisePicker
