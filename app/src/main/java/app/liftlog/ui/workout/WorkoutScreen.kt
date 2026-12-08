package app.liftlog.ui.workout

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftlog.ui.components.ConfirmDialog
import app.liftlog.domain.IN_PROGRESS_NAME
import app.liftlog.ui.components.EmptyState
import app.liftlog.ui.components.MessageDialog
import app.liftlog.ui.components.RenameDialog
import app.liftlog.ui.components.SetHeader
import app.liftlog.ui.components.SetRow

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
                    Column(
                        Modifier.clickable(onClickLabel = "Rename workout", onClick = viewModel::onRenameClick),
                    ) {
                        Text(state.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(elapsed, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                actions = {
                    Button(onClick = viewModel::onFinishClick, modifier = Modifier.padding(end = 8.dp)) {
                        Text("Finish")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.exercises, key = { it.workoutExerciseId }) { block ->
                ExerciseCard(block, viewModel)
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
        is WorkoutDialog.Finish -> ConfirmDialog(
            title = finishQuestion(dialog.untickedSets),
            text = "Exercises left with no sets are removed too.",
            confirmLabel = "Remove & finish",
            onConfirm = viewModel::onConfirmFinish,
            onDismiss = viewModel::onDismissDialog,
        )
        WorkoutDialog.NoDoneSets -> MessageDialog(
            text = "Log at least one set or discard the workout",
            onDismiss = viewModel::onDismissDialog,
        )
        WorkoutDialog.Rename -> RenameDialog(
            currentCustomName = state.customName,
            automaticName = IN_PROGRESS_NAME,
            onSave = viewModel::onRename,
            onDismiss = viewModel::onDismissDialog,
        )
        null -> Unit
    }
}

fun finishQuestion(untickedSets: Int): String {
    val sets = if (untickedSets == 1) "set" else "sets"
    return "Remove $untickedSets unticked $sets and finish?"
}

@Composable
private fun ExerciseCard(block: ExerciseBlock, viewModel: WorkoutViewModel) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = block.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { viewModel.onRemoveExerciseClick(block) }) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove ${block.name}")
                }
            }
            Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SetHeader()
                block.sets.forEach { set ->
                    key(set.setId) {
                        SetRow(
                            number = set.number,
                            weightText = set.weightText,
                            repsText = set.repsText,
                            weightError = set.weightError,
                            repsError = set.repsError,
                            isDone = set.isDone,
                            canTick = set.canTick,
                            previous = set.previousText,
                            isPr = set.isPr,
                            onWeightChange = { viewModel.onWeightChange(set.setId, it) },
                            onRepsChange = { viewModel.onRepsChange(set.setId, it) },
                            onDoneChange = { viewModel.onDoneChange(set.setId, it) },
                            onPreviousClick = { viewModel.onPreviousClick(set.setId) },
                            onDelete = { viewModel.onDeleteSet(set.setId) },
                        )
                    }
                }
                TextButton(onClick = { viewModel.onAddSet(block.workoutExerciseId) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("Add set", Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}
