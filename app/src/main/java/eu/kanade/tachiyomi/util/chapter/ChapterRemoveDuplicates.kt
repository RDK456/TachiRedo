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
