package app.liftlog.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftlog.ui.components.ConfirmDialog
import app.liftlog.ui.components.EmptyState

/** Workout tab (SPEC 3.1–3.6). */
@Composable
fun WorkoutScreen(
    onAddExercise: () -> Unit,
    viewModel: WorkoutViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when {
        !state.loaded -> Unit
        !state.active -> StartWorkout(onStart = viewModel::onStart)
        else -> ActiveWorkout(state, viewModel, onAddExercise)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartWorkout(onStart: () -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text("Workout") }) }) { padding ->
        EmptyState("No active workout", Modifier.padding(padding)) {
            Button(onClick = onStart) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text("Start workout", Modifier.padding(start = 8.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveWorkout(state: WorkoutUiState, viewModel: WorkoutViewModel, onAddExercise: () -> Unit) {
    val elapsed by viewModel.elapsed.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.displayName)
                        Text(elapsed, style = MaterialTheme.typography.bodyMedium)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.exercises, key = { it.workoutExerciseId }) { block ->
                ExerciseCard(block, onRemove = { viewModel.onRemoveExerciseClick(block) })
            }
            item {
                Button(onClick = onAddExercise, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Add exercise", Modifier.padding(start = 8.dp))
                }
            }
            item {
                OutlinedButton(
                    onClick = viewModel::onDiscardClick,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Discard workout") }
            }
        }
    }

    when (val dialog = state.dialog) {
        WorkoutDialog.Discard -> ConfirmDialog(
            title = "Discard workout?",
            text = "Everything in this workout will be deleted.",
            confirmLabel = "Discard",
            onConfirm = viewModel::onConfirmDiscard,
            onDismiss = viewModel::onDismissDialog,
        )
        is WorkoutDialog.RemoveExercise -> ConfirmDialog(
            title = "Remove ${dialog.name}?",
            text = "Its sets will be deleted too.",
            confirmLabel = "Remove",
            onConfirm = { viewModel.onConfirmRemoveExercise(dialog.workoutExerciseId) },
            onDismiss = viewModel::onDismissDialog,
        )
        null -> Unit
    }
}

@Composable
private fun ExerciseCard(block: ExerciseBlock, onRemove: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = block.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onRemove) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove ${block.name}")
                }
            }
        }
    }
}
