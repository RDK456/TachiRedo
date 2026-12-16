package eu.kanade.tachiyomi.ui.reader.viewer.navigation

import android.graphics.RectF
import eu.kanade.tachiyomi.ui.reader.viewer.ViewerNavigation

/**
 * Everything within reach of one thumb: the lower part turns pages, the top opens the menu.
 * +---+---+---+
 * | M | M | M |   M: Menu
 * +---+---+---+
 * | P | N | N |   P: Previous
 * +---+---+---+
 * | P | N | N |   N: Next
 * +---+---+---+
 */
class OneHandNavigation : ViewerNavigation() {

    override var regionList: List<Region> = listOf(
        Region(rectF = RectF(0f, regionSize1, regionSize1, 1f), type = NavigationRegion.PREV),
        Region(rectF = RectF(regionSize1, regionSize1, 1f, 1f), type = NavigationRegion.NEXT),
    )
}
