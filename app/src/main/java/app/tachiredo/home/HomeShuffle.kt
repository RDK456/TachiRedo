package app.tachiredo.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

/** Which of the good titles Home shows: another draw each time the app is opened. */
object HomeShuffle {
    var seed by mutableLongStateOf(Random.nextLong())
        private set

    fun renew() {
        seed = Random.nextLong()
    }

    /** [count] of the first [from] of [items], in this opening's order. */
    fun <T> draw(items: List<T>, count: Int, from: Int = count * 5, seed: Long = this.seed): List<T> =
        items.take(from).shuffled(Random(seed)).take(count)
}
