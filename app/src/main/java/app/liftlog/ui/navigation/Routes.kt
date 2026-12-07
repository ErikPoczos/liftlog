package app.liftlog.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object WorkoutTab

@Serializable
object HistoryTab

@Serializable
object ExercisesTab

/** Create (no ID) or rename an exercise. */
@Serializable
data class ExerciseForm(val exerciseId: Long? = null)
