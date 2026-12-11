package app.liftlog.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.liftlog.data.demo.DemoDataRepository
import app.liftlog.data.repository.RecentPr
import app.liftlog.data.repository.RecentWorkout
import app.liftlog.data.repository.WorkoutRepository
import app.liftlog.domain.Formatters
import app.liftlog.domain.WorkoutNamer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Days counted in "N workouts in the last 7 days", today included. */
const val HOME_WEEK_DAYS = 7L

/** Days a PR stays in "Recent PRs", today included. */
const val HOME_PR_DAYS = 14L

const val HOME_MAX_PRS = 3
const val HOME_MAX_RECENT_WORKOUTS = 3

data class HomePrItem(
    val setId: Long,
    val exerciseName: String,
    /** "35 kg × 9" */
    val setText: String,
    /** "Thu 3 Dec" */
    val date: String,
) {
    /** "🏆 Incline Bench Press (Dumbbell) · 35 kg × 9 · Thu 3 Dec" */
    val text: String get() = "🏆 $exerciseName · $setText · $date"
}

data class HomeWorkoutItem(
    val id: Long,
    val displayName: String,
    /** "Mon 14 Dec 2026 · 1 h 05 min" */
    val dateAndDuration: String,
    /** Exercise names in workout order, joined with ", ". */
    val exercises: String,
)

data class HomeUiState(
    val loaded: Boolean = false,
    val hasHistory: Boolean = false,
    val heading: String = "",
    val subtitle: String = "",
    /** "3 workouts in the last 7 days"; empty without history. */
    val weekSummary: String = "",
    /** "Last workout: Upper body · yesterday · 1 h 05 min"; empty without history. */
    val lastWorkout: String = "",
    val recentPrs: List<HomePrItem> = emptyList(),
    val recentWorkouts: List<HomeWorkoutItem> = emptyList(),
    val loadingDemo: Boolean = false,
    val demoError: String? = null,
)

private data class DemoState(val loading: Boolean = false, val error: String? = null)

/** Home summary on the Workout tab when no workout is active. Everything is derived from Room. */
@HiltViewModel
class HomeViewModel @Inject constructor(
    workouts: WorkoutRepository,
    private val demoData: DemoDataRepository,
    private val clock: Clock,
) : ViewModel() {
    private val demo = MutableStateFlow(DemoState())

    val state: StateFlow<HomeUiState> = combine(
        workouts.observeFinishedWorkouts(),
        workouts.observeRecentWorkouts(HOME_MAX_RECENT_WORKOUTS),
        workouts.observeRecentPrs(startOfDayDaysAgo(HOME_PR_DAYS - 1)),
        demo,
    ) { finished, recent, prs, demoState ->
        val now = clock.instant()
        val zone = clock.zone
        val last = finished.firstOrNull()
        if (last == null) {
            HomeUiState(
                loaded = true,
                heading = "Welcome to LiftLog",
                subtitle = "Log your first workout, or load demo data to look around.",
                loadingDemo = demoState.loading,
                demoError = demoState.error,
            )
        } else {
            val lastName = WorkoutNamer.displayName(last.customName, last.endTime, zone)
            val lastDay = Formatters.relativeDay(last.startTime, now, zone)
            val firstCountedDay = now.atZone(zone).toLocalDate().minusDays(HOME_WEEK_DAYS - 1)
            val weekCount = finished.count { !it.startTime.atZone(zone).toLocalDate().isBefore(firstCountedDay) }
            HomeUiState(
                loaded = true,
                hasHistory = true,
                heading = "Welcome back",
                subtitle = "Your last workout was $lastName, $lastDay.",
                weekSummary = weekSummary(weekCount),
                lastWorkout = "Last workout: $lastName · $lastDay · " +
                    Formatters.duration(Duration.between(last.startTime, last.endTime ?: last.startTime)),
                recentPrs = prs.take(HOME_MAX_PRS).map { it.toItem() },
                recentWorkouts = recent.map { it.toItem() },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Fills an empty history with the bundled sample workouts; the list updates from Room. */
    fun onLoadDemo() {
        if (demo.value.loading) return
        demo.value = DemoState(loading = true)
        viewModelScope.launch {
            try {
                demoData.loadDemoData()
                demo.update { it.copy(loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                demo.value = DemoState(error = "Couldn't load demo data")
            }
        }
    }

    private fun startOfDayDaysAgo(days: Long): Instant =
        LocalDate.now(clock).minusDays(days).atStartOfDay(clock.zone).toInstant()

    private fun RecentPr.toItem() = HomePrItem(
        setId = setId,
        exerciseName = exerciseName,
        setText = Formatters.set(weightKg, reps),
        date = Formatters.shortDate(workoutStart, clock.zone),
    )

    private fun RecentWorkout.toItem() = HomeWorkoutItem(
        id = id,
        displayName = WorkoutNamer.displayName(customName, endTime, clock.zone),
        dateAndDuration = "${Formatters.date(startTime, clock.zone)} · " +
            Formatters.duration(Duration.between(startTime, endTime)),
        exercises = exerciseNames.joinToString(", "),
    )
}

fun weekSummary(count: Int): String =
    if (count == 1) "1 workout in the last 7 days" else "$count workouts in the last 7 days"
