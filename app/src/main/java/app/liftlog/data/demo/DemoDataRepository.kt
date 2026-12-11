package app.liftlog.data.demo

import app.liftlog.data.db.AppDatabase
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** Reads the bundled demo CSV (Hevy export layout, `assets/demo/hevy_workouts.csv`). */
fun interface DemoCsvSource {
    fun read(): String
}

sealed interface DemoLoadResult {
    /** [workouts] finished workouts were inserted. */
    data class Loaded(val workouts: Int) : DemoLoadResult

    /** Nothing inserted because finished workouts already exist. */
    data object HistoryNotEmpty : DemoLoadResult
}

/** "Load demo data" (SPEC 4.4): fills an empty history with sample workouts. */
@Singleton
class DemoDataRepository @Inject constructor(
    private val db: AppDatabase,
    private val clock: Clock,
    private val source: DemoCsvSource,
) {
    suspend fun loadDemoData(): DemoLoadResult = TODO("Implemented in the demo data change")
}
