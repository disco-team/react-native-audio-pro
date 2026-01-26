package dev.rnap.reactnativeaudiopro

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** A [MediaLibraryService.MediaLibrarySession.Callback] implementation. */
@UnstableApi
open class AudioProMediaLibrarySessionCallback : MediaLibraryService.MediaLibrarySession.Callback {

	// Note: We don't use CommandButtons for next/prev because ICON_NEXT/ICON_PREVIOUS
	// are standard player controls that Media3 intercepts and routes to player methods.
	// Instead, we handle them via AudioProForwardingPlayer.seekToNextMediaItem/seekToPreviousMediaItem

	private val skipForwardButton = CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD)
		.setDisplayName("Skip Forward")
		.setSessionCommand(
			SessionCommand(
				CUSTOM_COMMAND_SKIP_FORWARD,
				Bundle.EMPTY
			)
		)
		.build()

	private val skipBackwardButton = CommandButton.Builder(CommandButton.ICON_SKIP_BACK)
		.setDisplayName("Skip Backward")
		.setSessionCommand(
			SessionCommand(
				CUSTOM_COMMAND_SKIP_BACKWARD,
				Bundle.EMPTY
			)
		)
		.build()

	private fun getCommandButtons(): List<CommandButton> {
		val buttons = mutableListOf<CommandButton>()

		// Only add skip forward/backward when enabled
		// Next/Prev are handled by player commands, not custom command buttons
		if (AudioProController.settingShowSkipControls) {
			buttons.add(skipBackwardButton)
			buttons.add(skipForwardButton)
		}

		return buttons
	}

	companion object {
		private const val CUSTOM_COMMAND_NEXT =
			"dev.rnap.reactnativeaudiopro.NEXT"
		private const val CUSTOM_COMMAND_PREV =
			"dev.rnap.reactnativeaudiopro.PREV"
		private const val CUSTOM_COMMAND_SKIP_FORWARD =
			"dev.rnap.reactnativeaudiopro.SKIP_FORWARD"
		private const val CUSTOM_COMMAND_SKIP_BACKWARD =
			"dev.rnap.reactnativeaudiopro.SKIP_BACKWARD"
	}

	@OptIn(UnstableApi::class) // MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
	val mediaNotificationSessionCommands
		get() = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
			.also { builder ->
				// Only add skip forward/backward custom commands
				// Next/Prev are handled via player commands (COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
				if (AudioProController.settingShowSkipControls) {
					builder.add(SessionCommand(CUSTOM_COMMAND_SKIP_FORWARD, Bundle.EMPTY))
					builder.add(SessionCommand(CUSTOM_COMMAND_SKIP_BACKWARD, Bundle.EMPTY))
				}
			}
			.build()

	@OptIn(UnstableApi::class)
	override fun onConnect(
		session: MediaSession,
		controller: MediaSession.ControllerInfo,
	): MediaSession.ConnectionResult {
		val buttons = getCommandButtons()
		android.util.Log.d("AudioProCallback", "onConnect: Registering ${buttons.size} buttons")
		buttons.forEachIndexed { index, button ->
			android.util.Log.d("AudioProCallback", "  Button $index: icon=${button.icon}, sessionCommand=${button.sessionCommand?.customAction}")
		}

		// Configure available player commands
		val playerCommands = session.player.availableCommands.buildUpon()

		if (AudioProController.settingShowNextPrevControls) {
			// Add all next/prev commands - these will be handled by AudioProForwardingPlayer
			// The notification will call seekToPrevious/seekToNext which we intercept
			playerCommands.add(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
			playerCommands.add(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
			playerCommands.add(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT)
			playerCommands.add(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS)
			android.util.Log.d("AudioProCallback", "Added all SEEK_TO_NEXT/PREVIOUS commands for interception")
		} else {
			playerCommands.remove(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
			playerCommands.remove(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
			playerCommands.remove(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT)
			playerCommands.remove(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS)
		}

		return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
			.setAvailableSessionCommands(mediaNotificationSessionCommands)
			.setAvailablePlayerCommands(playerCommands.build())
			.setMediaButtonPreferences(buttons)
			.build()
	}

	@OptIn(UnstableApi::class) // MediaSession.isMediaNotificationController
	override fun onCustomCommand(
		session: MediaSession,
		controller: MediaSession.ControllerInfo,
		customCommand: SessionCommand,
		args: Bundle,
	): ListenableFuture<SessionResult> {
		android.util.Log.d("AudioProCallback", "onCustomCommand called: ${customCommand.customAction}")

		when (customCommand.customAction) {
			CUSTOM_COMMAND_NEXT -> {
				android.util.Log.d("AudioProCallback", "CUSTOM_COMMAND_NEXT - emitting REMOTE_NEXT")
				AudioProController.emitNext()
				return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
			}

			CUSTOM_COMMAND_PREV -> {
				android.util.Log.d("AudioProCallback", "CUSTOM_COMMAND_PREV - emitting REMOTE_PREV")
				AudioProController.emitPrev()
				return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
			}

			CUSTOM_COMMAND_SKIP_FORWARD -> {
				android.util.Log.d("AudioProCallback", "CUSTOM_COMMAND_SKIP_FORWARD - skipInterval=${AudioProController.settingSkipIntervalMs}")
				CoroutineScope(Dispatchers.Main).launch {
					try {
						AudioProController.seekForward(AudioProController.settingSkipIntervalMs, isRemote = true)
						android.util.Log.d("AudioProCallback", "CUSTOM_COMMAND_SKIP_FORWARD - seek completed")
					} catch (e: Exception) {
						android.util.Log.e("AudioProCallback", "CUSTOM_COMMAND_SKIP_FORWARD - error: ${e.message}", e)
					}
				}
				return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
			}

			CUSTOM_COMMAND_SKIP_BACKWARD -> {
				android.util.Log.d("AudioProCallback", "CUSTOM_COMMAND_SKIP_BACKWARD - skipInterval=${AudioProController.settingSkipIntervalMs}")
				CoroutineScope(Dispatchers.Main).launch {
					try {
						AudioProController.seekBack(AudioProController.settingSkipIntervalMs, isRemote = true)
						android.util.Log.d("AudioProCallback", "CUSTOM_COMMAND_SKIP_BACKWARD - seek completed")
					} catch (e: Exception) {
						android.util.Log.e("AudioProCallback", "CUSTOM_COMMAND_SKIP_BACKWARD - error: ${e.message}", e)
					}
				}
				return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
			}
		}

		android.util.Log.w("AudioProCallback", "onCustomCommand: Unknown command ${customCommand.customAction}")
		return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
	}

	override fun onAddMediaItems(
		mediaSession: MediaSession,
		controller: MediaSession.ControllerInfo,
		mediaItems: List<MediaItem>,
	): ListenableFuture<List<MediaItem>> {
		return Futures.immediateFuture(mediaItems)
	}

}
