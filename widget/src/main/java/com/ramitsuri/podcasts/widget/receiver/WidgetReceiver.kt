package com.ramitsuri.podcasts.widget.receiver

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import com.ramitsuri.podcasts.widget.AppWidget
import com.ramitsuri.podcasts.widget.WidgetSynchronizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class WidgetReceiver : GlanceAppWidgetReceiver(), KoinComponent {
    private val coroutineScope by inject<CoroutineScope>()
    private val widgetSynchronizer by inject<WidgetSynchronizer>()

    override val glanceAppWidget: GlanceAppWidget
        get() = AppWidget()

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        coroutineScope.launch {
            widgetSynchronizer.syncCurrentState()
        }
    }
}
