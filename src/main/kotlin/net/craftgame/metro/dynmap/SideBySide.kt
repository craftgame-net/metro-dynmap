package net.craftgame.metro.dynmap

import kotlin.math.sign

/** Moves lines that run on the same track next to each other. Otherwise the last one drawn covers the rest. */
class SideBySide(
    private val tracks: SharedTracks,
    /** Blocks between two neighbouring lines. 0 leaves them on top of each other. */
    private val gap: Double,
    private val attempts: Attempts,
) {
    /** Returns [drawn], the paths by line id, moved apart. The line with the most stations on shared track stays. */
    fun arrange(drawn: Map<String, List<Path>>): Map<String, List<Path>> {
        val result = LinkedHashMap(drawn)
        if (gap <= 0) return result
        val placed = LinkedHashMap<String, List<Path>>()
        for (line in tracks.lines) {
            if (tracks.sharesWith(line, placed.keys)) {
                result += attempts.orElse(line, emptyMap()) { move(line, result, placed) }
            }
            placed[line] = result.getValue(line)
        }
        return result
    }

    /** Returns the new paths of [line] and of the lines that end at it. */
    private fun move(
        line: String,
        drawn: Map<String, List<Path>>,
        placed: Map<String, List<Path>>,
    ): Map<String, List<Path>> {
        val before = drawn.getValue(line)
        val now = before.map { move(line, it, placed) }
        // A line on the same track runs beside this one and does not end at it.
        val ending = drawn.filterKeys { it == line || !tracks.sharesWith(line, listOf(it)) }
        return ending.mapValues { (other, paths) ->
            val rest = drawn.filterKeys { it != line && it != other }.values.flatten()
            (if (other == line) now else paths).mapIndexed { own, path ->
                // A path cannot end at itself.
                val without = if (other == line) own else -1
                attach(path, before.filterIndexed { i, _ -> i != without }, now.filterIndexed { i, _ -> i != without }, rest)
            }
        }
    }

    /** Moves the ends of [path] that touched [before] to [now], unless they still touch one of [rest]. */
    private fun attach(
        path: Path,
        before: List<Path>,
        now: List<Path>,
        rest: List<Path>,
    ): Path {
        fun attached(end: Point) = if (gapTo(end, before) < TOUCHING && gapTo(end, rest) >= TOUCHING) nearest(end, now) ?: end else end
        return listOf(attached(path.first())) + path.subList(1, path.lastIndex) + attached(path.last())
    }

    /**
     * Moves each piece between two bends that is on shared track. A piece moves as a whole even if only a part of it is
     * shared, because moving a part would put a step into a straight line.
     */
    private fun move(
        line: String,
        path: Path,
        placed: Map<String, List<Path>>,
    ): Path {
        val pieces = Stretches.of(path)
        val hosts = hosts(pieces, tracks.along(line, pieces, placed.keys))
        val moved = ArrayList<Path>()
        while (moved.size < pieces.size) {
            val host = hosts[moved.size]
            // Pieces along the same line stay on one side of it, so the lines do not cross at the bends.
            val run =
                pieces.indices
                    .drop(moved.size)
                    .takeWhile { hosts[it] == host }
                    .map(pieces::get)
            if (host == null) {
                moved += run
            } else {
                val centres = run.map { snap(it, placed.getValue(host)) }
                val shift = shift(centres, path, placed.values.flatten())
                moved += centres.map { it.shifted(shift) }
            }
        }
        return Stretches.join(moved).withoutStraightPoints()
    }

    /** Returns the line that each piece moves aside for, or null when the piece stays. */
    private fun hosts(
        pieces: List<Path>,
        shared: List<SharedTracks.Shared?>,
    ): List<String?> {
        val long = shared.map { it?.takeIf { it.length >= MIN_LENGTH }?.host }
        return pieces.mapIndexed { index, piece ->
            val short = shared[index]?.takeIf { it.length > piece.length() / 2 }?.host
            long[index] ?: short.takeIf { it == long.getOrNull(index - 1) || it == long.getOrNull(index + 1) }
        }
    }

    /**
     * Returns [piece] as the other line draws the same track: two lines may straighten it a little differently. Near a
     * bend the nearest point may be behind the bend, so the ends are extended from the middle part.
     */
    private fun snap(
        piece: Path,
        host: List<Path>,
    ): Path {
        val inner =
            piece
                .dense(STEP)
                .filter { distance(it, piece.first()) > END && distance(it, piece.last()) > END }
                .mapNotNull { sample -> nearest(sample, host)?.takeIf { distance(it, sample) <= MAX_SNAP } }
                .withoutRepeats()
        if (inner.size < 2) return piece
        val line = inner.map(::LoosePoint).straighten()
        val start = project(piece.first(), line[0], line[1])
        val end = project(piece.last(), line[line.lastIndex - 1], line.last())
        return (listOf(start) + line + end).withoutRepeats().withoutStraightPoints()
    }

    /** Returns the point nearest to [point] on the endless line through [a] and [b]. */
    private fun project(
        point: Point,
        a: Point,
        b: Point,
    ): Point = between(a, b, dot(a, point, a, b) / dot(a, b, a, b))

    /**
     * Returns how far to move [centres] to their left (negative: right): the nearest free place, on the side where
     * [path] comes from and goes to.
     */
    private fun shift(
        centres: List<Path>,
        path: Path,
        placed: List<Path>,
    ): Double {
        fun free(shift: Double): Boolean {
            val samples = centres.flatMap { it.shifted(shift).dense(STEP * 2) }
            // A line that crosses this one is close at a few samples only.
            return samples.count { gapTo(it, placed) < gap * CLOSE } < samples.size / 4.0
        }
        val first = centres.first()
        val last = centres.last()
        val sides =
            cross(first[0], first[1], first[0], path.first()).sign +
                cross(last[last.lastIndex - 1], last.last(), last.last(), path.last()).sign
        val side = if (sides < 0) -gap else gap
        return (1..MAX_PLACES).flatMap { listOf(it * side, -it * side) }.firstOrNull(::free) ?: side
    }

    private companion object {
        /** Blocks between samples. */
        const val STEP = 4.0

        /** Blocks of shared track. Lines that share less only meet at a junction. */
        const val MIN_LENGTH = 40.0

        /** Blocks. */
        const val MAX_SNAP = 10.0

        /** Blocks next to a bend that are not compared with the other line. */
        const val END = 15.0

        /** The share of the gap that counts as occupied. */
        const val CLOSE = 0.75

        const val MAX_PLACES = 4

        /** Blocks. Only rounding is left. */
        const val TOUCHING = 0.1
    }
}
