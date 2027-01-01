package ca.devmesh.seerrtv.ui

/**
 * The scroll position closest to [current] that shows everything from [top] to [bottom] with
 * [margin] around it. Anything already in view leaves the screen where it is, so moving the
 * highlight never shifts the page further than it has to.
 */
internal fun revealScroll(current: Int, viewport: Int, top: Int, bottom: Int, margin: Int, max: Int): Int {
    val lowest = bottom + margin - viewport
    val highest = top - margin
    // Taller than the screen: show its top
    val target = if (lowest > highest) highest else current.coerceIn(lowest, highest)
    return target.coerceIn(0, max)
}
