package com.example.shoetracker.data.model

import com.google.gson.annotations.SerializedName

data class ShoeRecord(
    @SerializedName("shoe_id") val shoeId: String,
    @SerializedName("name") val name: String,
    @SerializedName("total_steps") var totalSteps: Long,
    @SerializedName("total_distance") var totalDistance: Double = 0.0,
    @SerializedName("last_sync_timestamp") var lastSyncTimestamp: Long,
    @SerializedName("is_active") var isActive: Boolean = false,
    @SerializedName("step_goal") var stepGoal: Long = 10000L,
    @SerializedName("category") var category: String? = null
) {
    fun effectiveCategory(): String =
        category?.trim()?.takeIf { it.isNotBlank() } ?: DEFAULT_CATEGORY

    companion object {
        const val DEFAULT_CATEGORY = "General"
    }
}

object ShoeSorter {
    const val SORT_MANUAL = "manual"
    const val SORT_NAME_ASC = "name_asc"
    const val SORT_STEPS_DESC = "steps_desc"
    const val SORT_DISTANCE_DESC = "distance_desc"
    const val SORT_WEAR_DESC = "wear_desc"
    const val SORT_RECENT = "recent"

    fun sortLabel(sortOrder: String): String = when (sortOrder) {
        SORT_NAME_ASC -> "Name A–Z"
        SORT_STEPS_DESC -> "Most Steps"
        SORT_DISTANCE_DESC -> "Most Distance"
        SORT_WEAR_DESC -> "Most Worn %"
        SORT_RECENT -> "Recently Used"
        else -> "Manual"
    }

    fun filterAndSort(
        shoes: List<ShoeRecord>,
        categoryFilter: String?,
        sortOrder: String
    ): List<ShoeRecord> {
        val filtered = if (categoryFilter.isNullOrBlank()) {
            shoes
        } else {
            shoes.filter { it.effectiveCategory().equals(categoryFilter, ignoreCase = true) }
        }
        return when (sortOrder) {
            SORT_NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
            SORT_STEPS_DESC -> filtered.sortedByDescending { it.totalSteps }
            SORT_DISTANCE_DESC -> filtered.sortedByDescending { it.totalDistance }
            SORT_WEAR_DESC -> filtered.sortedByDescending { shoe ->
                if (shoe.stepGoal > 0L) shoe.totalSteps.toDouble() / shoe.stepGoal.toDouble() else 0.0
            }
            SORT_RECENT -> filtered.sortedByDescending { it.lastSyncTimestamp }
            else -> filtered
        }
    }
}
