package net.craftgame.metro.dynmap

/** Keeps a failure in one line from stopping the others. [onFailure] gets the line id, or the world name, and the error. */
class Attempts(
    private val onFailure: (what: String, error: Throwable) -> Unit,
) {
    /** Returns what [block] returns, or [fallback] when it fails. */
    fun <T> orElse(
        what: String,
        fallback: T,
        block: () -> T,
    ): T =
        runCatching(block).getOrElse {
            onFailure(what, it)
            fallback
        }
}
