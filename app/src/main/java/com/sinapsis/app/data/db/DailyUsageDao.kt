package com.sinapsis.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface DailyUsageDao {

    @Query("SELECT * FROM daily_usage WHERE date = :date")
    suspend fun getUsageByDate(date: String): DailyUsageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsage(usage: DailyUsageEntity)

    @Query("UPDATE daily_usage SET transcriptionsCount = transcriptionsCount + 1 WHERE date = :date")
    suspend fun incrementUsage(date: String)
}
