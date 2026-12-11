package app.liftlog.di

import android.content.Context
import androidx.room.Room
import app.liftlog.data.db.AppDatabase
import app.liftlog.data.db.SeedCallback
import app.liftlog.data.demo.DemoCsvSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME)
            .addCallback(SeedCallback)
            .build()
}

@Module
@InstallIn(SingletonComponent::class)
object DemoModule {
    const val DEMO_CSV_ASSET = "demo/hevy_workouts.csv"

    @Provides
    fun provideDemoCsvSource(@ApplicationContext context: Context): DemoCsvSource = DemoCsvSource {
        context.assets.open(DEMO_CSV_ASSET).bufferedReader().use { it.readText() }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object TimeModule {
    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()
}
