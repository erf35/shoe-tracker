package com.example.shoetracker.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.example.shoetracker.data.health.StepTrackingCoordinator

class ToggleShoeAction : ActionCallback {

    companion object {
        val shoeIdKey = ActionParameters.Key<String>("shoeId")
        val isStartingKey = ActionParameters.Key<Boolean>("isStarting")
    }

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val shoeId = parameters[shoeIdKey] ?: return
        val isStarting = parameters[isStartingKey] ?: return
        StepTrackingCoordinator(context).toggleShoe(shoeId, forceIsStarting = isStarting)
    }
}
