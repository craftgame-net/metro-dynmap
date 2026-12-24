package net.craftgame.metro.dynmap

import kotlin.math.ceil
import kotlin.math.hypot

/** A position in blocks as seen from above. [world] is the world name. */
data class Point(
    val world: String,
    val x: Double,
    val z: Double,
)

/** A path along the rails or on the map. */
typealias Path = List<Point>

fun distance(
    a: Point,
    b: Point,
): Double = hypot(a.x - b.x, a.z - b.z)

fun Path.length(): Double = zipWithNext(::distance).sum()

/** Returns the point at [share] (0.0 to 1.0) of the way from [a] to [b]. */
fun between(
    a: Point,
    b: Point,
    share: Double = 0.5,
): Point = Point(a.world, a.x + (b.x - a.x) * share, a.z + (b.z - a.z) * share)

/** Returns the path with extra points, so that no two neighbours are more than [step] apart. */
fun Path.dense(step: Double): Path {
    val result = ArrayList<Point>()
    result += first()
    for ((a, b) in zipWithNext()) {
        val steps = ceil(distance(a, b) / step).toInt()
        for (k in 1..steps) result += between(a, b, k.toDouble() / steps)
    }
    return result
}

/** Returns the point of the segment from [a] to [b] that is nearest to [point]. */
fun nearestOnSegment(
    point: Point,
    a: Point,
    b: Point,
): Point {
    val dx = b.x - a.x
    val dz = b.z - a.z
    val squared = dx * dx + dz * dz
    if (squared == 0.0) return a
    return between(a, b, (((point.x - a.x) * dx + (point.z - a.z) * dz) / squared).coerceIn(0.0, 1.0))
}

/** Returns the point of [paths] that is nearest to [point], or null when there are no paths. */
fun nearest(
    point: Point,
    paths: List<Path>,
): Point? {
    var best: Point? = null
    var least = Double.POSITIVE_INFINITY
    for (path in paths) {
        for (index in 0 until path.lastIndex) {
            val candidate = nearestOnSegment(point, path[index], path[index + 1])
            val gap = distance(point, candidate)
            if (gap < least) {
                least = gap
                best = candidate
            }
        }
    }
    return best
}

/** Returns the distance to the nearest of [paths], or infinity when there are none. */
fun gapTo(
    point: Point,
    paths: List<Path>,
): Double = nearest(point, paths)?.let { distance(it, point) } ?: Double.POSITIVE_INFINITY

/** Returns the cross product of the vectors from [a] to [b] and from [c] to [d]: 0 when they are parallel. */
fun cross(
    a: Point,
    b: Point,
    c: Point,
    d: Point,
): Double = (b.x - a.x) * (d.z - c.z) - (b.z - a.z) * (d.x - c.x)

/** Returns the dot product of the vectors from [a] to [b] and from [c] to [d]: negative when they point apart. */
fun dot(
    a: Point,
    b: Point,
    c: Point,
    d: Point,
): Double = (b.x - a.x) * (d.x - c.x) + (b.z - a.z) * (d.z - c.z)

/** Returns where the segment from [a] to [b] crosses the one from [c] to [d], or null when it does not. */
fun crossing(
    a: Point,
    b: Point,
    c: Point,
    d: Point,
): Point? {
    val slope = cross(a, b, c, d)
    if (slope == 0.0) return null
    val along = cross(a, c, c, d) / slope
    val other = cross(a, c, a, b) / slope
    return if (along in 0.0..1.0 && other in 0.0..1.0) between(a, b, along) else null
}

/** Returns the path moved [shift] blocks to its left, or to its right when negative. It must have no repeated points. */
fun Path.shifted(shift: Double): Path {
    val normals = zipWithNext { a, b -> distance(a, b).let { Point(a.world, (a.z - b.z) / it, (b.x - a.x) / it) } }

    fun move(
        point: Point,
        by: Point,
        factor: Double,
    ) = point.copy(x = point.x + by.x * factor, z = point.z + by.z * factor)

    val corners =
        (1 until lastIndex).flatMap { index ->
            val before = normals[index - 1]
            val after = normals[index]
            val cosine = before.x * after.x + before.z * after.z
            if (cosine < SHARPEST) {
                listOf(move(this[index], before, shift), move(this[index], after, shift))
            } else {
                val sum = Point(before.world, before.x + after.x, before.z + after.z)
                listOf(move(this[index], sum, shift / (1 + cosine)))
            }
        }
    return listOf(move(first(), normals.first(), shift)) + corners + move(last(), normals.last(), shift)
}

/** A sharper turn gets two points, since the lines beside it meet far away from the corner. */
private const val SHARPEST = -0.5

/** Drops points at the same place as the one before. Dividing by the length of a step needs this. */
fun Path.withoutRepeats(): Path {
    val kept = ArrayList<Point>(size)
    for (point in this) if (kept.isEmpty() || distance(kept.last(), point) >= ON_LINE) kept += point
    return kept
}

/** Drops each point that lies on the line from the last point kept to the next one, so one of two equal points stays. */
fun Path.withoutStraightPoints(): Path {
    val kept = mutableListOf(first())
    for (index in 1 until lastIndex) {
        val point = this[index]
        if (distance(point, nearestOnSegment(point, kept.last(), this[index + 1])) >= ON_LINE) kept += point
    }
    return kept + last()
}

/** Blocks. Only rounding is left. */
private const val ON_LINE = 0.01

/**
 * Joins paths that meet end to end. The ends of two separate half-transparent lines overlap in a darker dot. Where more
 * than two paths meet, only two of them are joined.
 */
fun List<Path>.joined(): List<Path> {
    val left = toMutableList()
    val result = ArrayList<Path>()
    while (left.isNotEmpty()) {
        var path = left.removeFirst()
        while (true) {
            val index = left.indexOfFirst { path.meets(it) }
            if (index < 0) break
            path = path.join(left.removeAt(index))
        }
        result += path
    }
    return result
}

private fun Path.meets(other: Path): Boolean = listOf(first(), last()).any { it == other.first() || it == other.last() }

private fun Path.join(other: Path): Path =
    when {
        last() == other.first() -> this + other.drop(1)
        last() == other.last() -> this + other.reversed().drop(1)
        first() == other.last() -> other + drop(1)
        else -> other.reversed() + drop(1)
    }
