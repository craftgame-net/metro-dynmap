package net.craftgame.metro.dynmap

import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LineDrawingTest {
    /** Two stations 1000 blocks apart, with the tracks 4 blocks apart and 36 at the stations, and a loop at each end. */
    private fun doubleTrack() =
        TestNetwork()
            .line("red", "a", "b")
            .station("a", at(0, 16), at(0, -20))
            .station("b", at(1000, 16), at(1000, -20))
            .track("a:0", "b:0", at(0, 16), at(30, 16), at(30, 0), at(970, 0), at(970, 16), at(1000, 16))
            .track("b:1", "a:1", at(1000, -20), at(970, -20), at(970, -4), at(30, -4), at(30, -20), at(0, -20))
            .track("b:0", "b:1", at(1000, 16), at(1050, 16), at(1050, -20), at(1000, -20))
            .track("a:1", "a:0", at(0, -20), at(-50, -20), at(-50, 16), at(0, 16))

    private fun paths(
        network: TestNetwork,
        line: String,
    ): List<Path> = draw(network).getValue(line)

    private fun assertNear(
        expected: Point,
        actual: Point,
        blocks: Double = 3.0,
    ) = assertTrue(distance(expected, actual) <= blocks, "expected $expected, got $actual")

    @Test
    fun twoDirectionsBecomeOneStraightLineBetweenTheStations() {
        assertEquals(listOf(listOf(at(0, -2), at(1000, -2))), paths(doubleTrack(), "red"))
    }

    @Test
    fun aBendOfTheTunnelStays() {
        val network =
            TestNetwork()
                .line("red", "a", "b")
                .station("a", at(0, 0), at(0, 4))
                .station("b", at(500, 400), at(496, 400))
                .track("a:0", "b:0", at(0, 0), at(500, 0), at(500, 400))
                .track("b:1", "a:1", at(496, 400), at(496, 4), at(0, 4))

        val path = paths(network, "red").single()

        assertEquals(3, path.size, path.toString())
        assertNear(at(498, 2), path[1])
    }

    @Test
    fun aBendIsSquareEvenWhenTheStationIsOffTheMiddleOfTheTracks() {
        val network =
            TestNetwork()
                .line("red", "a", "b")
                .station("a", at(0, 0), at(4, 0))
                .station("b", at(150, 410), at(150, 394))
                .track("a:0", "b:0", at(0, 0), at(0, 403), at(120, 403), at(120, 410), at(150, 410))
                .track("b:1", "a:1", at(150, 394), at(120, 394), at(120, 399), at(4, 399), at(4, 0))

        assertEquals(listOf(at(2, 0), at(2, 402), at(150, 402)), paths(network, "red").single())
    }

    @Test
    fun aCurveKeepsItsShape() {
        val curve = (0..90 step 5).map { Math.toRadians(it.toDouble()) }.map { Point(WORLD, 300 * sin(it), 300 * cos(it)) }
        val network =
            TestNetwork()
                .line("red", "a", "b")
                .station("a", curve.first())
                .station("b", curve.last())
                .track("a:0", "b:0", *curve.toTypedArray())

        val drawn = paths(network, "red")

        assertTrue(drawn.single().size > 4)
        for (point in curve) assertNear(point, nearest(point, drawn)!!)
    }

    @Test
    fun aCornerWithTracksFarApartStays() {
        val outer = arrayOf(at(38, -1000), at(38, -1500), at(-600, -1500))
        val inner = arrayOf(at(-600, -1468), at(2, -1468), at(2, -1000))
        val network =
            TestNetwork()
                .line("red", "a", "b")
                .station("a", at(690, -100), at(690, -132))
                .station("b", at(-600, -1500), at(-600, -1468))
                .track("a:0", "b:0", at(690, -100), at(38, -100), at(38, -286), at(22, -286), at(22, -1000), *outer)
                .track("b:1", "a:1", *inner, at(18, -1000), at(18, -286), at(2, -286), at(2, -132), at(690, -132))

        assertEquals(listOf(at(690, -116), at(20, -116), at(20, -1484), at(-600, -1484)), paths(network, "red").single())
    }

    @Test
    fun aDiagonalOfRailsIsStraight() {
        val stairs = (0..200).flatMap { listOf(at(it, it), at(it + 1, it)) }.toTypedArray()
        val network =
            TestNetwork()
                .line("red", "a", "b")
                .station("a", stairs.first())
                .station("b", stairs.last())
                .track("a:0", "b:0", *stairs)

        assertEquals(2, paths(network, "red").single().size)
    }

    @Test
    fun theOrderInTheMenuDoesNotMatter() {
        val network =
            TestNetwork()
                .line("red", "a", "c", "b")
                .station("a", at(0, 0))
                .station("b", at(300, 0))
                .station("c", at(600, 0))
                .track("a:0", "b:0", at(0, 0), at(300, 0))
                .track("b:0", "c:0", at(300, 0), at(600, 0))

        assertEquals(listOf(listOf(at(0, 0), at(300, 0), at(600, 0))), paths(network, "red"))
    }

    @Test
    fun aLineEndsAtTheTrackOfTheOtherLine() {
        val network =
            TestNetwork()
                .line("blue", "x", "y")
                .line("pink", "a", "b")
                .station("x", at(0, -500))
                .station("y", at(0, 500))
                .station("a", at(600, 0))
                .station("b", at(300, 0))
                .track("x:0", "j", at(0, -500), at(0, 0))
                .track("j", "y:0", at(0, 0), at(0, 500))
                .track("a:0", "b:0", at(600, 0), at(300, 0))
                .track("b:0", "j", at(300, 0), at(0, 0))

        assertEquals(listOf(listOf(at(600, 0), at(300, 0), at(0, 0))), paths(network, "pink"))
        assertEquals(listOf(listOf(at(0, -500), at(0, 500))), paths(network, "blue"))
    }

    /** Station `a` of the red line with ramps to and from the green line, each to a different station. */
    private fun stationBesideGreen() =
        TestNetwork()
            .line("green", "x", "y")
            .line("red", "a")
            .station("x", at(18, 0), at(22, 0))
            .station("y", at(18, 1000), at(22, 1000))
            .station("a", at(-200, 516), at(-200, 484))
            .track("x:0", "j1", at(18, 0), at(18, 480))
            .track("j1", "j2", at(18, 480), at(18, 520))
            .track("j2", "y:0", at(18, 520), at(18, 1000))
            .track("y:1", "x:1", at(22, 1000), at(22, 0))
            .track("a:0", "j2", at(-200, 516), at(-150, 516), at(-150, 502), at(12, 502), at(12, 520), at(18, 520))
            .track("j1", "a:1", at(18, 480), at(12, 480), at(12, 498), at(-150, 498), at(-150, 484), at(-200, 484))

    @Test
    fun aTailIsStraightWhenItsDirectionsLeadToDifferentStations() {
        assertEquals(listOf(listOf(at(-200, 500), at(20, 500))), paths(stationBesideGreen(), "red"))
    }

    @Test
    fun aLastStationIsDrawnToTheOtherLineEvenWithATurningLoop() {
        val loop = arrayOf(at(12, 502), at(60, 502), at(60, 498), at(12, 498), at(-150, 498), at(-150, 484), at(-200, 484))
        val start = arrayOf(at(-200, 516), at(-150, 516), at(-150, 502))
        val alone = stationBesideGreen().track("a:0", "a:1", *start, *loop)
        val withNeighbour =
            TestNetwork()
                .line("green", "x", "y")
                .line("red", "a", "b")
                .apply {
                    stations += alone.stations
                    tracks += alone.tracks
                }.station("b", at(-900, 516), at(-900, 484))
                .track("b:0", "a:0", at(-900, 516), at(-200, 516))
                .track("a:1", "b:1", at(-200, 484), at(-900, 484))

        assertEquals(listOf(listOf(at(-200, 500), at(20, 500))), paths(alone, "red"))
        assertEquals(listOf(at(20, 500), at(-200, 500), at(-900, 500)), paths(withNeighbour, "red").single())
    }

    @Test
    fun aRingOfTwoLinesIsNotDrawnTwice() {
        val network =
            TestNetwork()
                .line("pink", "a", "b")
                .line("red", "x", "y")
                .station("a", at(0, 0), at(0, 4), terminal = true)
                .station("b", at(600, 0), at(600, 4), terminal = true)
                .station("x", at(600, 500), at(604, 500), terminal = true)
                .station("y", at(0, 500), at(4, 500), terminal = true)
                .track("a:0", "b:0", at(0, 0), at(600, 0))
                .track("b:1", "a:1", at(600, 4), at(0, 4))
                .track("b:0", "x:0", at(600, 0), at(600, 500))
                .track("x:0", "y:0", at(600, 500), at(0, 500))
                .track("y:0", "a:0", at(0, 500), at(0, 0))
                .track("a:1", "y:1", at(0, 4), at(4, 500))
                .track("y:1", "x:1", at(4, 500), at(604, 500))
                .track("x:1", "b:1", at(604, 500), at(600, 4))

        assertTrue(paths(network, "pink").flatten().all { it.z < 260 })
        assertTrue(paths(network, "red").flatten().all { it.z > 240 })
    }

    @Test
    fun aRingIsClosedOverTheTrackOfAnotherLineButNotAtATerminal() {
        fun network(terminal: Boolean) =
            TestNetwork()
                .line("red", "a", "b")
                .line("green", "x", "y")
                .station("a", at(0, 0), terminal = terminal)
                .station("b", at(0, 600))
                .station("x", at(500, 200))
                .station("y", at(500, 400))
                .track("a:0", "b:0", at(0, 0), at(0, 600))
                .track("b:0", "y:0", at(0, 600), at(500, 600), at(500, 400))
                .track("y:0", "x:0", at(500, 400), at(500, 200))
                .track("x:0", "a:0", at(500, 200), at(500, 0), at(0, 0))

        fun reachesGreen(terminal: Boolean) =
            draw(network(terminal), LineDrawing.Look(gap = 10.0)).getValue("red").any { path ->
                path.dense(5.0).any { distance(it, at(500, 300)) < 50 }
            }

        assertTrue(reachesGreen(terminal = false))
        assertTrue(!reachesGreen(terminal = true))
    }

    @Test
    fun aRampBetweenLinesIsNotDrawn() {
        val network =
            doubleTrack()
                .line("blue", "x", "y")
                .station("x", at(500, -400))
                .station("y", at(500, 400))
                .track("x:0", "y:0", at(500, -400), at(500, 400))
                .track("x:0", "b:0", at(500, -400), at(1000, -400), at(1000, 16))

        assertEquals(1, paths(network, "red").size)
        assertEquals(listOf(listOf(at(500, -400), at(500, 400))), paths(network, "blue"))
    }

    @Test
    fun aBranchStartsOnTheSharedTrack() {
        val network =
            TestNetwork()
                .line("red", "a", "b", "c")
                .station("a", at(0, 0))
                .station("b", at(300, 0))
                .station("c", at(100, 700))
                .track("a:0", "j", at(0, 0), at(100, 0))
                .track("j", "b:0", at(100, 0), at(300, 0))
                .track("j", "c:0", at(100, 0), at(100, 700))

        assertEquals(
            listOf(listOf(at(0, 0), at(300, 0)), listOf(at(100, 0), at(100, 700))),
            paths(network, "red"),
        )
    }

    @Test
    fun aLineRunsThroughAStationOfTheLineWhoseTrackItShares() {
        val network =
            TestNetwork()
                .line("green", "g", "h", "i")
                .line("red", "p", "q")
                .station("g", at(0, 0))
                .station("h", at(300, 0))
                .station("i", at(600, 0))
                .station("p", at(100, -200))
                .station("q", at(500, 200))
                .track("g:0", "j", at(0, 0), at(100, 0))
                .track("j", "h:0", at(100, 0), at(300, 0))
                .track("h:0", "k", at(300, 0), at(500, 0))
                .track("k", "i:0", at(500, 0), at(600, 0))
                .track("p:0", "j", at(100, -200), at(100, 0))
                .track("k", "q:0", at(500, 0), at(500, 200))

        val expected = listOf(at(100, -200), at(100, 0), at(500, 0), at(500, 200))
        assertEquals(listOf(expected), paths(network, "red"))
    }

    @Test
    fun directionsThatRunFarApartAreBothDrawn() {
        val network =
            TestNetwork()
                .line("red", "a", "b")
                .station("a", at(0, 0), at(0, 4))
                .station("b", at(400, 0), at(400, 4))
                .track("a:0", "b:0", at(0, 0), at(100, 0), at(100, -90), at(300, -90), at(300, 0), at(400, 0))
                .track("b:1", "a:1", at(400, 4), at(0, 4))

        val drawn = paths(network, "red")

        assertTrue(drawn.any { path -> path.any { it.z < -80 } })
        assertTrue(drawn.any { path -> distance(nearest(at(200, 4), listOf(path))!!, at(200, 4)) < 3 })
    }

    @Test
    fun aDetourIsDrawnEvenWhenOneStationIsWide() {
        val network =
            TestNetwork()
                .line("red", "a", "b", "c")
                .station("a", at(0, 0), at(0, 4))
                .station("b", at(600, 0), at(600, 4))
                .station("c", at(1600, 0), at(1600, 60))
                .track("a:0", "b:0", at(0, 0), at(600, 0))
                .track("b:0", "c:0", at(600, 0), at(1600, 0))
                .track("c:1", "b:1", at(1600, 60), at(1500, 4), at(600, 4))
                .track("b:1", "a:1", at(600, 4), at(500, 4), at(500, 130), at(100, 130), at(100, 4), at(0, 4))

        assertTrue(gapTo(at(300, 130), paths(network, "red")) < 3)
    }

    @Test
    fun aLongDiagonalTakesLittleMemory() {
        fun stairs(z: Int) = (0..20_000).flatMap { listOf(at(it, it + z), at(it + 1, it + z)) }.toTypedArray()
        val network =
            TestNetwork()
                .line("red", "a", "b")
                .station("a", at(0, 0), at(0, 4))
                .station("b", at(20_001, 20_000), at(20_001, 20_004))
                .track("a:0", "b:0", *stairs(0))
                .track("b:1", "a:1", *stairs(4).reversedArray())

        assertEquals(1, paths(network, "red").size)
    }

    @Test
    fun aTerminalWithTwoRampsGetsOneTail() {
        val network =
            TestNetwork()
                .line("blue", "u", "v")
                .line("red", "a")
                .station("u", at(0, -500))
                .station("v", at(0, 500))
                .station("a", at(-300, 0), at(-300, 10))
                .track("u:0", "j", at(0, -500), at(0, 0))
                .track("j", "k", at(0, 0), at(0, 10))
                .track("k", "v:0", at(0, 10), at(0, 500))
                .track("a:0", "j", at(-300, 0), at(0, 0))
                .track("a:1", "k", at(-300, 10), at(0, 10))

        assertEquals(1, paths(network, "red").size)
    }

    @Test
    fun aFailureInOneLineDoesNotStopTheOthers() {
        val failed = ArrayList<String>()
        val attempts = Attempts { what, _ -> failed += what }

        assertEquals("kept", attempts.orElse("red", "kept") { error("broken") })
        assertEquals("drawn", attempts.orElse("blue", "kept") { "drawn" })
        assertEquals(listOf("red"), failed)
    }

    @Test
    fun aStationWithoutTrackDrawsNothing() {
        val network = TestNetwork().line("red", "a", "b").station("a", at(0, 0)).station("b")

        assertEquals(mapOf("red" to emptyList()), draw(network))
    }

    @Test
    fun eachWorldIsDrawnOnItsOwn() {
        val network =
            TestNetwork()
                .line("red", "a", "b", "c", "d")
                .station("a", at(0, 0))
                .station("b", at(200, 0))
                .station("c", at(0, 0, "nether"), world = "nether")
                .station("d", at(0, 90, "nether"), world = "nether")
                .track("a:0", "b:0", at(0, 0), at(200, 0))
                .track("c:0", "d:0", at(0, 0, "nether"), at(0, 90, "nether"))

        assertEquals(
            listOf(listOf(at(0, 0), at(200, 0)), listOf(at(0, 0, "nether"), at(0, 90, "nether"))),
            paths(network, "red"),
        )
    }
}
