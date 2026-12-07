package app.liftlog.ui.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.liftlog.data.repository.ExerciseRepository
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.ui.components.EmptyState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PickerUiState(
    val loaded: Boolean = false,
    val items: List<ExerciseItem> = emptyList(),
    /** True once the picked exercise was added; the screen then closes. */
    val done: Boolean = false,
)

/** Exercise list in pick mode (SPEC 3.2). Adds the picked exercise to the active workout. */
@HiltViewModel
class ExercisePickerViewModel @Inject constructor(
    exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
) : ViewModel() {
    private val done = MutableStateFlow(false)

    val state: StateFlow<PickerUiState> =
        combine(exercises.observeExercisesWithBest(), done) { list, done ->
            PickerUiState(loaded = true, items = list.map { ExerciseItem(it.id, it.name, bestText = null) }, done = done)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PickerUiState())

    fun onPick(exerciseId: Long) {
        if (done.value) return
        viewModelScope.launch {
            workouts.addExerciseToActiveWorkout(exerciseId)
            done.value = true
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerScreen(
    onBack: () -> Unit,
    onNewExercise: () -> Unit,
    viewModel: ExercisePickerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add exercise") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        val newExercise = @Composable {
            OutlinedButton(onClick = onNewExercise, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text("New exercise", Modifier.padding(start = 8.dp))
            }
        }
        if (state.loaded && state.items.isEmpty()) {
            EmptyState("No exercises yet", Modifier.padding(padding)) { newExercise() }
        } else {
            Column(Modifier.padding(padding)) {
                Column(Modifier.padding(16.dp)) { newExercise() }
                LazyColumn {
                    items(state.items, key = { it.id }) { item ->
                        ListItem(
                            headlineContent = { Text(item.name) },
                            modifier = Modifier.clickable { viewModel.onPick(item.id) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
