package eu.kanade.tachiyomi.util.chapter

import tachiyomi.domain.chapter.model.Chapter

/**
 * Returns a copy of the list with duplicate chapters removed
 */
fun List<Chapter>.removeDuplicates(currentChapter: Chapter, preferred: String? = null): List<Chapter> {
    // Where the current group has no release, the group with the most chapters is the likeliest to keep going
    val releases = groupingBy { it.scanlator }.eachCount()
    return groupBy { it.chapterNumber }
        .map { (_, chapters) ->
            chapters.find { it.id == currentChapter.id }
                ?: chapters.find { preferred != null && it.scanlator == preferred }
                ?: chapters.find { it.scanlator == currentChapter.scanlator }
                ?: chapters.maxBy { releases.getValue(it.scanlator) }
        }
}

/**
 * One release of each chapter number, mixing scanlators so that one group's gaps are filled by another. A release
 * already started or read wins, then the preferred group, then a downloaded one, then the group with the most.
 */
fun List<Chapter>.oneEach(
    preferred: String? = null,
    keep: Long? = null,
    downloaded: (Chapter) -> Boolean = { false },
): List<Chapter> {
    val releases = groupingBy { it.scanlator }.eachCount()
    val chosen = groupBy<Chapter, Any> { if (it.isRecognizedNumber) it.chapterNumber else "id ${it.id}" }
        .values
        .mapTo(HashSet()) { copies ->
            copies.maxWith(
                compareBy<Chapter>(
                    { it.id == keep },
                    { it.read || it.lastPageRead > 0 },
                    { preferred != null && it.scanlator == preferred },
                    { downloaded(it) },
                    { releases.getValue(it.scanlator) },
                ),
            ).id
        }
    return filter { it.id in chosen }
}

/**
 * For a list in reading order: a source that lists an older chapter after the newest one (a late re-upload) would
 * have the reader carry on backwards, so those few are put before it. Seasons that start again at 1 are left alone.
 */
fun List<Chapter>.endAtLatest(): List<Chapter> {
    val at = indices.maxByOrNull { this[it].chapterNumber } ?: return this
    val latest = this[at].chapterNumber
    val (late, rest) = drop(at + 1).partition { it.isRecognizedNumber && latest - it.chapterNumber in 0.001..3.0 }
    return if (late.isEmpty()) this else take(at) + late.sortedBy { it.chapterNumber } + this[at] + rest
}
