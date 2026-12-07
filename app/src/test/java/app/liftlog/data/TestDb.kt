package app.liftlog.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.db.SeedCallback
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** In-memory database with the same seed callback as the real one. */
fun testDatabase(): AppDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
        .addCallback(SeedCallback)
        .allowMainThreadQueries()
        .build()

/** A clock the test can move forward. */
class MutableClock(var now: Instant = Instant.parse("2026-12-14T08:00:00Z")) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = now
}
