package app.tachiredo.search

import kotlinx.serialization.Serializable

@Serializable
data class Tally(val ok: Int = 0, val total: Int = 0) {
    // Halved now and then so a source that has recovered, or broken, is not judged on old history
    fun add(success: Boolean): Tally {
        val next = Tally(ok + if (success) 1 else 0, total + 1)
        return if (next.total >= 50) Tally(next.ok / 2, next.total / 2) else next
    }
}
