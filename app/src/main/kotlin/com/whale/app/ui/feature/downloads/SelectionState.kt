package com.whale.app.ui.feature.downloads

/** How much of the visible list is selected; drives the tri-state "select all" box. */
enum class SelectionLevel { None, Some, All }

/**
 * Multi-selection in the history list. Selection mode is on exactly while something is selected, so
 * unchecking the last item leaves the mode.
 */
data class SelectionState(val ids: Set<Long> = emptySet()) {
    val isActive: Boolean get() = ids.isNotEmpty()

    fun toggle(id: Long): SelectionState = SelectionState(if (id in ids) ids - id else ids + id)

    /** Selects every visible item, or clears when all of them are already selected. */
    fun toggleAll(visibleIds: Collection<Long>): SelectionState =
        if (levelFor(visibleIds) == SelectionLevel.All) SelectionState() else SelectionState(visibleIds.toSet())

    /** Drops ids that no longer exist, for example after items were deleted elsewhere. */
    fun retainOnly(existingIds: Collection<Long>): SelectionState =
        existingIds.toSet().let { existing -> if (ids.all { it in existing }) this else SelectionState(ids.filter { it in existing }.toSet()) }

    fun levelFor(visibleIds: Collection<Long>): SelectionLevel = when {
        ids.isEmpty() || visibleIds.isEmpty() -> SelectionLevel.None
        visibleIds.all { it in ids } -> SelectionLevel.All
        else -> SelectionLevel.Some
    }
}

/** How many selected downloads are video and how many are audio, for the selection bar. */
data class SelectionCounts(val video: Int, val audio: Int)

/** Files whose details are not loaded yet count as video, as the type filter does. */
fun selectionCounts(ids: Set<Long>, files: Map<Long, StoredFile>): SelectionCounts {
    val audio = ids.count { files[it]?.type == MediaType.Audio }
    return SelectionCounts(video = ids.size - audio, audio = audio)
}
