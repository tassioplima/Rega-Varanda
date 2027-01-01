package com.tassiolima.regavaranda.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.tassiolima.regavaranda.MainActivity
import com.tassiolima.regavaranda.R
import com.tassiolima.regavaranda.di.ServiceLocator
import com.tassiolima.regavaranda.domain.PlanLoader
import com.tassiolima.regavaranda.domain.PlantWithPlan
import com.tassiolima.regavaranda.notifications.WateredActionReceiver
import kotlinx.coroutines.launch

/** Widget da tela inicial: o que precisa de água agora, com um botão de rega por planta. */
class WateringWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        ServiceLocator.appScope.launch {
            try {
                refresh(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val OPEN_REQUEST_CODE = 2000
        private const val WATER_REQUEST_CODE = 2100

        private val ROWS = listOf(
            Triple(R.id.widget_row_1, R.id.widget_name_1, R.id.widget_water_1),
            Triple(R.id.widget_row_2, R.id.widget_name_2, R.id.widget_water_2),
            Triple(R.id.widget_row_3, R.id.widget_name_3, R.id.widget_water_3),
            Triple(R.id.widget_row_4, R.id.widget_name_4, R.id.widget_water_4)
        )

        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val component = ComponentName(context, WateringWidget::class.java)
            if (manager.getAppWidgetIds(component).isEmpty()) return
            manager.updateAppWidget(component, buildViews(context, PlanLoader.load(context)))
        }

        fun buildViews(context: Context, plans: List<PlantWithPlan>): RemoteViews {
            val due = plans.filter { it.status.isDueNow }
            val views = RemoteViews(context.packageName, R.layout.widget_watering)
            views.setTextViewText(
                R.id.widget_title,
                when {
                    plans.isEmpty() -> context.getString(R.string.home_empty_title)
                    due.isEmpty() -> context.getString(R.string.home_all_watered)
                    else -> context.resources.getQuantityString(R.plurals.home_due_count, due.size, due.size)
                }
            )
            ROWS.forEachIndexed { index, (row, name, button) ->
                val pwp = due.getOrNull(index)
                views.setViewVisibility(row, if (pwp == null) View.GONE else View.VISIBLE)
                if (pwp != null) {
                    views.setTextViewText(name, "${pwp.plant.category.emoji} ${pwp.plant.name}")
                    views.setContentDescription(button, context.getString(R.string.home_water_action, pwp.plant.name))
                    views.setOnClickPendingIntent(
                        button,
                        WateredActionReceiver.pendingIntent(
                            context,
                            longArrayOf(pwp.plant.id),
                            requestCode = WATER_REQUEST_CODE + index,
                            fromNotification = false
                        )
                    )
                }
            }
            val hidden = due.size - ROWS.size
            views.setViewVisibility(R.id.widget_more, if (hidden > 0) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.widget_more, context.getString(R.string.widget_more, hidden))
            views.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(
                    context,
                    OPEN_REQUEST_CODE,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            return views
        }
    }
}
