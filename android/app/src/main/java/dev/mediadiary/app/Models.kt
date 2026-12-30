package dev.mediadiary.app

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }

@Serializable
data class Me(
    val username: String = "",
    val authenticated: Boolean = false,
    val language: String = "en",
    val modules: List<String> = emptyList(),
    @SerialName("server_modules") val serverModules: List<String> = emptyList(),
    @SerialName("home_module") val homeModule: String = "",
    @SerialName("tmdb_configured") val tmdb: Boolean = false,
    val version: String = "",
) {
    val music get() = "music" in modules
    val video get() = "video" in modules
}

/** The account settings. `language` is empty when it follows the device. */
@Serializable
data class Settings(val language: String = "", val modules: List<String> = emptyList())

// ---- shared ----

@Serializable
data class Range(
    val period: String = "all",
    val anchor: String = "",
    val prev: String = "",
    val next: String = "",
)

/** An entry of a diary, and the tiles made from them. */
@Serializable
data class Event(
    val module: String = "video",
    val id: Long = 0,
    val at: Long = 0,
    val kind: String = "",
    val title: String = "",
    val detail: String = "",
    val album: String = "",
    val link: String = "",
    val image: String = "",
    val source: String = "",
    val series: Boolean = false,
    val season: Int? = null,
    val number: Int? = null,
    val progress: Double? = null,
    val rating: Int = 0,
)

@Serializable
data class EventPage(val events: List<Event> = emptyList(), val next: String = "", val total: Int = 0, val totals: Map<String, Int> = emptyMap())

@Serializable
data class Named(val id: Long = 0, val name: String = "", val listens: Int = 0)

@Serializable
data class MusicDay(
    val listens: Int = 0,
    @SerialName("artist_count") val artistCount: Int = 0,
    val artists: List<Named> = emptyList(),
    val albums: List<Named> = emptyList(),
)

@Serializable
data class Day(val date: String, val music: MusicDay? = null, val watches: List<Event> = emptyList())

@Serializable
data class Journal(val days: List<Day> = emptyList(), val next: String = "")

// ---- movies and TV ----

@Serializable
data class VideoHome(
    val progress: List<Event> = emptyList(),
    val next: List<Event> = emptyList(),
    val watchlist: List<Event> = emptyList(),
    val recent: List<Event> = emptyList(),
    val collection: List<Event> = emptyList(),
    val ratings: List<Event> = emptyList(),
)

@Serializable
data class EpisodeLink(val season: Int = 0, val number: Int = 0, val name: String = "", val date: String = "")

@Serializable
data class ShowProgress(
    val ref: String = "",
    val title: String = "",
    val image: String = "",
    val state: String = "",
    val tracking: String = "",
    val status: String = "",
    val ended: Boolean = false,
    val guide: Boolean = false,
    val stale: Boolean = false,
    @SerialName("caught_up") val caughtUp: Boolean = false,
    val watched: Int = 0,
    val aired: Int = 0,
    val remaining: Int = 0,
    val minutes: Int = 0,
    val unknown: Int = 0,
    val next: EpisodeLink? = null,
    val upcoming: EpisodeLink? = null,
) {
    val watching get() = state == "watching"
    val unfinished get() = watching && remaining > 0
    val done get() = watching && caughtUp
}

/** Whether a title is on the lists. `media` is sent back unchanged to edit them. */
@Serializable
data class TitleState(
    val media: JsonObject = JsonObject(emptyMap()),
    val watchlist: Boolean = false,
    val collection: Boolean = false,
    val rating: Int = 0,
)

@Serializable
data class WatchTime(val id: Long, val at: Long)

@Serializable
data class LocalEpisode(
    val ref: String = "",
    val season: Int = 0,
    val number: Int = 0,
    val name: String = "",
    val media: JsonObject = JsonObject(emptyMap()),
    val plays: Int = 0,
    val watches: List<WatchTime> = emptyList(),
)

@Serializable
data class TitleInfo(
    val entry: Event = Event(),
    val media: JsonObject = JsonObject(emptyMap()),
    val watchlist: Boolean = false,
    val collection: Boolean = false,
    val rating: Int = 0,
    val progress: Double? = null,
    val today: String = "",
    val watches: List<Event> = emptyList(),
    val tracking: String = "",
    val series: TitleState? = null,
    @SerialName("series_title") val seriesTitle: String = "",
    val episodes: List<LocalEpisode> = emptyList(),
)

