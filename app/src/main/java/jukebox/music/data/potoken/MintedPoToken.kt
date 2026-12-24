package jukebox.music.data.potoken

/** Tokens minted by [PoTokenGenerator]: session-bound streaming token and
 *  player-request token (identical for WEB_REMIX, per content binding). */
data class MintedPoToken(
    val playerRequestPoToken: String,
    val streamingDataPoToken: String
)
