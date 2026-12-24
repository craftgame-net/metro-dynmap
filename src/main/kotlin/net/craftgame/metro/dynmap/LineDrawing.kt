package net.craftgame.metro.dynmap

import net.craftgame.metro.api.MetroNetwork
import net.craftgame.metro.api.MetroPlatform
import net.craftgame.metro.api.MetroStation

/** Works out the paths to draw for the lines of one world. Uses only the network it is given, so any thread will do. */
class LineDrawing private constructor(
    private val network: MetroNetwork,
    world: String,
    private val attempts: Attempts,
) {
    /** Both in blocks: [cornerCut] on each side of a corner, [gap] between lines on the same track. */
    data class Look(
        val cornerCut: Double = 0.0,
        val gap: Double = 0.0,
    )

    private val stations = network.stations.filterValues { it.world == world }
    private val centres = stations.values.mapNotNull { s -> centre(s)?.let { s.id to it } }.toMap()
    private val links = LineLinks(network, world)
    private val drawn = network.lines.keys.associateWith { ArrayList<Path>() }

    /** The track of one or both directions, given in the direction of [there]. Null ends are at a junction. */
    private class Section(
        val there: Path?,
        val back: Path?,
        val start: Point?,
        val end: Point?,
        /** Up to how many blocks apart the two directions are drawn as one. */
        val together: Double,
    )

    private fun draw(): Map<String, List<Path>> {
        for (line in network.lines.keys) attempts.orElse(line, Unit) { drawHops(line) }
        for ((line, tails) in links.tails) for (tail in tails) attempts.orElse(line, Unit) { drawTail(line, tail) }
        return drawn.mapValues { (_, paths) -> paths.map(Path::withoutRepeats).filter { it.size > 1 }.joined() }
    }

    /** Short hops go first, so a long one only adds the track that branches off. */
    private fun drawHops(line: String) {
        val hops = links.hops(line)
        val used = HashSet<String>()
        val pairs =
            hops.keys
                .distinctBy { setOf(it.from, it.to) }
                .sortedBy { hop -> listOfNotNull(hops[hop], hops[hop.reversed()]).minOf { it.length() } }
        for (hop in pairs) {
            val there = hops[hop].orEmpty()
            val back = hops[hop.reversed()].orEmpty()
            val ahead = unused(there, used)
            val behind = unused(back, used).map { Run(it.way, atStart = it.atEnd, atEnd = it.atStart) }
            for (ends in (ahead + behind).map { it.atStart to it.atEnd }.distinct()) {
                val run = ahead.find { it.atStart to it.atEnd == ends }
                val opposite = behind.find { it.atStart to it.atEnd == ends }
                val start = centres[hop.from].takeIf { ends.first }
                val end = centres[hop.to].takeIf { ends.second }
                val section = Section(run?.way?.path(), opposite?.way?.path()?.reversed(), start, end, together(line))
                drawn.getValue(line) += strokes(section, drawn.getValue(line).toList())
            }
            (there + back).mapTo(used) { it.id }
        }
    }

    /** Draws up to the track of the other line. Where no line owns the track between, each of the two draws half. */
    private fun drawTail(
        line: String,
        tail: LineLinks.Tail,
    ) {
        val others = links.tracksOfOthers(line)
        val there = tail.there.takeWhile { it.id !in others }
        val back = tail.back?.takeLastWhile { it.id !in others }
        val met = there.size < tail.there.size
        val start = centres[tail.from]
        val together = together(line)
        val section =
            if (met) {
                Section(there.path(), back?.path()?.reversed(), start, null, together)
            } else {
                val half = firstHalf(there.path())
                // A way that partly runs on another line has its middle somewhere else.
                val opposite =
                    back
                        ?.takeIf { it.size == tail.back.size }
                        ?.path()
                        ?.reversed()
                        ?.let(::firstHalf)
                Section(half, opposite, start, between(half.last(), (opposite ?: half).last()), together)
            }
        val target = network.stations[tail.to]?.lineId.takeIf { met }
        drawn.getValue(line) += strokes(section, drawn[target].orEmpty().toList())
    }

    private fun firstHalf(path: Path): Path = path.dense(1.0).let { it.take(it.size / 2 + 1) }

    /** An unused part of a way, and whether it reaches the stations at the ends of the way. */
    private class Run(
        val way: Way,
        val atStart: Boolean,
        val atEnd: Boolean,
    )

    /** Returns the unused parts at the two ends of [way]. A part between two junctions, such as a side of a triangle, is left out. */
    private fun unused(
        way: Way,
        used: Set<String>,
    ): List<Run> {
        val start = way.takeWhile { it.id !in used }
        if (start.size == way.size) return if (way.isEmpty()) emptyList() else listOf(Run(way, atStart = true, atEnd = true))
        val end = way.takeLastWhile { it.id !in used }
        return listOf(Run(start, atStart = true, atEnd = false), Run(end, atStart = false, atEnd = true))
            .filter { it.way.isNotEmpty() }
    }

    /** Returns the paths to draw for [section]. An end at a junction is joined to [trunk]. */
    private fun strokes(
        section: Section,
        trunk: List<Path>,
    ): List<Path> {
        val there = section.there?.takeIf { it.size > 1 }
        val back = section.back?.takeIf { it.size > 1 }
        if (there == null || back == null) {
            val only = (there ?: back)?.dense(1.0) ?: return emptyList()
            val besideTrunk = trunk.isNotEmpty() && only.all { gapTo(it, trunk) <= section.together }
            return if (besideTrunk) emptyList() else listOf(finish(only.map(::LoosePoint), section.start, section.end, trunk))
        }
        val stretches = trimFans(Centreline.of(there, back, section.together), section)
        return stretches.flatMapIndexed { index, stretch ->
            val before =
                stretches
                    .getOrNull(index - 1)
                    ?.centre
                    ?.last()
                    ?.point
            val after =
                stretches
                    .getOrNull(index + 1)
                    ?.centre
                    ?.first()
                    ?.point
            val start = if (index == 0) section.start else before
            val end = if (index == stretches.lastIndex) section.end else after
            val strokes = stretch.centre?.let(::listOf) ?: listOf(stretch.there, stretch.back).map { it.map(::LoosePoint) }
            strokes.map { finish(it, start, end, trunk) }
        }
    }

    /** Drops the ramps at a junction, where the two directions part to join the other track. */
    private fun trimFans(
        stretches: List<Centreline.Stretch>,
        section: Section,
    ): List<Centreline.Stretch> {
        if (stretches.none { it.centre != null }) return stretches
        val head = if (section.start == null) stretches.dropWhile { it.centre == null } else stretches
        return if (section.end == null) head.dropLastWhile { it.centre == null } else head
    }

    private fun finish(
        stroke: Stroke,
        start: Point?,
        end: Point?,
        trunk: List<Path>,
    ): Path {
        val joined =
            when {
                end == null -> stroke.joinTo(trunk)
                start == null -> stroke.reversed().joinTo(trunk).reversed()
                else -> stroke
            }
        return (listOfNotNull(start).map(::LoosePoint) + joined + listOfNotNull(end).map(::LoosePoint)).straighten()
    }

    /** Returns up to how many blocks apart two tracks of [line] are drawn as one. It grows with the stations. */
    private fun together(line: String): Double {
        val widths =
            stations.values.filter { it.lineId == line }.map { station ->
                val spots = station.platforms.mapNotNull(::spot)
                spots.maxOfOrNull { a -> spots.maxOf { b -> distance(a, b) } } ?: 0.0
            }
        return (WIDTHS * (widths.maxOrNull() ?: 0.0)).coerceIn(MIN_TOGETHER, MAX_TOGETHER)
    }

    companion object {
        /** Room for tracks that swing wider than the platforms they pass. */
        private const val WIDTHS = 2

        /** Blocks. For lines whose stations have one platform, so they have no width. */
        private const val MIN_TOGETHER = 16.0

        /** Blocks. Tracks further apart are both drawn. Without a limit one wide station would hide the detours of its line. */
        private const val MAX_TOGETHER = 96.0

        /** Returns the paths to draw by line id. [look] tells how to finish them. */
        fun of(
            network: MetroNetwork,
            look: Look,
            attempts: Attempts,
        ): Map<String, List<Path>> {
            val worlds =
                network.stations.values
                    .map { it.world }
                    .distinct()
            val drawings = worlds.map { world -> attempts.orElse(world, emptyMap()) { of(network, world, look, attempts) } }
            return network.lines.keys.associateWith { line -> drawings.flatMap { it[line].orEmpty() } }
        }

        private fun of(
            network: MetroNetwork,
            world: String,
            look: Look,
            attempts: Attempts,
        ): Map<String, List<Path>> {
            val drawing = LineDrawing(network, world, attempts)
            val shared = SharedTracks(drawing.links.tracks()) { network.stations[it]?.lineId }
            val arranged =
                SideBySide(shared, look.gap, attempts)
                    .arrange(drawing.draw())
                    .mapValues { (_, paths) -> paths.map(Path::withoutRepeats).filter { it.size > 1 } }
            val corners = Corners(look.cornerCut, arranged.values.flatten().flatMap { listOf(it.first(), it.last()) })
            return arranged.mapValues { (_, paths) -> paths.map(corners::cut) }
        }

        private fun centre(station: MetroStation): Point? = middle(station.platforms.mapNotNull(::spot))

        /** Returns where the main track passes the platform. */
        private fun spot(platform: MetroPlatform): Point? =
            middle(listOfNotNull(platform.inbound, platform.outbound).map(::toPoint))
                ?: (platform.eject ?: platform.begin ?: platform.board ?: platform.land)?.let(::toPoint)

        private fun middle(points: List<Point>): Point? {
            val world = points.firstOrNull()?.world ?: return null
            return Point(
                world,
                points.map { it.x }.average(),
                points.map { it.z }.average(),
            )
        }
    }
}
