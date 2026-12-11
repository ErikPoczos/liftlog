package app.liftlog.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.toRoute
import app.liftlog.ui.exercises.ExerciseFormScreen
import app.liftlog.ui.exercises.ExercisePickerScreen
import app.liftlog.ui.exercises.ExercisesScreen
import app.liftlog.ui.navigation.ExerciseForm
import app.liftlog.ui.navigation.ExercisePicker
import app.liftlog.ui.navigation.ExercisesTab
import app.liftlog.ui.navigation.HistoryTab
import app.liftlog.ui.navigation.WorkoutDetail
import app.liftlog.ui.navigation.WorkoutTab
import app.liftlog.ui.history.HistoryScreen
import app.liftlog.ui.history.WorkoutDetailScreen
import app.liftlog.ui.workout.WorkoutScreen
import kotlin.reflect.KClass

private data class Tab(val route: Any, val routeClass: KClass<*>, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(WorkoutTab, WorkoutTab::class, "Workout", Icons.Filled.PlayArrow),
    Tab(HistoryTab, HistoryTab::class, "History", Icons.AutoMirrored.Filled.List),
    Tab(ExercisesTab, ExercisesTab::class, "Exercises", Icons.Filled.Edit),
)

/** Root scaffold: bottom bar with the 3 tabs and the navigation graph (DESIGN.md §6). */
@Composable
fun LiftLogApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val onTab = tabs.any { tab -> destination?.hasRoute(tab.routeClass) == true }

    Scaffold(
        // Screens draw their own top bars; only the bottom bar's height is passed down.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (onTab || destination == null) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = destination?.hasRoute(tab.routeClass) == true,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = WorkoutTab,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable<WorkoutTab> {
                WorkoutScreen(
                    onAddExercise = { navController.navigate(ExercisePicker) },
                    onOpenWorkout = { id -> navController.navigate(WorkoutDetail(id)) },
                )
            }
            composable<ExercisePicker> {
                ExercisePickerScreen(
                    onBack = { navController.popBackStack() },
                    onNewExercise = { navController.navigate(ExerciseForm(addToWorkout = true)) },
                )
            }
            composable<HistoryTab> {
                HistoryScreen(onOpen = { id -> navController.navigate(WorkoutDetail(id)) })
            }
            composable<WorkoutDetail> {
                // dropUnlessResumed: the back arrow and the "workout deleted" close can't pop twice.
                WorkoutDetailScreen(onBack = dropUnlessResumed { navController.popBackStack() })
            }
            composable<ExercisesTab> {
                ExercisesScreen(
                    onCreate = { navController.navigate(ExerciseForm()) },
                    onEdit = { id -> navController.navigate(ExerciseForm(exerciseId = id)) },
                )
            }
            composable<ExerciseForm> { entry ->
                val route = entry.toRoute<ExerciseForm>()
                ExerciseFormScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = {
                        // From the picker, the new exercise is already in the workout: go back to it.
                        if (route.addToWorkout) {
                            navController.popBackStack<WorkoutTab>(inclusive = false)
                        } else {
                            navController.popBackStack()
                        }
                    },
                )
            }
        }
    }
}
