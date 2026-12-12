package com.tomforge.tomlink

internal class StepCadence {
    data class Steps(val start: Long, val end: Long, val count: Long)

    private var lastStep = 0L
    private var pendingStart = 0L
    private var pendingCount = 0L
    private var pendingReports = 0
    private var confirmed = false

    fun record(start: Long, end: Long, count: Long): Steps? {
        val gap = end - lastStep
        // A counter report may cover several seconds while the detector reports each step.
        if (gap > count * 1_800) {
            confirmed = false
            pendingCount = 0
            pendingReports = 0
        }
        // The cumulative counter may deliver several steps in a single callback.
        if (count == 1L && gap < 250) return null
        lastStep = end
        if (confirmed) return Steps(start, end, count)

        if (pendingCount == 0L) pendingStart = start
        pendingCount += count
        pendingReports++
        // A single counter report cannot establish a walking cadence by itself.
        if (pendingCount < 3L || pendingReports < 2) return null
        confirmed = true
        return Steps(pendingStart, end, pendingCount)
    }
}
