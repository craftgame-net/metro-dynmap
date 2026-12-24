package net.craftgame.metro.dynmap

/** Replaces the sharp corners of drawn lines with a short slanting stretch. */
class Corners(
    /** Blocks taken off on each side of a corner. 0 keeps corners sharp. */
    private val size: Double,
    /** Points where lines end. A corner near one stays, or the line that ends there would no longer touch it. */
    private val ends: Collection<Point>,
) {
    /** [path] must have no repeated points. */
    fun cut(path: Path): Path {
        if (size <= 0 || path.size <= 2) return path
        val inner = path.windowed(3).flatMap { (before, corner, after) -> cut(before, corner, after) }
        return listOf(path.first()) + inner + path.last()
    }

    private fun cut(
        before: Point,
        corner: Point,
        after: Point,
    ): List<Point> {
        val arriving = distance(before, corner)
        val leaving = distance(corner, after)
        val along = dot(before, corner, corner, after)
        val taken = minOf(size, arriving * MAX_SHARE, leaving * MAX_SHARE)
        val gentle = along > arriving * leaving * SHARP_COSINE
        if (gentle || ends.any { distance(it, corner) <= taken }) return listOf(corner)
        return listOf(between(corner, before, taken / arriving), between(corner, after, taken / leaving))
    }

    private companion object {
        /** Leaves a straight stretch between two corners that are close together. */
        const val MAX_SHARE = 1.0 / 3

        /** The cosine of 60 degrees. The turns inside a curve are smaller and stay. */
        const val SHARP_COSINE = 0.5
    }
}
