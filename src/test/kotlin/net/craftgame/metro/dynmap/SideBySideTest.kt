package net.craftgame.metro.dynmap

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SideBySideTest {
    /** The green line goes south and then east. The yellow line joins it at `j` and leaves it at `k`. */
    private fun shared() =
        TestNetwork()
            .line("yellow", "p", "q")
            .line("green", "g", "h", "i")
            .station("g", at(0, -300))
            .station("h", at(0, 300))
            .station("i", at(900, 600))
            .station("p", at(-300, 0))
            .station("q", at(600, 900))
            .track("g:0", "j", at(0, -300), at(0, 0))
            .track("j", "h:0", at(0, 0), at(0, 300))
            .track("h:0", "k", at(0, 300), at(0, 600), at(600, 600))
            .track("k", "i:0", at(600, 600), at(900, 600))
            .track("p:0", "j", at(-300, 0), at(0, 0))
            .track("k", "q:0", at(600, 600), at(600, 900))

    private fun beside(network: TestNetwork) = draw(network, LineDrawing.Look(gap = 10.0))

    private fun gap(
        point: Point,
        paths: List<Path>,
    ) = distance(point, nearest(point, paths)!!)

    @Test
    fun theLineWithoutStationsOnTheTrackMovesAside() {
        val drawn = beside(shared())

        assertEquals(draw(shared())["green"], drawn["green"])
        val beside =
            drawn
                .getValue("yellow")
                .single()
                .dense(5.0)
                .filter { it.z in 40.0..560.0 || it.x in 40.0..560.0 }
        assertTrue(beside.all { gap(it, drawn.getValue("green")) in 9.0..11.0 }, beside.toString())
    }

    @Test
    fun theLineStaysOnOneSideAroundACorner() {
        val beside = beside(shared()).getValue("yellow").single()

        assertTrue(listOf(at(-10, 300), at(300, 610)).all { gap(it, listOf(beside)) < 1 }, beside.toString())
    }

    @Test
    fun theEndsStay() {
        val yellow = beside(shared()).getValue("yellow").single()

        assertEquals(setOf(at(-300, 0), at(600, 900)), setOf(yellow.first(), yellow.last()))
    }

    @Test
    fun aThirdLineGetsItsOwnPlace() {
        val network =
            shared()
                .line("blue", "r", "s")
                .station("r", at(-300, 50))
                .station("s", at(600, 950))
                .track("r:0", "j", at(-300, 50), at(-300, 10), at(0, 10), at(0, 0))
                .track("k", "s:0", at(600, 600), at(610, 600), at(610, 950), at(600, 950))
        val drawn = beside(network)

        for (point in listOf(at(0, 200), at(300, 600))) {
            val gaps = drawn.values.map { gap(point, it) }.sorted()
            assertEquals(listOf(0, 10, 10), gaps.map { Math.round(it).toInt() }, point.toString())
        }
        assertTrue(gap(at(-10, 200), drawn.getValue("yellow")) > 5 || gap(at(-10, 200), drawn.getValue("blue")) > 5)
    }

    @Test
    fun linesThatOnlyCrossStay() {
        val network =
            TestNetwork()
                .line("green", "g", "h")
                .line("red", "r", "s")
                .station("g", at(0, -300))
                .station("h", at(0, 300))
                .station("r", at(-300, 0))
                .station("s", at(300, 0))
                .track("g:0", "h:0", at(0, -300), at(0, 300))
                .track("r:0", "s:0", at(-300, 0), at(300, 0))

        assertEquals(draw(network), beside(network))
    }

    @Test
    fun theLineChangesSidesOnlyAtItsBends() {
        val network =
            TestNetwork()
                .line("yellow", "p", "q")
                .line("green", "g", "h")
                .station("g", at(0, 0))
                .station("h", at(0, 600))
                .station("p", at(400, -200))
                .station("q", at(-400, 800))
                .track("g:0", "h:0", at(0, 0), at(0, 600))
                .track("p:0", "g:0", at(400, -200), at(0, -200), at(0, 0))
                .track("h:0", "q:0", at(0, 600), at(0, 800), at(-400, 800))
        val yellow = beside(network).getValue("yellow").single()

        assertEquals(4, yellow.size, yellow.toString())
        assertEquals(listOf(-200.0, 800.0), listOf(yellow[1].z, yellow[2].z))
        assertEquals(10.0, gap(at(0, 300), listOf(yellow)), 0.01)
    }

    @Test
    fun aLineMayRunAlongTwoLinesInTurn() {
        for (offset in 0..20 step 4) {
            val x = 600 + offset
            val network =
                TestNetwork()
                    .line("green", "g", "h")
                    .line("blue", "b", "d")
                    .line("yellow", "p", "q")
                    .station("g", at(0, 0))
                    .station("h", at(900, 0))
                    .station("b", at(x, -300))
                    .station("d", at(x, 900))
                    .station("p", at(200, -300))
                    .station("q", at(900, 600))
                    .track("g:0", "j1", at(0, 0), at(200, 0))
                    .track("j1", "j2", at(200, 0), at(600, 0))
                    .track("j2", "h:0", at(600, 0), at(900, 0))
                    .track("b:0", "k1", at(x, -300), at(x, 0))
                    .track("k1", "k2", at(x, 0), at(x, 600))
                    .track("k2", "d:0", at(x, 600), at(x, 900))
                    .track("p:0", "j1", at(200, -300), at(200, 0))
                    .track("j2", "k1", at(600, 0), at(x, 0))
                    .track("k2", "q:0", at(x, 600), at(900, 600))
            val yellow = beside(network).getValue("yellow")

            assertEquals(10.0, gap(at(400, 0), yellow), 0.5, "$offset: $yellow")
            assertEquals(10.0, gap(at(x, 300), yellow), 0.5, "$offset: $yellow")
        }
    }
}
