package app.meel

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import app.meel.core.data.DatabaseRecovery
import app.meel.core.data.StepRepository
import app.meel.core.model.Format
import app.meel.core.sensors.StepTracker
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

private const val TAG = "StepsWidget"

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
                val views = RemoteViews(context.packageName, R.layout.steps_widget)
                views.setTextViewText(R.id.widget_count, count())
                views.setOnClickPendingIntent(R.id.widget_start, open(context, 1, MainActivity.OPEN_RUN))
                views.setOnClickPendingIntent(android.R.id.background, open(context, 0, MainActivity.OPEN_STEPS))
                manager.updateAppWidget(ids, views)
                refreshAfterMidnight(context, ids)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // a widget must never take the app down
                Log.w(TAG, "Update failed: ${e.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(midnight(context, IntArray(0)))
    }

    /** Today's steps, or a dash when they cannot be read, so that an earlier day's count never stays up. */
    private suspend fun count(): String {
        // A count that cannot be brought up to date is still worth showing.
        attempt { tracker.get().sync() }
        val today = LocalDate.now()
        return attempt { Format.count(steps.get().days(today, today).first()[today] ?: 0) } ?: Format.EMPTY
    }

    private suspend fun <T> attempt(read: suspend () -> T): T? = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Steps not read: ${e.javaClass.simpleName}")
        null
    }

    /** The regular refresh can be half an hour late. This one does not wake the phone, it runs when the phone next is awake. */
    private fun refreshAfterMidnight(context: Context, ids: IntArray) {
        val at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at, midnight(context, ids))
    }

    private fun midnight(context: Context, ids: IntArray) =
        PendingIntent.getBroadcast(context, 0, update(context, ids), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun open(context: Context, code: Int, target: String) =
        PendingIntent.getActivity(context, code, MainActivity.intent(context, target), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object {
        fun refresh(context: Context) {
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, StepsWidget::class.java))
            if (ids.isEmpty()) return
            context.sendBroadcast(update(context, ids))
        }

        private fun update(context: Context, ids: IntArray) =
            Intent(context, StepsWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
    }
}
