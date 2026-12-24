package net.craftgame.metro.dynmap

/** A point that a drawn line may miss by up to [slack] blocks. */
data class LoosePoint(
    val point: Point,
    val slack: Double = MIN_SLACK,
) {
    companion object {
        /** Blocks. Diagonal rails are a staircase about 1.41 blocks wide, which should look straight. */
        const val MIN_SLACK = 1.5
    }
}

/** A line before it is straightened. */
typealias Stroke = List<LoosePoint>

/** True when the segment from [a] to [b] passes the point within its slack. */
private fun LoosePoint.allows(
    a: Point,
    b: Point,
): Boolean = distance(point, nearestOnSegment(point, a, b)) <= slack

/** Returns the ends and the bends that are left when the line may miss each point by its slack. */
fun Stroke.straighten(): Path = if (size <= 2) map { it.point } else squared(listOf(0) + bends(0, lastIndex) + lastIndex)

/** Returns the path without the points it can miss by up to [slack] blocks. Unlike [straighten] it moves none. */
fun Path.simplified(slack: Double): Path {
    if (size <= 2) return this
    val stroke = map { LoosePoint(it, slack) }
    return (listOf(0) + stroke.bends(0, lastIndex) + lastIndex).map(::get)
}

/** Returns the indices between [from] and [to] where the line has to bend (Douglas-Peucker). */
private fun Stroke.bends(
    from: Int,
    to: Int,
): List<Int> {
    val a = this[from].point
    val b = this[to].point
    val between = from + 1 until to
    if (between.all { this[it].allows(a, b) }) return emptyList()
    val worst = between.maxBy { distance(this[it].point, nearestOnSegment(this[it].point, a, b)) / this[it].slack }
    return bends(from, worst) + worst + bends(worst, to)
}

/**
 * Returns the line through the points at [corners], with each bend moved onto the x or z of its neighbours where the
 * slack allows it. Rails mostly run along an axis, but the points at a bend can be off by a few blocks. The ends stay.
 */
private fun Stroke.squared(corners: List<Int>): Path {
    val path = corners.map { this[it].point }.toMutableList()

    fun align(
        index: Int,
        neighbour: Point,
    ) {
        val before = path[index - 1]
        val after = path[index + 1]
        val covered = subList(corners[index - 1] + 1, corners[index + 1])
        for (moved in listOf(path[index].copy(x = neighbour.x), path[index].copy(z = neighbour.z))) {
            if (covered.all { it.allows(before, moved) || it.allows(moved, after) }) path[index] = moved
        }
    }

    for (index in 1 until path.lastIndex) align(index, path[index - 1])
    for (index in path.lastIndex - 1 downTo 1) align(index, path[index + 1])
    return path.withoutStraightPoints()
}

/** Ends the line where it first crosses one of [paths], or else adds the nearest point of them. */
fun Stroke.joinTo(paths: List<Path>): Stroke {
    for (index in 0 until lastIndex) {
        for (path in paths) {
            val hits = path.zipWithNext { c, d -> crossing(this[index].point, this[index + 1].point, c, d) }
            val hit = hits.firstNotNullOfOrNull { it } ?: continue
            return take(index + 1) + LoosePoint(hit)
        }
    }
    val end = nearest(last().point, paths) ?: return this
    return this + LoosePoint(end)
}
