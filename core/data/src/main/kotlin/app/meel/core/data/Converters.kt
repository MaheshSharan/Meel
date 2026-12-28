package app.meel.core.data

import androidx.room3.ColumnTypeConverter
import app.meel.core.model.HeartZones

/** The times of the zones in one column. */
internal object HeartZonesColumn {
    @ColumnTypeConverter
    fun write(zones: HeartZones?): String? = zones?.millis?.joinToString(",")

    @ColumnTypeConverter
    fun read(text: String?): HeartZones? = text?.let { HeartZones(it.split(',').map(String::toLong)) }
}
