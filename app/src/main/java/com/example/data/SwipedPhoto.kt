package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "swiped_photos")
data class SwipedPhoto(
    @PrimaryKey val uri: String,
    val swipeState: String, // "KEEP" or "TRASH"
    val timestamp: Long = System.currentTimeMillis(),
    val isMock: Boolean = false,
    val filePath: String? = null,
    val displayName: String = "",
    val size: String = ""
)
