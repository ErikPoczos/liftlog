package app.liftlog.ui.exercises

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftlog.data.repository.ExerciseDeleteResult
import app.liftlog.data.repository.ExerciseRepository
import app.liftlog.domain.Formatters
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExerciseItem(val id: Long, val name: String, val bestText: String?)

sealed interface ExerciseListDialog {
    data class ConfirmDelete(val id: Long, val name: String) : ExerciseListDialog
    data class InUse(val workoutCount: Int) : ExerciseListDialog
}

data class ExerciseListUiState(
    val loaded: Boolean = false,
    val items: List<ExerciseItem> = emptyList(),
    val dialog: ExerciseListDialog? = null,
)

/** Exercise list (SPEC 2.1, 2.4). */
@HiltViewModel
class ExerciseListViewModel @Inject constructor(
    private val exercises: ExerciseRepository,
) : ViewModel() {
    private val dialog = MutableStateFlow<ExerciseListDialog?>(null)

    val state: StateFlow<ExerciseListUiState> =
        combine(exercises.observeExercisesWithBest(), dialog) { list, dialog ->
            ExerciseListUiState(
                loaded = true,
                items = list.map { ExerciseItem(it.id, it.name, bestText = it.bestWeightKg?.let(::bestText)) },
                dialog = dialog,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseListUiState())

    fun onDeleteClick(item: ExerciseItem) {
        viewModelScope.launch {
            val used = exercises.countWorkoutsUsing(item.id)
            dialog.value = if (used > 0) {
                ExerciseListDialog.InUse(used)
            } else {
                ExerciseListDialog.ConfirmDelete(item.id, item.name)
            }
        }
    }

    fun onConfirmDelete(id: Long) {
        viewModelScope.launch {
            val result = exercises.deleteExercise(id)
            dialog.value = (result as? ExerciseDeleteResult.InUse)?.let { ExerciseListDialog.InUse(it.workoutCount) }
        }
    }

    fun onDismissDialog() {
        dialog.value = null
    }
}

/** "Best: 82.5 kg" (SPEC 5.2). */
fun bestText(kg: Double): String = "Best: ${Formatters.weight(kg)} kg"

fun inUseMessage(workoutCount: Int): String {
    val workouts = if (workoutCount == 1) "workout" else "workouts"
    return "Used in $workoutCount $workouts – can't be deleted"
}
