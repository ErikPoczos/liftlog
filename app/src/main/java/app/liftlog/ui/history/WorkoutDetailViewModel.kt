package app.liftlog.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.liftlog.data.db.WorkoutDetail
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.domain.Formatters
import app.liftlog.domain.IN_PROGRESS_NAME
import app.liftlog.domain.WorkoutNamer
import app.liftlog.ui.navigation.WorkoutDetail as WorkoutDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

data class DetailSet(val setId: Long, val number: Int, val text: String, val isPr: Boolean)

data class DetailExercise(val workoutExerciseId: Long, val name: String, val sets: List<DetailSet>)

enum class DetailDialog { Delete, Rename }

data class WorkoutDetailUiState(
    val loaded: Boolean = false,
    /** True when the workout no longer exists (e.g. just deleted); the screen then closes. */
    val gone: Boolean = false,
    val displayName: String = "",
    val customName: String? = null,
    val automaticName: String = "",
    val date: String = "",
    val timeRange: String = "",
    val duration: String = "",
    val exercises: List<DetailExercise> = emptyList(),
    val dialog: DetailDialog? = null,
)

/** A past workout: view, rename, delete (SPEC 4.2, 4.3). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkoutDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val workouts: WorkoutRepository,
    private val clock: Clock,
) : ViewModel() {
    private val workoutId = savedStateHandle.toRoute<WorkoutDetailRoute>().workoutId
    private val dialog = MutableStateFlow<DetailDialog?>(null)

    private val workout = workouts.observeWorkout(workoutId)
    private val prSetIds = workout
        .map { detail -> detail?.exercises?.map { it.exercise.id }?.toSet().orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { workouts.observePrSetIds(it) }

    val state: StateFlow<WorkoutDetailUiState> =
        combine(workout, dialog, prSetIds) { detail, dialog, prs -> detail.toUiState(dialog, prs) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutDetailUiState())

    private fun WorkoutDetail?.toUiState(dialog: DetailDialog?, prSetIds: Set<Long>): WorkoutDetailUiState {
        if (this == null) return WorkoutDetailUiState(loaded = true, gone = true)
        val zone = clock.zone
        val end = workout.endTime ?: workout.startTime
        return WorkoutDetailUiState(
            loaded = true,
            displayName = WorkoutNamer.displayName(workout.customName, workout.endTime, zone),
            customName = workout.customName,
            automaticName = WorkoutNamer.autoName(workout.endTime, zone) ?: IN_PROGRESS_NAME,
            date = Formatters.date(workout.startTime, zone),
            timeRange = Formatters.timeRange(workout.startTime, end, zone),
            duration = Formatters.duration(Duration.between(workout.startTime, end)),
            exercises = exercises.map { entry ->
                DetailExercise(
                    workoutExerciseId = entry.workoutExercise.id,
                    name = entry.exercise.name,
                    sets = entry.sets.mapIndexed { index, set ->
                        DetailSet(
                            setId = set.id,
                            number = index + 1,
                            text = if (set.weightKg != null && set.reps != null) Formatters.set(set.weightKg, set.reps) else "–",
                            isPr = set.id in prSetIds,
                        )
                    },
                )
            },
            dialog = dialog,
        )
    }

    fun onDeleteClick() {
        dialog.value = DetailDialog.Delete
    }

    fun onConfirmDelete() {
        dialog.value = null
        viewModelScope.launch { workouts.deleteWorkout(workoutId) }
    }

    fun onRenameClick() {
        dialog.value = DetailDialog.Rename
    }

    fun onRename(name: String) {
        dialog.value = null
        viewModelScope.launch { workouts.renameWorkout(workoutId, name) }
    }

    fun onDismissDialog() {
        dialog.value = null
    }
}
