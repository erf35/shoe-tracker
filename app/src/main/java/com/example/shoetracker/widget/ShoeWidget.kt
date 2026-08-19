package com.example.shoetracker.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.text.FontWeight
import androidx.glance.unit.ColorProvider
import com.example.shoetracker.data.local.LocalDataManager

class ShoeWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val localDataManager = LocalDataManager(context)
        val shoes = localDataManager.getShoesLedger()
        
        val activeShoe = shoes.find { it.isActive }
        val targetShoe = activeShoe ?: shoes.maxByOrNull { it.lastSyncTimestamp }

        provideContent {
            GlanceContent(
                shoeName = targetShoe?.name ?: "No shoes yet",
                totalSteps = targetShoe?.totalSteps ?: 0L,
                totalDistance = targetShoe?.totalDistance ?: 0.0,
                isActive = activeShoe != null,
                shoeId = targetShoe?.shoeId
            )
        }
    }

    @Composable
    private fun GlanceContent(
        shoeName: String,
        totalSteps: Long,
        totalDistance: Double,
        isActive: Boolean,
        shoeId: String?
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .padding(16.dp)
                .background(ColorProvider(Color.White)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = shoeName,
                style = TextStyle(
                    fontWeight = FontWeight.Bold,
                    color = ColorProvider(Color.Black)
                )
            )
            
            Spacer(modifier = GlanceModifier.height(8.dp))
            
            if (isActive) {
                Text(
                    text = "Tracking...",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFF009688)),
                        fontWeight = FontWeight.Bold
                    )
                )
            } else {
                val distStr = String.format("%.2f", totalDistance)
                Text(
                    text = "$totalSteps steps | $distStr km",
                    style = TextStyle(
                        color = ColorProvider(Color.DarkGray)
                    )
                )
            }
            
            Spacer(modifier = GlanceModifier.height(16.dp))
            
            if (shoeId != null) {
                val actionParams = actionParametersOf(
                    ToggleShoeAction.shoeIdKey to shoeId,
                    ToggleShoeAction.isStartingKey to !isActive
                )
                
                Button(
                    text = if (isActive) "STOP" else "START",
                    onClick = actionRunCallback<ToggleShoeAction>(parameters = actionParams)
                )
            }
        }
    }
}
