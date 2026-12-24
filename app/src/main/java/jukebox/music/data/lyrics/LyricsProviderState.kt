package jukebox.music.data.lyrics

/**
 * What the current track's provider picker already knows without another
 * request (Laya's LyricsProviderState): states are recorded by the
 * automatic lyrics race itself, so opening the picker never re-probes.
 */
enum class LyricsProviderState {
    NOT_FETCHED,
    FETCHING,
    FOUND,
    NOT_FOUND,
}
