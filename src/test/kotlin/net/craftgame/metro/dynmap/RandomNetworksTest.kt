package net.craftgame.metro.dynmap

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/** Draws networks with random tracks to find inputs that fail or give invalid coordinates. */
class RandomNetworksTest {
    private fun network(random: Random): TestNetwork {
        val cell = listOf(1, 10, 20, 50, 150).random(random)

        fun point() = at(random.nextInt(GRID) * cell, random.nextInt(GRID) * cell)
        val network = TestNetwork()
        val nodes = ArrayList<Pair<String, Point>>()
        for (line in 0 until random.nextInt(1, 5)) {
            val ids = List(random.nextInt(1, 5)) { "s$line$it" }
            network.line("l$line", *ids.toTypedArray())
            for (id in ids) {
                val platforms = List(random.nextInt(1, 3)) { point() }
                network.station(id, *platforms.toTypedArray(), terminal = random.nextInt(4) == 0)
                platforms.forEachIndexed { index, point -> nodes += "$id:$index" to point }
            }
        }
        repeat(random.nextInt(1, 6)) { nodes += "j$it" to point() }
        repeat(nodes.size * 2) {
            val (from, start) = nodes.random(random)
            val (to, end) = nodes.random(random)
            val bends = List(random.nextInt(3)) { point() }
            network.track(from, to, start, *bends.toTypedArray(), at(end.x.toInt(), start.z.toInt()), end)
        }
        return network
    }

    @Test
    fun everyPathIsValid() {
        for (seed in 0 until NETWORKS) {
            val random = Random(seed)
            val look = LineDrawing.Look(cornerCut = random.nextInt(40).toDouble(), gap = random.nextInt(1, 30).toDouble())
            val drawn = runCatching { draw(network(random), look) }.getOrElse { throw AssertionError("seed $seed", it) }
            for (path in drawn.values.flatten()) {
                assertTrue(path.all { it.x.isFinite() && it.z.isFinite() }, "seed $seed: $path")
                assertTrue(path.length() > 0, "seed $seed: $path")
                assertTrue(path.all { it.x in FAR && it.z in FAR }, "seed $seed: $path")
            }
        }
    }

    private companion object {
        const val NETWORKS = 3000
        const val GRID = 8

        /** Blocks. The networks end at 1050, so a point far beyond is a corner that was calculated wrong. */
        val FAR = -1000.0..2050.0
    }
}
