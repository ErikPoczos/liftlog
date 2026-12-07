package app.liftlog.ui.exercises

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.liftlog.data.repository.ExerciseRepository
import app.liftlog.data.repository.ExerciseSaveResult
import app.liftlog.ui.navigation.ExerciseForm
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class NameError(val message: String) {
    Required("Name is required"),
    Duplicate("Exercise already exists"),
}

data class ExerciseFormUiState(
    val isEdit: Boolean,
    val name: String = "",
    val error: NameError? = null,
    /** Set once saving succeeded; the screen then closes. */
    val savedId: Long? = null,
)

/** Create or rename an exercise (SPEC 2.2, 2.3). */
@HiltViewModel
class ExerciseFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val exercises: ExerciseRepository,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<ExerciseForm>()

    private val _state = MutableStateFlow(ExerciseFormUiState(isEdit = route.exerciseId != null))
    val state: StateFlow<ExerciseFormUiState> = _state.asStateFlow()

    init {
        route.exerciseId?.let { id ->
            viewModelScope.launch {
                val exercise = exercises.getExercise(id) ?: return@launch
                _state.update { it.copy(name = exercise.name) }
            }
        }
    }

    fun onNameChange(name: String) {
        _state.update { it.copy(name = name, error = null) }
    }

    fun onSave() {
        viewModelScope.launch {
            val name = _state.value.name
            val result = route.exerciseId?.let { exercises.renameExercise(it, name) } ?: exercises.createExercise(name)
            _state.update {
                when (result) {
                    is ExerciseSaveResult.Saved -> it.copy(savedId = result.id)
                    ExerciseSaveResult.Required -> it.copy(error = NameError.Required)
                    ExerciseSaveResult.Duplicate -> it.copy(error = NameError.Duplicate)
                }
            }
        }
    }
}
