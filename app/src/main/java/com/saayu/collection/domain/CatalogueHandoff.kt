package com.saayu.collection.domain

/**
 * Makes the Catalogue start on the wholesaler chosen on Home. After Home has been on screen, the next time the
 * Catalogue is shown takes that choice; until Home is seen again, what is picked in the Catalogue stays.
 */
class CatalogueHandoff {
    private var homeShown = true

    fun onHomeShown() {
        homeShown = true
    }

    /** The filters to show: only the wholesaler changes, and only once after Home. 0 is all wholesalers. */
    fun apply(filters: CatalogueFilter.Filters, homeWholesalerId: Long): CatalogueFilter.Filters {
        if (!homeShown) return filters
        homeShown = false
        return filters.copy(wholesalerId = homeWholesalerId)
    }
}
