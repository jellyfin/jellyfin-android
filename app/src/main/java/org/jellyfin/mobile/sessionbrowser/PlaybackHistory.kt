package org.jellyfin.mobile.sessionbrowser

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Handler
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.random.Random

/** The last queue played by the library service. Stream URLs are resolved again on playback. */
class PlaybackHistory(
    private val player: ExoPlayer,
    private val preferences: SharedPreferences,
    private val currentAccount: () -> String?,
) : Player.Listener {
    @Serializable
    private data class Track(
        val id: String,
        val title: String?,
        val artist: String?,
        val album: String?,
        val artworkUri: String? = null,
    ) {
        constructor(item: MediaItem) : this(
            item.mediaId,
            item.mediaMetadata.title?.toString(),
            item.mediaMetadata.artist?.toString(),
            item.mediaMetadata.albumTitle?.toString(),
            item.mediaMetadata.artworkUri?.toString(),
        )

        fun toMediaItem(artwork: (Uri) -> Uri? = { it }): MediaItem = MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUri?.toUri()?.let(artwork))
                    .setIsPlayable(true)
                    .build(),
            )
            .build()
    }

    @Serializable
    private data class Queue(val tracks: List<Track>, val shuffleOrder: List<Int>)

    private data class Snapshot(
        val queue: Queue,
        val index: Int,
        val position: Long,
        val shuffle: Boolean,
        val repeat: Int,
    )

    private val handler = Handler(player.applicationLooper)
    private val checkpoint = Runnable { save() }
    private var queueChanged = false
    private var savedActiveQueue = false
    private var restoring: Queue? = null
    private var closed = false

    init {
        player.addListener(this)
    }

    val account: String? get() = currentAccount()
    private val MediaItem.account: String? get() = (localConfiguration?.tag as? PlaybackTag)?.account

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
        queueChanged = true
        val queue = restoring ?: return
        restoring = null
        // ExoPlayer accepts a shuffle order only after Media3 has installed the matching queue.
        if (queue.tracks.size == player.mediaItemCount &&
            queue.tracks.indices.all { queue.tracks[it].id == player.getMediaItemAt(it).mediaId }
        ) {
            player.setShuffleOrder(DefaultShuffleOrder(queue.shuffleOrder.toIntArray(), Random.nextLong()))
        }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (queueChanged || events.containsAny(
                Player.EVENT_POSITION_DISCONTINUITY,
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_REPEAT_MODE_CHANGED,
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
            )
        ) {
            save()
        }
    }

    private fun save() {
        handler.removeCallbacks(checkpoint)
        val account = currentAccount() ?: return
        if (player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            // Keep the saved queue until this player has its own.
            if (savedActiveQueue) clearIfOwned(account)
            return
        }
        if (player.currentMediaItem?.account != account) return

        val writeQueue = queueChanged || !savedActiveQueue
        val indices = 0 until player.mediaItemCount
        if (writeQueue && indices.any { player.getMediaItemAt(it).account != account }) {
            clearIfOwned(account)
            return
        }
        preferences.edit {
            if (writeQueue) {
                val tracks = List(player.mediaItemCount) { Track(player.getMediaItemAt(it)) }
                val order = player.shuffleOrder
                val shuffleOrder = generateSequence(order.firstIndex, order::getNextIndex)
                    .takeWhile { it != C.INDEX_UNSET }
                    .toList()
                putString("queue", Json.encodeToString(Queue(tracks, shuffleOrder)))
                putString("account", account)
            }
            putInt("index", player.currentMediaItemIndex)
            putLong("position", player.contentPosition)
            putBoolean("shuffle", player.shuffleModeEnabled)
            putInt("repeat", player.repeatMode)
        }
        savedActiveQueue = true
        queueChanged = false
        if (player.isPlaying) handler.postDelayed(checkpoint, CHECKPOINT_INTERVAL_MS)
    }

    private fun clearIfOwned(account: String) {
        if (preferences.getString("account", null) == account) preferences.edit { clear() }
        savedActiveQueue = false
    }

    suspend fun resume(
        isForPlayback: Boolean,
        cardArtwork: (Uri) -> Uri?,
        resolve: (MediaItem, Boolean) -> MediaItem?,
    ): MediaItemsWithStartPosition? {
        val account = currentAccount() ?: return null
        val restored = withContext(Dispatchers.IO) {
            val saved = readSnapshot(preferences, account) ?: return@withContext null
            val items = if (isForPlayback) {
                saved.queue.tracks.mapIndexed { index, track ->
                    resolve(track.toMediaItem(), index == saved.index) ?: return@withContext null
                }
            } else {
                listOf(saved.queue.tracks[saved.index].toMediaItem(cardArtwork))
            }
            saved to MediaItemsWithStartPosition(items, if (isForPlayback) saved.index else 0, saved.position)
        }
        if (closed) return null
        // Throw so Media3 plays the new queue. An empty result would clear it.
        check(!isForPlayback || player.mediaItemCount == 0) { "Playback already has a queue" }
        val (snapshot, result) = restored ?: return null
        if (account != currentAccount()) return null
        if (isForPlayback) {
            restoring = snapshot.queue
            player.shuffleModeEnabled = snapshot.shuffle
            player.repeatMode = snapshot.repeat
        }
        return result
    }

    fun close() {
        closed = true
        save()
        handler.removeCallbacks(checkpoint)
        player.removeListener(this)
    }

    internal companion object {
        private const val CHECKPOINT_INTERVAL_MS = 15_000L

        fun preferences(context: Context): SharedPreferences =
            context.getSharedPreferences("library_playback", Context.MODE_PRIVATE)

        fun canResume(context: Context, account: String): Boolean =
            readSnapshot(preferences(context), account)?.queue?.tracks?.all { it.id.toLibraryItemId() != null } == true

        private fun readSnapshot(preferences: SharedPreferences, account: String): Snapshot? {
            val values = preferences.all
            if (values["account"] != account) return null
            val json = values["queue"] as? String ?: return null
            val queue = try {
                Json.decodeFromString<Queue>(json)
            } catch (_: IllegalArgumentException) {
                return null
            }
            val index = values["index"] as? Int ?: C.INDEX_UNSET
            val repeat = values["repeat"] as? Int ?: Player.REPEAT_MODE_OFF
            if (index !in queue.tracks.indices || repeat !in Player.REPEAT_MODE_OFF..Player.REPEAT_MODE_ALL) return null
            if (queue.shuffleOrder.sorted() != queue.tracks.indices.toList()) return null
            val position = (values["position"] as? Long ?: 0).coerceAtLeast(0)
            return Snapshot(queue, index, position, values["shuffle"] == true, repeat)
        }
    }
}
