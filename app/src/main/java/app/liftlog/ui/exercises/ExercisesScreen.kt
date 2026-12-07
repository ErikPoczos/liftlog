package app.liftlog.ui.exercises

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liftlog.ui.components.ConfirmDialog
import app.liftlog.ui.components.EmptyState
import app.liftlog.ui.components.MessageDialog

/** Exercises tab (SPEC 2.1, 2.4, 5.2). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisesScreen(
    onCreate: () -> Unit,
    onEdit: (Long) -> Unit,
    viewModel: ExerciseListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Exercises") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreate) { Icon(Icons.Filled.Add, contentDescription = "New exercise") }
        },
    ) { padding ->
        if (state.loaded && state.items.isEmpty()) {
            EmptyState("No exercises yet", Modifier.padding(padding))
        } else {
            LazyColumn(Modifier.padding(padding)) {
                items(state.items, key = { it.id }) { item ->
                    ListItem(
                        headlineContent = { Text(item.name) },
                        supportingContent = item.bestText?.let { { Text(it) } },
                        trailingContent = {
                            IconButton(onClick = { viewModel.onDeleteClick(item) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete ${item.name}")
                            }
                        },
                        modifier = Modifier.clickable { onEdit(item.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }

    when (val dialog = state.dialog) {
        is ExerciseListDialog.ConfirmDelete -> ConfirmDialog(
            title = "Delete ${dialog.name}?",
            text = null,
            confirmLabel = "Delete",
            onConfirm = { viewModel.onConfirmDelete(dialog.id) },
            onDismiss = viewModel::onDismissDialog,
        )
        is ExerciseListDialog.InUse -> MessageDialog(inUseMessage(dialog.workoutCount), viewModel::onDismissDialog)
        null -> Unit
    }
}
