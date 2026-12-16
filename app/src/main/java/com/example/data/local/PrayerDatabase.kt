package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.domain.model.DailyPrayerTimes
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "daily_prayer_times")
data class DailyPrayerEntity(
    @PrimaryKey val dateIso: String,
    val timeZoneId: String,
    val fajrMillis: Long,
    val sunriseMillis: Long,
    val dhuhrMillis: Long,
    val asrMillis: Long,
    val maghribMillis: Long,
    val ishaMillis: Long,
    val source: String,
    val cachedAtMillis: Long,
) {
    fun toDomain(): DailyPrayerTimes = DailyPrayerTimes(
        dateIso = dateIso,
        timeZoneId = timeZoneId,
        fajrMillis = fajrMillis,
        sunriseMillis = sunriseMillis,
        dhuhrMillis = dhuhrMillis,
        asrMillis = asrMillis,
        maghribMillis = maghribMillis,
        ishaMillis = ishaMillis,
        source = source,
    )

    companion object {
        fun fromDomain(domain: DailyPrayerTimes, cachedAtMillis: Long = System.currentTimeMillis()): DailyPrayerEntity =
            DailyPrayerEntity(
                dateIso = domain.dateIso,
                timeZoneId = domain.timeZoneId,
                fajrMillis = domain.fajrMillis,
                sunriseMillis = domain.sunriseMillis,
                dhuhrMillis = domain.dhuhrMillis,
                asrMillis = domain.asrMillis,
                maghribMillis = domain.maghribMillis,
                ishaMillis = domain.ishaMillis,
                source = domain.source,
                cachedAtMillis = cachedAtMillis,
            )
    }
}

@Entity(tableName = "schedule_logs")
data class ScheduleLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMillis: Long,
    val category: String,
    val message: String,
    val isWarning: Boolean = false,
)

@Dao
interface PrayerDao {
    @Query("SELECT * FROM daily_prayer_times WHERE dateIso >= :fromDateIso ORDER BY dateIso ASC")
    fun observeUpcomingDays(fromDateIso: String): Flow<List<DailyPrayerEntity>>

    @Query("SELECT * FROM daily_prayer_times WHERE dateIso >= :fromDateIso ORDER BY dateIso ASC LIMIT :limit")
    suspend fun getUpcomingDays(fromDateIso: String, limit: Int = 40): List<DailyPrayerEntity>

    @Query("SELECT COUNT(*) FROM daily_prayer_times WHERE dateIso >= :fromDateIso")
    fun observeCachedDaysCount(fromDateIso: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<DailyPrayerEntity>)

    @Query("DELETE FROM daily_prayer_times WHERE dateIso < :olderThanIso")
    suspend fun deleteOlderThan(olderThanIso: String)

    @Query("DELETE FROM daily_prayer_times")
    suspend fun clearPrayerTimes()

    @Insert
    suspend fun insertLog(log: ScheduleLogEntity)

    @Query("SELECT * FROM schedule_logs ORDER BY timestampMillis DESC LIMIT 30")
    fun observeRecentLogs(): Flow<List<ScheduleLogEntity>>

    @Query("DELETE FROM schedule_logs WHERE id NOT IN (SELECT id FROM schedule_logs ORDER BY timestampMillis DESC LIMIT 60)")
    suspend fun trimOldLogs()
}

@Database(
    entities = [DailyPrayerEntity::class, ScheduleLogEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class PrayerDatabase : RoomDatabase() {
    abstract fun prayerDao(): PrayerDao

    companion object {
        @Volatile
        private var INSTANCE: PrayerDatabase? = null

        fun getInstance(context: Context): PrayerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PrayerDatabase::class.java,
                    "khushoo_prayer_db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
