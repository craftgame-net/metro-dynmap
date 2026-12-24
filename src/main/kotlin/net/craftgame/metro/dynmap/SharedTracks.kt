package net.craftgame.metro.dynmap

/** Tells which lines run on the same track. [tracks] are the tracks by line id, [lineOf] is the line of a station. */
class SharedTracks(
    private val tracks: Map<String, List<Rail>>,
    private val lineOf: (stationId: String) -> String?,
) {
    /** The line [host] that a line runs along, and for how many blocks. */
    class Shared(
        val host: String,
        val length: Double,
    )

    private val users: Map<String, List<String>> =
        tracks.entries.flatMap { (line, own) -> own.map { it.id to line } }.groupBy({ it.first }, { it.second })

    /** The line ids, those with the most stations on shared track first. */
    val lines: List<String> = tracks.keys.sortedByDescending(::ownStops)

    fun sharesWith(
        line: String,
        others: Collection<String>,
    ): Boolean = tracks.getValue(line).any { track -> users.getValue(track.id).any(others::contains) }

    /** Returns for each of [paths] of [line] the one of [others] it runs along the longest, or null when it is alone. */
    fun along(
        line: String,
        paths: List<Path>,
        others: Collection<String>,
    ): List<Shared?> {
        val own = tracks.getValue(line).map { track -> listOf(track.outline) to others.firstOrNull(users.getValue(track.id)::contains) }
        return paths.map { path ->
            val samples = path.dense(STEP)
            val hosts = samples.mapNotNull { sample -> own.minByOrNull { (track, _) -> gapTo(sample, track) }?.second }
            val counts = hosts.groupingBy { it }.eachCount()
            counts.maxByOrNull { it.value }?.let { Shared(it.key, path.length() * it.value / samples.size) }
        }
    }

    private fun ownStops(line: String): Int =
        tracks.getValue(line).filter { users.getValue(it.id).size > 1 }.count { track ->
            listOf(track.from, track.to).any { node -> node.stationId?.let(lineOf) == line }
        }

    private companion object {
        /** Blocks between samples. */
        const val STEP = 8.0
    }
}
