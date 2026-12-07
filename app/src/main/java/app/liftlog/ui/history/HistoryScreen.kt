package app.liftlog.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.domain.Formatters
import app.liftlog.domain.WorkoutNamer
import app.liftlog.ui.components.EmptyState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

data class HistoryItem(
    val id: Long,
    val displayName: String,
    val date: String,
    val duration: String,
    val exerciseCount: String,
)

data class HistoryUiState(val loaded: Boolean = false, val items: List<HistoryItem> = emptyList())

/** Finished workouts, newest first (SPEC 4.1). */
@HiltViewModel
class HistoryViewModel @Inject constructor(
    workouts: WorkoutRepository,
    clock: Clock,
) : ViewModel() {
    val state: StateFlow<HistoryUiState> = workouts.observeFinishedWorkouts()
        .map { list ->
            HistoryUiState(
                loaded = true,
                items = list.map { w ->
                    val end = w.endTime ?: w.startTime
                    HistoryItem(
                        id = w.id,
                        displayName = WorkoutNamer.displayName(w.customName, w.endTime, clock.zone),
                        date = Formatters.date(w.startTime, clock.zone),
                        duration = Formatters.duration(Duration.between(w.startTime, end)),
                        exerciseCount = Formatters.exerciseCount(w.exerciseCount),
                    )
                },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onOpen: (Long) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { TopAppBar(title = { Text("History") }) }) { padding ->
        if (state.loaded && state.items.isEmpty()) {
            EmptyState("No workouts yet", Modifier.padding(padding))
        } else {
            LazyColumn(Modifier.padding(padding)) {
                items(state.items, key = { it.id }) { item ->
                    ListItem(
                        headlineContent = { Text(item.displayName) },
                        supportingContent = { Text("${item.date} · ${item.duration} · ${item.exerciseCount}") },
                        modifier = Modifier.clickable { onOpen(item.id) },
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
