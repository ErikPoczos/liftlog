package app.liftlog.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.db.Exercise
import app.liftlog.data.db.ExerciseWithBest
import app.liftlog.domain.InputValidator
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ExerciseSaveResult {
    data class Saved(val id: Long) : ExerciseSaveResult
    data object Required : ExerciseSaveResult
    data object Duplicate : ExerciseSaveResult
}

sealed interface ExerciseDeleteResult {
    data object Deleted : ExerciseDeleteResult
    data class InUse(val workoutCount: Int) : ExerciseDeleteResult
}

/** Exercise operations from DESIGN.md §5. */
@Singleton
class ExerciseRepository @Inject constructor(private val db: AppDatabase) {
    private val dao = db.exerciseDao()

    fun observeExercisesWithBest(): Flow<List<ExerciseWithBest>> = dao.observeWithBest()

    suspend fun getExercise(id: Long): Exercise? = dao.getById(id)

    /** Number of workouts (finished or active) that contain the exercise (SPEC 2.4). */
    suspend fun countWorkoutsUsing(id: Long): Int = dao.countWorkoutsUsing(id)

    suspend fun createExercise(rawName: String): ExerciseSaveResult {
        val name = InputValidator.normalizeName(rawName) ?: return ExerciseSaveResult.Required
        return try {
            db.withTransaction {
                if (dao.findByName(name) != null) {
                    ExerciseSaveResult.Duplicate
                } else {
                    ExerciseSaveResult.Saved(dao.insert(Exercise(name = name)))
                }
            }
        } catch (e: SQLiteConstraintException) {
            ExerciseSaveResult.Duplicate
        }
    }

    suspend fun renameExercise(id: Long, rawName: String): ExerciseSaveResult {
        val name = InputValidator.normalizeName(rawName) ?: return ExerciseSaveResult.Required
        return try {
            db.withTransaction {
                val existing = dao.findByName(name)
                if (existing != null && existing.id != id) {
                    ExerciseSaveResult.Duplicate
                } else {
                    dao.update(Exercise(id = id, name = name))
                    ExerciseSaveResult.Saved(id)
                }
            }
        } catch (e: SQLiteConstraintException) {
            ExerciseSaveResult.Duplicate
        }
    }

    suspend fun deleteExercise(id: Long): ExerciseDeleteResult = db.withTransaction {
        val used = dao.countWorkoutsUsing(id)
        if (used > 0) {
            ExerciseDeleteResult.InUse(used)
        } else {
            dao.deleteById(id)
            ExerciseDeleteResult.Deleted
        }
    }
}
