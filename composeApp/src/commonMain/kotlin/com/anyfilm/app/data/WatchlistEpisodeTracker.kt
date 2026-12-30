package com.anyfilm.app.data

/**
 * Tracks the last-seen total episode count per title in [AppStorage] so
 * HomeScreen can show an "EP BARU" badge on watchlist items when newer
 * episodes are available.
 */
object WatchlistEpisodeTracker {
    private const val SEEN_PREFIX = "watchlist_seen_ep_"

    fun seenEpisodeCount(movieId: String): Int {
        if (movieId.isBlank()) return 0
        return AppStorage.getString("$SEEN_PREFIX$movieId")?.toIntOrNull() ?: 0
    }

    fun markSeen(movieId: String, totalEpisodes: Int) {
        if (movieId.isBlank() || totalEpisodes <= 0) return
        AppStorage.putString("$SEEN_PREFIX$movieId", totalEpisodes.toString())
    }

    fun hasNewEpisodes(movieId: String, currentTotalEpisodes: Int): Boolean {
        if (movieId.isBlank() || currentTotalEpisodes <= 0) return false
        val seen = seenEpisodeCount(movieId)
        return seen > 0 && currentTotalEpisodes > seen
    }
}
