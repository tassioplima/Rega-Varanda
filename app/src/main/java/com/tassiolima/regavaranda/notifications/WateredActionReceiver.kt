package com.tassiolima.regavaranda.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.tassiolima.regavaranda.di.ServiceLocator
import com.tassiolima.regavaranda.widget.WateringWidget
import kotlinx.coroutines.launch

/** Registra a rega a partir da notificação ou do widget, sem abrir o app. */
class WateredActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val plantIds = intent.getLongArrayExtra(EXTRA_PLANT_IDS) ?: return
        val shownAt = intent.getLongExtra(EXTRA_SHOWN_AT, 0L)
        val app = context.applicationContext
        if (intent.getBooleanExtra(EXTRA_FROM_NOTIFICATION, false)) {
            NotificationManagerCompat.from(app).cancel(NotificationHelper.NOTIFICATION_ID)
        }
        val pending = goAsync()
        ServiceLocator.appScope.launch {
            try {
                val repo = ServiceLocator.plantRepository(app)
                plantIds.forEach { id ->
                    // Regada pelo app depois que o aviso apareceu: o toque não pode contar de novo.
                    val lastWateredAt = repo.getPlant(id)?.let { it.lastWateredAt ?: 0L } ?: return@forEach
                    if (lastWateredAt < shownAt) repo.markWatered(id, System.currentTimeMillis())
                }
                WateringWidget.refresh(app)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val EXTRA_PLANT_IDS = "plant_ids"
        private const val EXTRA_SHOWN_AT = "shown_at"
        private const val EXTRA_FROM_NOTIFICATION = "from_notification"

        /** [requestCode] precisa ser único por botão visível: os extras não diferenciam PendingIntents. */
        fun pendingIntent(
            context: Context,
            plantIds: LongArray,
            requestCode: Int,
            fromNotification: Boolean
        ): PendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, WateredActionReceiver::class.java)
                .putExtra(EXTRA_PLANT_IDS, plantIds)
                .putExtra(EXTRA_SHOWN_AT, System.currentTimeMillis())
                .putExtra(EXTRA_FROM_NOTIFICATION, fromNotification),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
