package com.example.scentlog

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "perfume_table")
data class Perfume(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val brand: String,
    val name: String,
    val location: String,
    val imageUri: String? = null // New field for image link
)