package app.liftlog.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftlog.data.db.WorkoutDetail
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.domain.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

const val IN_PROGRESS_NAME = "Workout in progress"

data class ExerciseBlock(
    val workoutExerciseId: Long,
    val exerciseId: Long,
    val name: String,
)

sealed interface WorkoutDialog {
    data object Discard : WorkoutDialog
    data class RemoveExercise(val workoutExerciseId: Long, val name: String) : WorkoutDialog
}

data class WorkoutUiState(
    val loaded: Boolean = false,
    val workoutId: Long? = null,
    val displayName: String = "",
    val exercises: List<ExerciseBlock> = emptyList(),
    val dialog: WorkoutDialog? = null,
) {
    val active: Boolean get() = workoutId != null
}

/** Workout tab: start, log and discard the active workout (SPEC 3.1–3.6). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkoutViewModel @Inject constructor(
    private val workouts: WorkoutRepository,
    private val clock: Clock,
) : ViewModel() {
    private val dialog = MutableStateFlow<WorkoutDialog?>(null)
    private val active = workouts.observeActiveWorkout()

    val state: StateFlow<WorkoutUiState> =
        combine(active, dialog) { detail, dialog -> detail.toUiState(dialog) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutUiState())

    /** Elapsed time since the start, updated every second (SPEC 3.1). */
    val elapsed: StateFlow<String> = active
        .map { it?.workout?.startTime }
        .distinctUntilChanged()
        .flatMapLatest { start ->
            if (start == null) {
                flowOf("")
            } else {
                flow {
                    while (true) {
                        emit(Formatters.elapsed(Duration.between(start, clock.instant())))
                        delay(1_000 - clock.millis() % 1_000)
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    private fun WorkoutDetail?.toUiState(dialog: WorkoutDialog?): WorkoutUiState {
        if (this == null) return WorkoutUiState(loaded = true)
        return WorkoutUiState(
            loaded = true,
            workoutId = workout.id,
            displayName = workout.customName ?: IN_PROGRESS_NAME,
            exercises = exercises.map { entry ->
                ExerciseBlock(
                    workoutExerciseId = entry.workoutExercise.id,
                    exerciseId = entry.exercise.id,
                    name = entry.exercise.name,
                )
            },
            dialog = dialog,
        )
    }

    fun onStart() {
        viewModelScope.launch { workouts.startWorkout() }
    }

    fun onDiscardClick() {
        dialog.value = WorkoutDialog.Discard
    }

    fun onConfirmDiscard() {
        val id = state.value.workoutId
        dialog.value = null
        if (id != null) viewModelScope.launch { workouts.deleteWorkout(id) }
    }

    fun onRemoveExerciseClick(block: ExerciseBlock) {
        dialog.value = WorkoutDialog.RemoveExercise(block.workoutExerciseId, block.name)
    }

    fun onConfirmRemoveExercise(workoutExerciseId: Long) {
        dialog.value = null
        viewModelScope.launch { workouts.removeWorkoutExercise(workoutExerciseId) }
    }

    fun onDismissDialog() {
        dialog.value = null
    }
}
