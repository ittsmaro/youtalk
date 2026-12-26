package com.youtalk.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "debriefs")
data class DebriefEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val mode: String = "",
    val topic: String = "",
    val durationSeconds: Int = 0,
    val snapshot: String = "",
    val correctionsJson: String = "[]",
    val vocabUpgradesJson: String = "[]",
    val nextPrompt: String = ""
)
