package jukebox.music.data.models

/**
 * One card on the Home feed. YouTube Music mixes songs, albums, playlists and mood
 * buttons in the same shelves, so a card carries both kinds of target.
 */
data class HomeCard(
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String = "",
    /** Set when the card is a song that can be played straight away. */
    val videoId: String = "",
    /** Set for playlist / album / artist cards: where the card opens. */
    val browseId: String = "",
    val params: String = "",
    /** MUSIC_PAGE_TYPE_* when known; consumed by search grouping. */
    val pageType: String = "",
    /** True for YouTube Music podcast episodes so resume progress is tracked. */
    val isPodcastEpisode: Boolean = false,
    /**
     * True when the card is a YouTube *video* (musicVideoType set and not
     * ATV), not a song — the parser drops this flag when it copies a
     * SearchResult into a HomeCard unless it is passed through, which is
     * how videos used to slip into the song-only hero carousel.
     */
    val isVideoSong: Boolean = false
) {
    val isSong: Boolean get() = videoId.isNotBlank()
    /** Playable song (not a video, not a podcast episode) — hero/picks only. */
    val isPlayableSong: Boolean get() = isSong && !isVideoSong && !isPodcastEpisode
}

/** A titled row of cards, e.g. "Trending" or "New albums and singles". */
data class HomeSection(
    val title: String,
    val cards: List<HomeCard>
)

/** A filter chip above the feed. Selecting one reloads the feed with its params. */
data class HomeChip(
    val label: String,
    val params: String
)

data class HomeFeed(
    val chips: List<HomeChip>,
    val sections: List<HomeSection>,
    val continuation: String? = null
)
