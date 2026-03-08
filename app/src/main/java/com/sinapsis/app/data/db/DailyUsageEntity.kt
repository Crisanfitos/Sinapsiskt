package com.sinapsis.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_usage")
data class DailyUsageEntity(
    @PrimaryKey
    val date: String, // Format: YYYY-MM-DD
    val transcriptionsCount: Int = 0
)
