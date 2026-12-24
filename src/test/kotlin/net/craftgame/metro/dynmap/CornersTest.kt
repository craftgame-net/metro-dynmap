package net.craftgame.metro.dynmap

import kotlin.test.Test
import kotlin.test.assertEquals

class CornersTest {
    private fun cut(
        path: Path,
        size: Double = 20.0,
        ends: List<Point> = emptyList(),
    ): Path = Corners(size, ends).cut(path).map { Point(it.world, round(it.x), round(it.z)) }

    private fun round(value: Double) = Math.round(value).toDouble()

    @Test
    fun eachCornerOfAZigzagIsCutOnItsOwn() {
        assertEquals(
            listOf(at(0, 0), at(80, 0), at(100, 20), at(100, 100), at(120, 120), at(300, 120)),
            cut(listOf(at(0, 0), at(100, 0), at(100, 120), at(300, 120))),
        )
    }

    @Test
    fun cornersCloseTogetherKeepAStraightStretchBetweenThem() {
        assertEquals(
            listOf(at(0, 0), at(90, 0), at(100, 10), at(100, 20), at(110, 30), at(300, 30)),
            cut(listOf(at(0, 0), at(100, 0), at(100, 30), at(300, 30))),
        )
    }

    @Test
    fun aCornerWhereAnotherLineEndsStays() {
        val path = listOf(at(0, 0), at(100, 0), at(100, 100))

        assertEquals(path, cut(path, ends = listOf(at(95, 0))))
    }

    @Test
    fun gentleTurnsStay() {
        val path = listOf(at(0, 0), at(100, 0), at(200, 100))

        assertEquals(path, cut(path))
    }

    @Test
    fun zeroKeepsCornersSharp() {
        val path = listOf(at(0, 0), at(100, 0), at(100, 100))

        assertEquals(path, cut(path, size = 0.0))
    }
}
