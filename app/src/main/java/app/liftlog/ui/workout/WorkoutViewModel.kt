package app.liftlog.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftlog.data.db.WorkoutDetail
import app.liftlog.data.db.WorkoutSet
import app.liftlog.data.repository.FinishResult
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.domain.Formatters
import app.liftlog.domain.InputValidator
import app.liftlog.domain.Parsed
import app.liftlog.domain.PreviousSet
import app.liftlog.domain.WorkoutNamer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

/** Valid set values are written this long after the last keystroke (SPEC 3.4, DESIGN.md §7). */
const val SET_WRITE_DEBOUNCE_MS = 300L

data class SetRowState(
    val setId: Long,
    val number: Int,
    val weightText: String,
    val repsText: String,
    val weightError: String?,
    val repsError: String?,
    val isDone: Boolean,
    val canTick: Boolean,
    /** Same-numbered set from last time, or null ("–") (SPEC 3.6). */
    val previous: PreviousSet?,
    /** Done and heavier than every earlier set of this exercise (SPEC 5.1). */
    val isPr: Boolean,
) {
    val previousText: String? get() = previous?.let { Formatters.set(it.weightKg, it.reps) }
}

data class ExerciseBlock(
    val workoutExerciseId: Long,
    val exerciseId: Long,
    val name: String,
    val sets: List<SetRowState>,
)

sealed interface WorkoutDialog {
    data object Discard : WorkoutDialog
    data class RemoveExercise(val workoutExerciseId: Long, val name: String) : WorkoutDialog
    data class Finish(val untickedSets: Int) : WorkoutDialog
    data object NoDoneSets : WorkoutDialog
    data object Rename : WorkoutDialog
}

data class WorkoutUiState(
    val loaded: Boolean = false,
    val workoutId: Long? = null,
    val displayName: String = "",
    val customName: String? = null,
    val exercises: List<ExerciseBlock> = emptyList(),
    val dialog: WorkoutDialog? = null,
) {
    val active: Boolean get() = workoutId != null
}

/** Text the user is typing in a set row; kept here until it is valid and written to Room. */
private data class Draft(val weight: String, val reps: String)