@Serializable
data class GuideEpisode(
    val id: Long = 0,
    val name: String = "",
    @SerialName("episode_number") val number: Int = 0,
    @SerialName("air_date") val date: String = "",
    val runtime: Int = 0,
)

@Serializable
data class GuideSeason(val number: Int = 0, val name: String = "", val episodes: List<GuideEpisode> = emptyList())

/** What TMDB knows about a title. */
@Serializable
data class Details(
    val id: Long = 0,
    val kind: String = "",
    val title: String = "",
    val year: Int = 0,
    val image: String = "",
    val backdrop: String = "",
    val overview: String = "",
    val runtime: Int = 0,
    val genres: List<String> = emptyList(),
    val episode: String = "",
    val release: String = "",
    val aired: String = "",
    val seasons: List<GuideSeason> = emptyList(),
)

@Serializable
data class Guide(val guide: Details? = null, val stale: Boolean = false)

@Serializable
data class Release(
    val date: String = "",
    val ref: String = "",
    val title: String = "",
    val kind: String = "",
    val image: String = "",
    val season: Int = 0,
    val number: Int = 0,
    val name: String = "",
    val watched: Boolean = false,
)

@Serializable
data class Releases(val events: List<Release> = emptyList(), val pending: List<String> = emptyList(), val month: String = "", val today: String = "")

@Serializable
data class NowWatching(val id: Long = 0, val title: String = "", val detail: String = "", val progress: Double? = null)

/** The entry a finished title has got. */
@Serializable
data class Finished(@SerialName("history_id") val id: Long = 0)

@Serializable
data class Added(val movies: Int = 0, val episodes: Int = 0)

// ---- music ----

@Serializable
data class Totals(
    val listens: Int = 0,
    val artists: Int = 0,
    val albums: Int = 0,
    val tracks: Int = 0,
    val seconds: Long = 0,
    @SerialName("new_artists") val newArtists: Int = 0,
)

@Serializable
data class Overview(val range: Range = Range(), val current: Totals = Totals())

@Serializable
data class Bucket(val from: String = "", val listens: Int = 0)

@Serializable
data class Timeline(val unit: String = "", val buckets: List<Bucket> = emptyList())

@Serializable
data class Ranked(
    val id: Long = 0,
    val rank: Int = 0,
    val name: String = "",
    val title: String = "",
    val artist: String = "",
    @SerialName("artist_id") val artistId: Long = 0,
    @SerialName("album_id") val albumId: Long = 0,
    val plays: Int = 0,
) {
    val label get() = name.ifEmpty { title }
}

@Serializable
data class Top(val range: Range = Range(), val total: Int = 0, val items: List<Ranked> = emptyList())

@Serializable
data class Listen(
    val id: Long = 0,
    @SerialName("listened_at") val at: Long = 0,
    @SerialName("track_id") val trackId: Long = 0,
    val track: String = "",
    @SerialName("artist_id") val artistId: Long = 0,
    val artist: String = "",
    @SerialName("album_id") val albumId: Long = 0,
    val album: String = "",
    val loved: Boolean = false,
)

@Serializable
data class Listens(val listens: List<Listen> = emptyList(), @SerialName("has_more") val more: Boolean = false)

@Serializable
data class NowPlaying(val playing: Listen? = null)

@Serializable
data class MusicItem(
    val id: Long = 0,
    val name: String = "",
    val title: String = "",
    @SerialName("artist_id") val artistId: Long = 0,
    val artist: String = "",
    @SerialName("album_id") val albumId: Long = 0,
    val album: String = "",
    val plays: Int = 0,
    @SerialName("first_listen") val first: Long = 0,
    @SerialName("last_listen") val last: Long = 0,
    val loved: Boolean = false,
)

@Serializable
data class MusicPage(
    val artist: MusicItem? = null,
    val album: MusicItem? = null,
    val track: MusicItem? = null,
    val albums: List<Ranked> = emptyList(),
    val tracks: List<Ranked> = emptyList(),
    val recent: List<Listen> = emptyList(),
)

@Serializable
data class MusicSearch(val artists: List<Ranked> = emptyList(), val albums: List<Ranked> = emptyList(), val tracks: List<Ranked> = emptyList())
