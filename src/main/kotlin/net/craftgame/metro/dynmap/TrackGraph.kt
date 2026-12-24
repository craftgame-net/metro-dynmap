package net.craftgame.metro.dynmap

import net.craftgame.metro.api.MetroNetwork
import net.craftgame.metro.api.MetroNode
import net.craftgame.metro.api.MetroPoint
import net.craftgame.metro.api.MetroTrack
import java.util.PriorityQueue

/** A track with its path as seen from above. */
class Rail(
    track: MetroTrack,
) {
    val id: String = track.id
    val from: MetroNode = track.from
    val to: MetroNode = track.to

    val path: Path = track.points.map(::toPoint).withoutRepeats()

    /** The path without the steps of diagonal rails, which have a bend at every block. Fewer points make searches faster. */
    val outline: Path = path.simplified(STEPS)

    /** Blocks. */
    val length: Double = path.length()

    private companion object {
        /** Blocks. The steps of a diagonal are less than this away from its middle. */
        const val STEPS = 1.0
    }
}

fun toPoint(point: MetroPoint): Point = Point(point.world, point.x, point.z)

/** Tracks in travel order. */
typealias Way = List<Rail>

fun Way.path(): Path = flatMap { it.path }.withoutRepeats()

fun Way.length(): Double = sumOf { it.length }

data class PlatformRef(
    val station: String,
    val platform: String,
)

/** Finds which stations follow each other along the tracks of one world. */
class TrackGraph(
    network: MetroNetwork,
    world: String,
) {
    private val tracks =
        network.tracks.values
            .filter { it.points.firstOrNull()?.world == world }
            .map(::Rail)
    private val leaving = tracks.groupBy { it.from.id }
    private val nodes = tracks.flatMap { listOf(it.from, it.to) }.groupBy(::platformOf) { it.id }
    private val lineOf = network.stations.mapValues { it.value.lineId }

    /** The ways to the first stations met: [own] of the same line, [foreign] of other lines. Keys are station ids. */
    class Reached(
        val own: Map<String, Way>,
        val foreign: Map<String, Way>,
    )

    /**
     * Follows the tracks from a platform and stops at each station it meets. With [passForeign] it goes on through
     * stations of other lines and does not report them. It stops at the platforms in [ignored] but does not report them
     * either. The way back to the platform's own station counts too.
     */
    fun follow(
        from: PlatformRef,
        passForeign: Boolean = false,
        ignored: Set<PlatformRef> = emptySet(),
    ): Reached {
        val line = lineOf[from.station]
        val own = LinkedHashMap<String, Way>()
        val foreign = LinkedHashMap<String, Way>()
        val best = HashMap<String, Double>()
        val arrival = HashMap<String, Rail>()
        val queue = PriorityQueue<Pair<Double, String>>(compareBy { it.first })
        for (node in nodes[from].orEmpty().distinct()) {
            best[node] = 0.0
            queue += 0.0 to node
        }
        while (queue.isNotEmpty()) {
            val (length, node) = queue.poll()
            if (length > best.getValue(node)) continue
            val met = arrival[node]?.let { platformOf(it.to) }?.takeIf { it != from }
            val found =
                when {
                    met == null -> null
                    lineOf[met.station] == line -> own
                    passForeign -> null
                    else -> foreign
                }
            if (met != null && found != null) {
                if (met !in ignored) found.getOrPut(met.station) { wayTo(node, arrival) }
                continue
            }
            for (track in leaving[node].orEmpty()) {
                val total = length + track.length
                if (total < (best[track.to.id] ?: Double.POSITIVE_INFINITY)) {
                    best[track.to.id] = total
                    arrival[track.to.id] = track
                    queue += total to track.to.id
                }
            }
        }
        return Reached(own, foreign)
    }

    private fun wayTo(
        node: String,
        arrival: Map<String, Rail>,
    ): Way = generateSequence(arrival[node]) { arrival[it.from.id] }.toList().reversed()

    companion object {
        /** Returns null for a junction. */
        fun platformOf(node: MetroNode): PlatformRef? {
            val station = node.stationId
            val platform = node.platformId
            return if (station == null || platform == null) null else PlatformRef(station, platform)
        }
    }
}
