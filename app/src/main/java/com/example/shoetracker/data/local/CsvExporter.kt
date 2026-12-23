package com.example.shoetracker.data.local

import com.example.shoetracker.data.model.ShoeRecord

object CsvExporter {
    fun buildShoesCsv(shoes: List<ShoeRecord>, settingsManager: SettingsManager): String {
        val unitLabel = settingsManager.distanceUnitLabel()
        val sb = StringBuilder(
            "Shoe ID,Name,Category,Total Steps,Total Distance ($unitLabel),Last Sync Timestamp,Is Active,Step Goal\n"
        )
        for (shoe in shoes) {
            val nameEscaped = shoe.name.replace("\"", "\"\"")
            val catEscaped = shoe.effectiveCategory().replace("\"", "\"\"")
            val distance = String.format(java.util.Locale.US, "%.3f", settingsManager.convertDistance(shoe.totalDistance))
            sb.append(
                "${shoe.shoeId},\"$nameEscaped\",\"$catEscaped\",${shoe.totalSteps},$distance,${shoe.lastSyncTimestamp},${shoe.isActive},${shoe.stepGoal}\n"
            )
        }
        return sb.toString()
    }
}
