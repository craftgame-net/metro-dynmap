package net.craftgame.metro.dynmap

import kotlin.math.abs

/** Cuts a path at its bends and puts it together again after the pieces have moved. */
object Stretches {
    /** The cosine of 30 degrees. Smaller turns belong to a curve, which moves as a whole. */
    private const val BEND_COSINE = 0.866

    /** The sine of about 25 degrees. Lines that meet at a smaller angle cross too far away. */
    private const val MEET_SINE = 0.42

    /** Returns the pieces between the bends. Each starts at the point where the one before ends. */
    fun of(path: Path): List<Path> {
        val bends = (1 until path.lastIndex).filter { path.bendsAt(it) }
        return (listOf(0) + bends + path.lastIndex).zipWithNext { from, to -> path.subList(from, to + 1) }
    }

    /**
     * Extends or shortens moved pieces to where they meet. A piece that is too short to reach both of its neighbours is
     * left out. All pieces need at least two points and no repeated ones.
     */
    fun join(pieces: List<Path>): Path {
        var left = pieces
        while (true) {
            val fitted = fit(left)
            if (fitted == left || fitted.isEmpty()) return assemble(left)
            left = fitted
        }
    }

    private fun Path.bendsAt(index: Int): Boolean {
        val straight = distance(this[index - 1], this[index]) * distance(this[index], this[index + 1])
        return dot(this[index - 1], this[index], this[index], this[index + 1]) < straight * BEND_COSINE
    }

    /** Takes off the outer legs that would have to run backwards to reach a neighbour. */
    private fun fit(pieces: List<Path>): List<Path> {
        val joints = pieces.zipWithNext(::joint)
        return pieces.mapIndexedNotNull { index, piece ->
            val start = joints.getOrNull(index - 1)?.last() ?: piece.first()
            val end = joints.getOrNull(index)?.first() ?: piece.last()
            when {
                piece.size == 2 -> piece.takeIf { dot(start, end, piece[0], piece[1]) > 0 }
                dot(start, piece[1], piece[0], piece[1]) <= 0 -> piece.drop(1)
                dot(piece[piece.lastIndex - 1], end, piece[piece.lastIndex - 1], piece.last()) <= 0 -> piece.dropLast(1)
                else -> piece
            }
        }
    }

    private fun assemble(pieces: List<Path>): Path {
        val points = ArrayList<Point>()
        points += pieces.first().first()
        for ((index, piece) in pieces.withIndex()) {
            points += piece.subList(1, piece.lastIndex)
            points += pieces.getOrNull(index + 1)?.let { joint(piece, it) } ?: listOf(piece.last())
        }
        return points
    }

    /** Returns where the lines through the end of [a] and the start of [b] meet, or both points when they do not. */
    private fun joint(
        a: Path,
        b: Path,
    ): List<Point> {
        val from = a[a.lastIndex - 1]
        val slope = cross(from, a.last(), b[0], b[1])
        if (abs(slope) < distance(from, a.last()) * distance(b[0], b[1]) * MEET_SINE) return listOf(a.last(), b.first())
        return listOf(between(from, a.last(), cross(from, b[0], b[0], b[1]) / slope))
    }
}