/** Workout tab: start, log and discard the active workout (SPEC 3.1–3.6). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkoutViewModel @Inject constructor(
    private val workouts: WorkoutRepository,
    private val clock: Clock,
) : ViewModel() {
    private val dialog = MutableStateFlow<WorkoutDialog?>(null)
    private val drafts = MutableStateFlow<Map<Long, Draft>>(emptyMap())
    private val pendingWrites = mutableMapOf<Long, Job>()
    private val active = workouts.observeActiveWorkout()
    private val exerciseIds = active
        .map { detail -> detail?.exercises?.map { it.exercise.id }?.toSet().orEmpty() }
        .distinctUntilChanged()
    private val previous = exerciseIds.flatMapLatest { workouts.observePreviousSets(it) }
    private val prSetIds = exerciseIds.flatMapLatest { workouts.observePrSetIds(it) }

    val state: StateFlow<WorkoutUiState> =
        combine(active, dialog, drafts, previous, prSetIds) { detail, dialog, drafts, previous, prs ->
            detail.toUiState(dialog, drafts, previous, prs)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutUiState())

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

    private fun WorkoutDetail?.toUiState(
        dialog: WorkoutDialog?,
        drafts: Map<Long, Draft>,
        previous: Map<Long, List<PreviousSet>>,
        prSetIds: Set<Long>,
    ): WorkoutUiState {
        if (this == null) return WorkoutUiState(loaded = true)
        return WorkoutUiState(
            loaded = true,
            workoutId = workout.id,
            displayName = WorkoutNamer.displayName(workout.customName, workout.endTime, clock.zone),
            customName = workout.customName,
            exercises = exercises.map { entry ->
                ExerciseBlock(
                    workoutExerciseId = entry.workoutExercise.id,
                    exerciseId = entry.exercise.id,
                    name = entry.exercise.name,
                    sets = entry.sets.mapIndexed { index, set ->
                        set.toRowState(index + 1, drafts[set.id], previous[entry.exercise.id]?.getOrNull(index), set.id in prSetIds)
                    },
                )
            },
            dialog = dialog,
        )
    }

    private fun WorkoutSet.toRowState(number: Int, draft: Draft?, previous: PreviousSet?, isPr: Boolean): SetRowState {
        val weightText = draft?.weight ?: weightKg?.let(Formatters::weight).orEmpty()
        val repsText = draft?.reps ?: reps?.toString().orEmpty()
        val weight = InputValidator.parseWeight(weightText)
        val reps = InputValidator.parseReps(repsText)
        val canTick = weight is Parsed.Value && reps is Parsed.Value
        return SetRowState(
            setId = id,
            number = number,
            weightText = weightText,
            repsText = repsText,
            weightError = (weight as? Parsed.Error)?.message,
            repsError = (reps as? Parsed.Error)?.message,
            isDone = isDone && canTick,
            canTick = canTick,
            previous = previous,
            // The badge follows what is stored; hide it while the row shows unsaved or invalid input.
            isPr = isPr && isDone && canTick,
        )
    }

    private fun row(setId: Long): SetRowState? =
        state.value.exercises.firstNotNullOfOrNull { block -> block.sets.firstOrNull { it.setId == setId } }

    // --- Workout ---------------------------------------------------------------------------

    fun onStart() {
        viewModelScope.launch { workouts.startWorkout() }
    }

    fun onDiscardClick() {
        dialog.value = WorkoutDialog.Discard
    }

    fun onConfirmDiscard() {
        val id = state.value.workoutId
        dialog.value = null
        if (id != null) {
            viewModelScope.launch {
                cancelPendingWrites()
                workouts.deleteWorkout(id)
                drafts.value = emptyMap()
            }
        }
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

    // --- Finish and rename (SPEC 3.5) ---------------------------------------------------------

    fun onFinishClick() {
        val id = state.value.workoutId ?: return
        viewModelScope.launch {
            flushAll()
            val unticked = workouts.countUntickedSets(id)
            when {
                workouts.countDoneSets(id) == 0 -> dialog.value = WorkoutDialog.NoDoneSets
                unticked > 0 -> dialog.value = WorkoutDialog.Finish(unticked)
                else -> finish(id)
            }
        }
    }

    fun onConfirmFinish() {
        val id = state.value.workoutId ?: return
        dialog.value = null
        viewModelScope.launch { finish(id) }
    }

    private suspend fun finish(id: Long) {
        flushAll()
        if (workouts.finishWorkout(id) == FinishResult.NoDoneSets) {
            dialog.value = WorkoutDialog.NoDoneSets
        } else {
            drafts.value = emptyMap()
        }
    }

    fun onRenameClick() {
        dialog.value = WorkoutDialog.Rename
    }

    fun onRename(name: String) {
        val id = state.value.workoutId ?: return
        dialog.value = null
        viewModelScope.launch { workouts.renameWorkout(id, name) }
    }

    // --- Sets (SPEC 3.3, 3.4) ----------------------------------------------------------------

    fun onAddSet(workoutExerciseId: Long) {
        viewModelScope.launch { workouts.addSet(workoutExerciseId) }
    }

    fun onDeleteSet(setId: Long) {
        pendingWrites.remove(setId)?.cancel()
        drafts.update { it - setId }
        viewModelScope.launch { workouts.deleteSet(setId) }
    }

    fun onWeightChange(setId: Long, text: String) = edit(setId) { it.copy(weight = text) }

    fun onRepsChange(setId: Long, text: String) = edit(setId) { it.copy(reps = text) }

    private fun edit(setId: Long, change: (Draft) -> Draft) {
        val row = row(setId) ?: return
        drafts.update { it + (setId to change(it[setId] ?: Draft(row.weightText, row.repsText))) }
        pendingWrites.remove(setId)?.cancel()
        pendingWrites[setId] = viewModelScope.launch {
            delay(SET_WRITE_DEBOUNCE_MS)
            pendingWrites.remove(setId)
            write(setId)
        }
    }

    /** Writes the draft if both fields are valid or empty; invalid input is never stored. */
    private suspend fun write(setId: Long) {
        val draft = drafts.value[setId] ?: return
        val weight = InputValidator.parseWeight(draft.weight)
        val reps = InputValidator.parseReps(draft.reps)
        if (weight is Parsed.Error || reps is Parsed.Error) return
        workouts.updateSet(setId, (weight as? Parsed.Value)?.value, (reps as? Parsed.Value)?.value)
    }

    private suspend fun flush(setId: Long) {
        pendingWrites.remove(setId)?.let {
            it.cancel()
            write(setId)
        }
    }

    /** Stores all pending edits now; called before Finish (SPEC 3.4). */
    private suspend fun flushAll() {
        pendingWrites.keys.toList().forEach { flush(it) }
    }

    private fun cancelPendingWrites() {
        pendingWrites.values.forEach { it.cancel() }
        pendingWrites.clear()
    }

    /** Copies last time's weight and reps into the set (SPEC 3.6). */
    fun onPreviousClick(setId: Long) {
        val previous = row(setId)?.previous ?: return
        drafts.update { it + (setId to Draft(Formatters.weight(previous.weightKg), previous.reps.toString())) }
        pendingWrites.remove(setId)?.cancel()
        viewModelScope.launch { write(setId) }
    }

    fun onDoneChange(setId: Long, done: Boolean) {
        if (done && row(setId)?.canTick != true) return
        viewModelScope.launch {
            flush(setId)
            workouts.setDone(setId, done)
        }
    }
}
