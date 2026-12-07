package app.liftlog.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * ViewModel tests run against a real in-memory Room database. Room does its work on its own
 * threads, so tests wait for the expected state with [waitFor] instead of using virtual time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val dispatcher = UnconfinedTestDispatcher()

    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)

    /** Moves virtual time forward, e.g. past the set-write debounce. */
    fun advanceTimeBy(millis: Long) = dispatcher.scheduler.advanceTimeBy(millis)

    override fun finished(description: Description) {
        scope.cancel()
        Dispatchers.resetMain()
    }

    /** Keeps a `WhileSubscribed` state flow active for the rest of the test. */
    fun <T> keepCollecting(flow: Flow<T>): Job = scope.launch { flow.collect {} }
}

fun waitFor(message: String = "condition", timeoutMs: Long = 5_000, condition: () -> Boolean) {
    val end = System.currentTimeMillis() + timeoutMs
    while (!condition()) {
        if (System.currentTimeMillis() > end) throw AssertionError("Timed out waiting for $message")
        Thread.sleep(10)
    }
}
