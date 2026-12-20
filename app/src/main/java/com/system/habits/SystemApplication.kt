package com.system.habits

import android.app.Application
import androidx.room.Room
import com.system.habits.data.AppDatabase
import com.system.habits.data.HabitRepository
import com.system.habits.data.PrefsRepository

class SystemApplication : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var repository: HabitRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "system.db"
        ).addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3).build()
        repository = HabitRepository(database, PrefsRepository(applicationContext))
    }
}
