package net.craftgame.metro.dynmap

import net.craftgame.metro.api.MetroApi
import net.craftgame.metro.api.MetroNetwork
import net.craftgame.metro.api.MetroNetworkChangeEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.plugin.java.JavaPlugin
import org.dynmap.DynmapCommonAPI
import org.dynmap.DynmapCommonAPIListener
import java.util.logging.Level

/** Keeps the lines on the dynmap in step with the metro. */
class MetroDynmapPlugin :
    JavaPlugin(),
    Listener {
    private lateinit var metro: MetroApi

    /** Null while dynmap is not running. */
    private var layer: MapLayer? = null

    private var drawing = false

    /** The network changed while [drawing]. */
    private var outdated = false

    /** Dynmap calls it at once when it is already running, and again when it restarts. */
    private val dynmap =
        object : DynmapCommonAPIListener() {
            override fun apiEnabled(api: DynmapCommonAPI) {
                val markers = api.markerAPI
                if (markers == null) {
                    logger.warning("No lines on the map: enable the 'markers' component in dynmap's configuration.txt")
                    return
                }
                layer = MapLayer(markers, style())
                redraw()
            }

            override fun apiDisabled(api: DynmapCommonAPI) {
                layer = null
            }
        }

    override fun onEnable() {
        saveDefaultConfig()
        metro = server.servicesManager.load(MetroApi::class.java) ?: error("This version of Metro has no API")
        server.pluginManager.registerEvents(this, this)
        DynmapCommonAPIListener.register(dynmap)
    }

    override fun onDisable() {
        DynmapCommonAPIListener.unregister(dynmap)
        layer?.remove()
        layer = null
    }

    @EventHandler
    fun onChange(event: MetroNetworkChangeEvent) = redraw()

    /**
     * Works out the paths off the server thread: a large network can take longer than a tick. Only one drawing runs at a
     * time, and the changes made meanwhile are drawn together after it.
     */
    private fun redraw() {
        if (drawing) {
            outdated = true
            return
        }
        drawing = true
        val network = metro.network
        val look = LineDrawing.Look(config.getDouble("line.corner-cut"), config.getDouble("line.gap"))
        val attempts = Attempts { what, error -> logger.log(Level.WARNING, "Could not draw all of '$what'", error) }
        server.scheduler.runTaskAsynchronously(
            this,
            Runnable {
                val paths = attempts.orElse("the metro", null) { LineDrawing.of(network, look, attempts) }
                if (isEnabled) server.scheduler.runTask(this, Runnable { show(network, paths) })
            },
        )
    }

    /** [paths] is null when nothing could be drawn. The map then keeps what it has. */
    private fun show(
        network: MetroNetwork,
        paths: Map<String, List<Path>>?,
    ) {
        drawing = false
        if (paths != null) layer?.draw(network, paths)
        if (outdated) {
            outdated = false
            redraw()
        }
    }

    private fun style() =
        MapLayer.Style(
            layerName = config.getString("layer-name").orEmpty(),
            width = config.getInt("line.width").coerceAtLeast(1),
            opacity = config.getDouble("line.opacity").coerceIn(0.0, 1.0),
            height = config.getDouble("line.height"),
        )
}
