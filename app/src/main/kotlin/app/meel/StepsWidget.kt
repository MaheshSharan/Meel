package app.meel

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.meel.core.data.DatabaseRecovery
import app.meel.core.data.StepRepository
import app.meel.core.model.Format
import app.meel.core.sensors.StepTracker
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Home screen widget: steps today and a start button. Android refreshes it every 30 minutes. */
@AndroidEntryPoint
class StepsWidget : AppWidgetProvider() {
    @Inject lateinit var steps: Lazy<StepRepository>
    @Inject lateinit var tracker: Lazy<StepTracker>
    @Inject lateinit var recovery: DatabaseRecovery

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // Without its key there is no count to show. Opening the app explains.
        if (recovery.isNeeded) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                tracker.get().sync()
                val today = LocalDate.now()
                val count = steps.get().days(today, today).first()[today] ?: 0
                val views = RemoteViews(context.packageName, R.layout.steps_widget)
                views.setTextViewText(R.id.widget_count, Format.count(count))
                views.setOnClickPendingIntent(R.id.widget_start, open(context, 1, MainActivity.OPEN_RUN))
                views.setOnClickPendingIntent(android.R.id.background, open(context, 0, MainActivity.OPEN_STEPS))
                manager.updateAppWidget(ids, views)
            } finally {
                pending.finish()
            }
        }
    }

    private fun open(context: Context, code: Int, target: String) =
        PendingIntent.getActivity(context, code, MainActivity.intent(context, target), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object {
        fun refresh(context: Context) {
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, StepsWidget::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(context, StepsWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }
    }
}
