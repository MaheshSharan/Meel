package app.meel.core.model

import kotlinx.serialization.Serializable

/** A pair of shoes whose distance is followed. */
@Serializable
data class Shoe(val id: Long, val name: String) {
    companion object {
        const val MOST_NAME = 40
    }
}

/** Metres covered in each pair, from the activities it was given to. */
fun List<Activity>.distanceByShoe(): Map<Long, Double> =
    filter { it.shoeId != null }.groupBy { it.shoeId!! }.mapValues { (_, worn) -> worn.sumOf { it.distanceM } }
