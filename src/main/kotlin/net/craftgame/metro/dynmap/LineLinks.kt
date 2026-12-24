package net.craftgame.metro.dynmap

import net.craftgame.metro.api.MetroNetwork

/** One direction between two stations. */
data class Hop(
    val from: String,
    val to: String,
) {
    fun reversed() = Hop(to, from)
}

/** Works out which track belongs to which line in one world. */
class LineLinks(
    network: MetroNetwork,
    world: String,
) {
    private val graph = TrackGraph(network, world)
    private val stations = network.stations.filterValues { it.world == world && it.lineId in network.lines }
    private val platforms = stations.values.flatMap { s -> s.platforms.map { PlatformRef(s.id, it.id) } }
    private val reached = platforms.associateWith { graph.follow(it) }
    private val hops = network.lines.keys.associateWith { HashMap<Hop, Way>() }
    private val foreignHops = HashMap<Hop, Way>()

    /** A platform whose only way on is the track of another line. */
    class Tail(
        val from: String,
        val to: String,
        val there: Way,
        /**
         * The way to [from] from [to], or else from another station of that line: the tracks of a junction may lead each
         * direction to a different station. Null when there is none.
         */
        val back: Way?,
    )

    /** Tails by line id. */
    val tails: Map<String, List<Tail>>

    init {
        for ((platform, found) in reached) {
            for ((station, way) in found.own) {
                if (station != platform.station) keepShorter(hopsOf(platform), Hop(platform.station, station), way)
            }
            for ((station, way) in found.foreign) keepShorter(foreignHops, Hop(platform.station, station), way)
        }
        val ends = passOtherLines()
        // Each platform of a station may have its own ramp to the same line. Only the shortest one is kept.
        tails =
            ends
                .groupBy(::lineOf) { tail(it) }
                .mapValues { (_, tails) ->
                    tails.sortedBy { it.there.length() }.distinctBy { it.from to stations[it.to]?.lineId }
                }
    }

    /** Returns the ways between neighbours of the line, both directions apart. */
    fun hops(line: String): Map<Hop, Way> = hops[line].orEmpty()

    /** Returns the tracks each line runs on, by line id. */
    fun tracks(): Map<String, List<Rail>> = hops.mapValues { (_, ways) -> ways.values.flatten().distinctBy { it.id } }

    /** Returns the ids of the tracks that lines other than [line] run on. */
    fun tracksOfOthers(line: String): Set<String> =
        hops.filterKeys { it != line }.values.flatMapTo(HashSet()) { ways -> ways.values.flatten().map(Rail::id) }

    /**
     * Links platforms that have no way on to platforms that have no way in, through stations of other lines. Two
     * stations that their own line already connects are linked only if neither is a terminal: the tracks of several
     * lines often lead from one end of a line round to the other. Returns the platforms that have track but still no
     * way on.
     */
    private fun passOtherLines(): List<PlatformRef> {
        val arrivals = hops.values.flatMap { it.values }.mapNotNullTo(HashSet()) { TrackGraph.platformOf(it.last().to) }
        val parts = parts()

        fun mayLink(
            from: String,
            to: String,
        ) = parts[from] != parts[to] || listOf(from, to).none { stations.getValue(it).terminal }

        val ends = ArrayList<PlatformRef>()
        for ((platform, found) in reached) {
            if (found.own.keys.any { it != platform.station }) continue
            val next =
                graph
                    .follow(platform, passForeign = true, ignored = arrivals)
                    .own
                    .filterKeys { it != platform.station && mayLink(platform.station, it) }
                    .minByOrNull { it.value.length() }
            if (next != null) {
                keepShorter(hopsOf(platform), Hop(platform.station, next.key), next.value)
            } else if (found.foreign.isNotEmpty()) {
                // The last station of the line. Its turning loop is not a hop, but its track to another line is a tail.
                ends += platform
            }
        }
        return ends
    }

    /** Returns a number per station that is the same for stations connected by the track of their own line. */
    private fun parts(): Map<String, Int> {
        val part = HashMap<String, Int>()
        stations.keys.forEachIndexed { index, station -> part[station] = index }
        for (hop in hops.values.flatMap { it.keys }) {
            val from = part.getValue(hop.from)
            val to = part.getValue(hop.to)
            if (from != to) part.replaceAll { _, number -> if (number == from) to else number }
        }
        return part
    }

    private fun tail(platform: PlatformRef): Tail {
        fun back(station: String) = foreignHops[Hop(station, platform.station)]

        val (station, way) =
            reached
                .getValue(platform)
                .foreign.entries
                .minBy { (to, way) -> way.length() + (back(to) ?: way).length() }
        val fromSameLine =
            foreignHops
                .filterKeys { it.to == platform.station && stations[it.from]?.lineId == stations[station]?.lineId }
                .values
                .minByOrNull { it.length() }
        return Tail(platform.station, station, way, back(station) ?: fromSameLine)
    }

    private fun lineOf(platform: PlatformRef): String = stations.getValue(platform.station).lineId

    private fun hopsOf(platform: PlatformRef): MutableMap<Hop, Way> = hops.getValue(lineOf(platform))

    private fun keepShorter(
        ways: MutableMap<Hop, Way>,
        hop: Hop,
        way: Way,
    ) {
        val known = ways[hop]
        if (known == null || way.length() < known.length()) ways[hop] = way
    }
}
