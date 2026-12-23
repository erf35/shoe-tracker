package com.example.shoetracker.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.shoetracker.data.local.LocalDataManager
import com.example.shoetracker.data.local.SettingsManager
import java.text.NumberFormat

class ShoeWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val localDataManager = LocalDataManager(context)
        val settingsManager = SettingsManager(context)
        val shoes = localDataManager.getShoesLedger()
        val unit = settingsManager.distanceUnit.value
        val showSteps = settingsManager.enableStepTracking.value

        val activeShoe = shoes.find { it.isActive }
        val targetShoe = activeShoe ?: shoes.maxByOrNull { it.lastSyncTimestamp }
        val displayDistance = targetShoe?.let { settingsManager.convertDistance(it.totalDistance) } ?: 0.0

        provideContent {
            GlanceContent(
                shoeName = targetShoe?.name ?: "No shoes yet",
                totalSteps = targetShoe?.totalSteps ?: 0L,
                displayDistance = displayDistance,
                distanceUnit = unit,
                showSteps = showSteps,
                isActive = activeShoe != null,
                shoeId = targetShoe?.shoeId
            )
        }
    }

    @Composable
    private fun GlanceContent(
        shoeName: String,
        totalSteps: Long,
        displayDistance: Double,
        distanceUnit: String,
        showSteps: Boolean,
        isActive: Boolean,
        shoeId: String?
    ) {
        val surfaceColor = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF171F27))
        val titleColor = ColorProvider(day = Color(0xFF101820), night = Color(0xFFEAF0F6))
        val subtitleColor = ColorProvider(day = Color(0xFF5A6878), night = Color(0xFF9AAABB))
        val emeraldColor = ColorProvider(day = Color(0xFF009E73), night = Color(0xFF2ED3A2))
        val cobaltColor = ColorProvider(day = Color(0xFF1565C0), night = Color(0xFF5AA9FF))
        val badgeBg = ColorProvider(day = Color(0xFFE0F7F0), night = Color(0xFF103A30))
        val white = ColorProvider(day = Color.White, night = Color.White)

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(surfaceColor)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = shoeName,
                    maxLines = 1,
                    style = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = titleColor
                    ),
                    modifier = GlanceModifier.defaultWeight()
                )
                if (isActive) {
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(8.dp)
                            .background(badgeBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "LIVE",
                            style = TextStyle(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = emeraldColor
                            )
                        )
                    }
                }
            }

            Spacer(modifier = GlanceModifier.height(4.dp))

            val distStr = String.format("%.2f %s", displayDistance, distanceUnit)
            val statsText = if (showSteps) {
                val stepsStr = NumberFormat.getIntegerInstance().format(totalSteps)
                "$stepsStr steps • $distStr"
            } else {
                distStr
            }
            Text(
                text = statsText,
                style = TextStyle(
                    fontSize = 12.sp,
                    color = if (isActive) emeraldColor else subtitleColor
                )
            )

            Spacer(modifier = GlanceModifier.height(10.dp))

            if (shoeId != null) {
                val actionParams = actionParametersOf(
                    ToggleShoeAction.shoeIdKey to shoeId,
                    ToggleShoeAction.isStartingKey to !isActive
                )
                Button(
                    text = if (isActive) "Stop" else "Start",
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = if (isActive) emeraldColor else cobaltColor,
                        contentColor = white
                    ),
                    modifier = GlanceModifier.fillMaxWidth(),
                    onClick = actionRunCallback<ToggleShoeAction>(parameters = actionParams)
                )
            }
        }
    }
}
