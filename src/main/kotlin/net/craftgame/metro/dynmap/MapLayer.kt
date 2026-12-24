package net.craftgame.metro.dynmap

import net.craftgame.metro.api.MetroLine
import net.craftgame.metro.api.MetroNetwork
import org.dynmap.markers.MarkerAPI
import org.dynmap.markers.MarkerSet
import org.dynmap.markers.PolyLineMarker

/** The dynmap layer with the lines. It touches no other layer, and dynmap does not save it. Server thread only. */
class MapLayer(
    private val markers: MarkerAPI,
    private val style: Style,
) {
    /**
     * [width] is in pixels, [opacity] goes from 0.0 to 1.0. All lines are drawn at the y coordinate [height]: on a
     * tilted map a height difference looks like a bend, and lines that meet at different heights do not touch.
     */
    data class Style(
        val layerName: String,
        val width: Int,
        val opacity: Double,
        val height: Double,
    )

    /** Replaces the lines on the layer. [paths] are the paths to draw by line id. */
    fun draw(
        network: MetroNetwork,
        paths: Map<String, List<Path>>,
    ) {
        // The layer itself stays, so viewers who switched it off keep it off.
        val layer = markers.getMarkerSet(ID) ?: markers.createMarkerSet(ID, style.layerName, null, false) ?: return
        layer.polyLineMarkers.toList().forEach(PolyLineMarker::deleteMarker)
        for (line in network.lines.values) {
            paths[line.id].orEmpty().forEachIndexed { index, path -> drawPath(layer, line, index, path) }
        }
    }

    fun remove() {
        markers.getMarkerSet(ID)?.deleteMarkerSet()
    }

    private fun drawPath(
        layer: MarkerSet,
        line: MetroLine,
        index: Int,
        path: Path,
    ) {
        val x = DoubleArray(path.size) { path[it].x }
        val y = DoubleArray(path.size) { style.height }
        val z = DoubleArray(path.size) { path[it].z }
        layer
            .createPolyLineMarker("${line.id}_$index", line.name, false, path.first().world, x, y, z, false)
            ?.setLineStyle(style.width, style.opacity, line.color ?: NO_COLOR)
    }

    private companion object {
        /** Must differ from the ids of layers made with dynmap commands: the plugin replaces what is on this layer. */
        const val ID = "metro-dynmap.lines"

        /** White, for a line without a colour. */
        const val NO_COLOR = 0xFFFFFF
    }
}
