package vn.kozu.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder

@OptIn(UnstableApi::class)
internal class QueueShuffle {
    private var player: ExoPlayer? = null
    private var original: List<String> = emptyList()

    private val listener =
        object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                if (shuffleModeEnabled) shuffle() else restore()
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                align()
            }
        }

    fun attach(next: ExoPlayer) {
        player?.removeListener(listener)
        player = next
        next.addListener(listener)
        align()
    }

    private fun shuffle() {
        val player = player ?: return
        val count = player.mediaItemCount
        if (count < 2) return
        val items = List(count) { player.getMediaItemAt(it) }
        original = items.map { it.mediaId }
        val current = player.currentMediaItemIndex.coerceIn(0, count - 1)
        val rest = items.filterIndexed { index, _ -> index != current }.shuffled()
        if (current > 0) player.removeMediaItems(0, current)
        player.replaceMediaItems(1, player.mediaItemCount, rest)
        align()
    }

    private fun restore() {
        val player = player ?: return
        val count = player.mediaItemCount
        if (count < 2 || original.isEmpty()) return
        val rank = HashMap<String, Int>(original.size)
        original.forEachIndexed { index, id -> rank.putIfAbsent(id, index) }
        original = emptyList()
        val current = player.currentMediaItemIndex.coerceIn(0, count - 1)
        val items = List(count) { player.getMediaItemAt(it) }
        val sorted = items.withIndex().sortedBy { rank[it.value.mediaId] ?: Int.MAX_VALUE }
        val target = sorted.indexOfFirst { it.index == current }
        player.replaceMediaItems(current + 1, count, sorted.drop(target + 1).map { it.value })
        player.replaceMediaItems(0, current, sorted.take(target).map { it.value })
    }

    private fun align() {
        val player = player ?: return
        val count = player.mediaItemCount
        if (!player.shuffleModeEnabled || count == 0 || isSequential(player.currentTimeline)) return
        player.setShuffleOrder(DefaultShuffleOrder(IntArray(count) { it }, 0L))
    }

    private fun isSequential(timeline: Timeline): Boolean {
        var index = timeline.getFirstWindowIndex(true)
        var expected = 0
        while (index != C.INDEX_UNSET) {
            if (index != expected++) return false
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
        }
        return true
    }
}
