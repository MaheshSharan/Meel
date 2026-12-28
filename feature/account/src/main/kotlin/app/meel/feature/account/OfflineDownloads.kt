package app.meel.feature.account

import android.content.Context
import android.util.Log
import app.meel.core.map.Download
import app.meel.core.map.MapArea
import app.meel.core.map.OfflineArea
import app.meel.core.map.OfflineMaps
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "OfflineMaps"

data class OfflineState(
    /** Null until the saved areas have been read. */
    val areas: List<OfflineArea>? = null,
    /** Share of the running download, 0 to 1. */
    val progress: Float? = null,
    val message: String? = null,
    /** The area being downloaded. Nothing else is changed while there is one. */
    val active: Long? = null,
) {
    /** The area being downloaded has its own card, so it is not listed as an unfinished one. */
    val listed: List<OfflineArea>? get() = areas?.filter { it.group != active }
}

/** Lives as long as the app, so leaving the page does not stop a download. */
@Singleton
class OfflineDownloads @Inject constructor(@ApplicationContext private val context: Context) {
    private val maps = OfflineMaps(context)
    private val scope = MainScope()

    /** Reading and deleting take turns, so an older list cannot replace a newer one. */
    private val changing = Mutex()
    private var download: Job? = null

    val state = MutableStateFlow(OfflineState())

    fun save(name: String, area: MapArea) {
        val group = System.currentTimeMillis()
        start(group, name) { maps.download(group, name, area) }
    }

    fun resume(area: OfflineArea) = start(area.group, area.name) { maps.resume(area.group) }

    /** A new area is removed again, one that was resumed keeps what it has. */
    fun cancel() {
        download?.cancel()
    }

    /** The last result has been seen. */
    fun dismiss() = state.update { it.copy(message = null) }

    suspend fun delete(area: OfflineArea) = changing.withLock {
        if (state.value.active != null) return@withLock
        try {
            maps.delete(area.group)
        } catch (e: IOException) {
            Log.w(TAG, "Area not removed: ${e.javaClass.simpleName}")
            state.update { it.copy(message = context.getString(R.string.account_area_not_removed, area.name)) }
        }
        read()
    }

    suspend fun refresh() = changing.withLock { read() }

    private fun start(group: Long, name: String, steps: () -> Flow<Download>) {
        if (state.value.active != null) return
        state.update { it.copy(progress = 0f, message = null, active = group) }
        download = scope.launch {
            try {
                steps().collect { show(name, it) }
            } catch (e: IOException) {
                Log.w(TAG, "Area not saved: ${e.javaClass.simpleName}")
                show(name, Download.Failed)
            } finally {
                withContext(NonCancellable) {
                    refresh()
                    state.update { it.copy(progress = null, active = null) }
                }
            }
        }
    }

    private fun show(name: String, step: Download) = state.update {
        when (step) {
            is Download.Running -> it.copy(progress = step.share)
            Download.Done -> it.copy(message = context.getString(R.string.account_area_saved, name))
            Download.TooLarge -> it.copy(message = context.getString(R.string.account_area_too_large))
            Download.Failed -> it.copy(message = context.getString(R.string.account_area_failed))
        }
    }

    private suspend fun read() {
        try {
            val areas = maps.areas()
            state.update { it.copy(areas = areas) }
        } catch (e: IOException) {
            Log.w(TAG, "Areas not read: ${e.javaClass.simpleName}")
            state.update { it.copy(areas = it.areas.orEmpty(), message = context.getString(R.string.account_areas_unread)) }
        }
    }
}
