package net.craftgame.metro.dynmap

import kotlin.math.max

/** Finds the line midway between the tracks of the two directions. */
object Centreline {
    /** Longer tracks get fewer samples per block, since the pairing takes time by the square of the samples. */
    private const val MAX_SAMPLES = 700

    /** Both tracks over one stretch. [centre] is set where they run together, null where they are apart. */
    class Stretch(
        val centre: Stroke?,
        val there: Path,
        val back: Path,
    )

    /**
     * Splits two tracks into stretches where they are at most [together] blocks apart and stretches where they are
     * not. [back] must be given in the direction of [there].
     *
     * The slack of a centre point is half the gap between the tracks. Straightening then removes the bulges at stations,
     * where the tracks move apart, and keeps the bends that both tracks have.
     */
    fun of(
        there: Path,
        back: Path,
        together: Double,
    ): List<Stretch> {
        val step = max(1.0, max(there.length(), back.length()) / MAX_SAMPLES)
        val a = there.limited().dense(step)
        val b = back.limited().dense(step)
        val pairs = pair(a, b).map { (i, j) -> a[i] to b[j] }
        return pairs.splitBy { (p, q) -> distance(p, q) <= together }.map { (close, stretch) ->
            val centre = stretch.map { (p, q) -> LoosePoint(between(p, q), max(LoosePoint.MIN_SLACK, distance(p, q) / 2)) }
            Stretch(centre.takeIf { close }, stretch.map { it.first }.distinct(), stretch.map { it.second }.distinct())
        }
    }

    /** Straightens a path of very many bends until its points alone do not exceed the samples. */
    private fun Path.limited(): Path {
        var path = this
        var slack = 1.0
        while (path.size > MAX_SAMPLES) {
            slack *= 2
            path = simplified(slack)
        }
        return path
    }

    /** Returns the maximal runs of items with the same [key], in order. */
    private fun <T> List<T>.splitBy(key: (T) -> Boolean): List<Pair<Boolean, List<T>>> {
        val runs = ArrayList<Pair<Boolean, MutableList<T>>>()
        for (item in this) {
            val value = key(item)
            if (runs.lastOrNull()?.first != value) runs += value to ArrayList()
            runs.last().second += item
        }
        return runs
    }

    private enum class Step(
        val inA: Int,
        val inB: Int,
    ) {
        BOTH(1, 1),
        ONLY_A(1, 0),
        ONLY_B(0, 1),
    }

    /** Walks both paths from start to end and returns the index pairs with the least sum of squared gaps. */
    private fun pair(
        a: Path,
        b: Path,
    ): List<Pair<Int, Int>> {
        val steps = Array(a.size) { arrayOfNulls<Step>(b.size) }
        var previous = DoubleArray(b.size) { Double.POSITIVE_INFINITY }
        for (i in a.indices) {
            val row = DoubleArray(b.size)
            for (j in b.indices) {
                val both = if (i > 0 && j > 0) previous[j - 1] else Double.POSITIVE_INFINITY
                val onlyA = previous[j]
                val onlyB = if (j > 0) row[j - 1] else Double.POSITIVE_INFINITY
                val gap = distance(a[i], b[j])
                val least = minOf(both, onlyA, onlyB)
                steps[i][j] =
                    when (least) {
                        both -> Step.BOTH
                        onlyA -> Step.ONLY_A
                        else -> Step.ONLY_B
                    }
                row[j] = gap * gap + if (i == 0 && j == 0) 0.0 else least
            }
            previous = row
        }
        val pairs = ArrayList<Pair<Int, Int>>()
        var i = a.lastIndex
        var j = b.lastIndex
        pairs += i to j
        while (i > 0 || j > 0) {
            val step = steps[i][j] ?: break
            i -= step.inA
            j -= step.inB
            pairs += i to j
        }
        return pairs.reversed()
    }
}
