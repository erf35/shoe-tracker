package com.example.shoetracker.data.model

import com.google.gson.annotations.SerializedName

data class ShoeRecord(
    @SerializedName("shoe_id") val shoeId: String,
    @SerializedName("name") val name: String,
    @SerializedName("total_steps") var totalSteps: Long,
    @SerializedName("total_distance") var totalDistance: Double = 0.0,
    @SerializedName("last_sync_timestamp") var lastSyncTimestamp: Long,
    @SerializedName("is_active") var isActive: Boolean = false,
    @SerializedName("step_goal") var stepGoal: Long = 10000L
)
