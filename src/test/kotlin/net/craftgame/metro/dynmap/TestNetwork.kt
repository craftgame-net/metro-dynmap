package net.craftgame.metro.dynmap

import net.craftgame.metro.api.MetroLine
import net.craftgame.metro.api.MetroNetwork
import net.craftgame.metro.api.MetroNode
import net.craftgame.metro.api.MetroPlatform
import net.craftgame.metro.api.MetroPoint
import net.craftgame.metro.api.MetroStation
import net.craftgame.metro.api.MetroTrack

const val WORLD = "world"

fun at(
    x: Int,
    z: Int,
    world: String = WORLD,
) = Point(world, x.toDouble(), z.toDouble())

/** Draws [network] and fails on the first error. */
fun draw(
    network: MetroNetwork,
    look: LineDrawing.Look = LineDrawing.Look(),
): Map<String, List<Path>> = LineDrawing.of(network, look, Attempts { _, error -> throw error })

/** A network built from short texts. A node is `station:platform` or, without a colon, a junction. */
class TestNetwork : MetroNetwork {
    override val lines = LinkedHashMap<String, MetroLine>()
    override val stations = LinkedHashMap<String, MetroStation>()
    override val tracks = LinkedHashMap<String, MetroTrack>()

    /** Adds a line with [stationIds] in menu order. Add the stations with [station]. */
    fun line(
        id: String,
        vararg stationIds: String,
    ) = apply { lines[id] = Line(id, stationIds.toList()) }

    /** Adds a station with one platform per point, with the ids 0, 1 and so on. */
    fun station(
        id: String,
        vararg platforms: Point,
        world: String = WORLD,
        terminal: Boolean = false,
    ) = apply {
        val line = lines.values.first { id in it.stationIds }
        val built = platforms.mapIndexed { index, point -> Platform("$index", ApiPoint(point)) }
        stations[id] = Station(id, line.id, world, built, terminal)
    }

    /** Adds a one-way track. */
    fun track(
        from: String,
        to: String,
        vararg points: Point,
    ) = apply { tracks["$from->$to"] = Track("$from->$to", node(from), node(to), points.map(::ApiPoint)) }

    private fun node(text: String): MetroNode = Node(text, text.substringBefore(':').takeIf { ':' in text })

    private class ApiPoint(
        point: Point,
    ) : MetroPoint {
        override val world = point.world
        override val x = point.x
        override val y = 40.0
        override val z = point.z
    }

    private class Line(
        override val id: String,
        override val stationIds: List<String>,
    ) : MetroLine {
        override val name = id
        override val icon = "COMPASS"
        override val color = null
    }

    private class Station(
        override val id: String,
        override val lineId: String,
        override val world: String,
        override val platforms: List<MetroPlatform>,
        override val terminal: Boolean,
    ) : MetroStation {
        override val name = id
        override val icon = "COMPASS"
    }

    private class Platform(
        override val id: String,
        point: MetroPoint,
    ) : MetroPlatform {
        override val name = null
        override val icon = "OAK_SIGN"
        override val board = null
        override val begin = null
        override val outbound = point
        override val inbound = point
        override val eject = null
        override val land = null
    }

    private class Track(
        override val id: String,
        override val from: MetroNode,
        override val to: MetroNode,
        override val points: List<MetroPoint>,
    ) : MetroTrack

    private class Node(
        override val id: String,
        override val stationId: String?,
    ) : MetroNode {
        override val platformId = stationId?.let { id.substringAfter(':') }
    }
}
