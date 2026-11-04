package com.autofit.domain.workout

// Pure rules for the collapsible "Warm-up" header. Session-only UI state, never persisted.

/** The header shows only while the exercise still has warm-up rows. */
fun warmupHeaderVisible(totalRows: Int): Boolean = totalRows > 0

/** "2/3 done, not counted". */
fun warmupCaption(ticked: Int, total: Int): String = "$ticked/$total done, not counted"

/**
 * Open/closed after a warm-up tick or untick. Ticking the LAST remaining warm-up folds the section away on its own;
 * anything else leaves the user's choice alone (they can always reopen it).
 */
fun warmupsOpenAfterToggle(currentlyOpen: Boolean, justTicked: Boolean, tickedAfter: Int, total: Int): Boolean =
    if (justTicked && total > 0 && tickedAfter == total) false else currentlyOpen
