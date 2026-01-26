package dev.rnap.reactnativeaudiopro

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player

/**
 * A ForwardingPlayer that intercepts next/previous media item commands from notifications.
 *
 * When next/prev controls are enabled:
 * 1. hasNextMediaItem() and hasPreviousMediaItem() always return true so buttons appear
 * 2. seekToNextMediaItem() and seekToPreviousMediaItem() emit REMOTE events instead of seeking
 *
 * This allows JavaScript to handle track changes while still responding to notification buttons.
 */
class AudioProForwardingPlayer(player: Player) : ForwardingPlayer(player) {

	init {
		android.util.Log.d("AudioProForwardingPlayer", "AudioProForwardingPlayer created, settingShowNextPrevControls=${AudioProController.settingShowNextPrevControls}")
	}

	override fun getAvailableCommands(): Player.Commands {
		// Get the default commands from the wrapped player
		val commands = super.getAvailableCommands().buildUpon()

		// Ensure SEEK_TO_NEXT_MEDIA_ITEM and SEEK_TO_PREVIOUS_MEDIA_ITEM are included when enabled
		// Note: This method is called frequently by Media3 (~5-10 times/sec) to keep UI in sync
		if (AudioProController.settingShowNextPrevControls) {
			commands.add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
			commands.add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
		}

		return commands.build()
	}

	override fun seekToNextMediaItem() {
		// Intercept next button press and emit REMOTE_NEXT event
		android.util.Log.d("AudioProForwardingPlayer", "seekToNextMediaItem() called - emitting REMOTE_NEXT")
		AudioProController.emitNext("seekToNextMediaItem from notification")
		// Do NOT call super - we handle track changes in JavaScript
	}

	override fun seekToNext() {
		// Intercept next button press (alternative method) and emit REMOTE_NEXT event
		android.util.Log.d("AudioProForwardingPlayer", "seekToNext() called - emitting REMOTE_NEXT")
		AudioProController.emitNext("seekToNext from notification")
		// Do NOT call super - we handle track changes in JavaScript
	}

	override fun seekToPreviousMediaItem() {
		// Intercept previous button press and emit REMOTE_PREV event
		android.util.Log.d("AudioProForwardingPlayer", "seekToPreviousMediaItem() called - emitting REMOTE_PREV")
		AudioProController.emitPrev("seekToPreviousMediaItem from notification")
		// Do NOT call super - we handle track changes in JavaScript
	}

	override fun seekToPrevious() {
		// Intercept previous button press (context-aware version) and emit REMOTE_PREV event
		android.util.Log.d("AudioProForwardingPlayer", "seekToPrevious() called - emitting REMOTE_PREV")
		AudioProController.emitPrev("seekToPrevious from notification")
		// Do NOT call super - we handle track changes in JavaScript
	}

	override fun seekTo(positionMs: Long) {
		// Intercept seek from notification scrubbing to track it properly
		android.util.Log.d("AudioProForwardingPlayer", "seekTo($positionMs) called from notification scrubbing")
		// Mark this seek as remote so onPositionDiscontinuity can track it
		AudioProController.markRemoteSeek(positionMs)
		// Call super to let ExoPlayer handle the actual seek
		super.seekTo(positionMs)
	}

	override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
		// Intercept seek from notification scrubbing (with media item index)
		android.util.Log.d("AudioProForwardingPlayer", "seekTo(mediaItemIndex=$mediaItemIndex, positionMs=$positionMs) called from notification scrubbing")
		// Mark this seek as remote so onPositionDiscontinuity can track it
		AudioProController.markRemoteSeek(positionMs)
		// Call super to let ExoPlayer handle the actual seek
		super.seekTo(mediaItemIndex, positionMs)
	}
}
