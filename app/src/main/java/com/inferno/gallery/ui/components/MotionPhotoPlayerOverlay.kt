package com.inferno.gallery.ui.components

import android.net.Uri
import android.util.Log
import android.view.LayoutInflater
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.inferno.gallery.R
import com.inferno.gallery.ui.theme.MotionTokens
import java.io.File

@OptIn(UnstableApi::class)
@Composable
fun MotionPhotoPlayerOverlay(
    videoFile: File?,
    videoUri: Uri?,
    isPlaying: Boolean,
    isLooping: Boolean,
    modifier: Modifier = Modifier,
    onPlaybackEnded: () -> Unit = {}
) {
    if (videoFile == null && videoUri == null) return

    val context = LocalContext.current
    val targetUri = remember(videoFile, videoUri) {
        if (videoFile != null) Uri.fromFile(videoFile) else videoUri!!
    }

    val exoPlayer = remember(targetUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(targetUri))
            repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            volume = 0.85f
            prepare()
            playWhenReady = false
        }
    }

    LaunchedEffect(isLooping) {
        exoPlayer.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0)
            }
            exoPlayer.play()
        } else {
            exoPlayer.pause()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                val motionTrack = findMotionTrack(tracks) ?: return
                if (motionTrack.isSelected) return
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                    .setOverrideForType(TrackSelectionOverride(motionTrack.mediaTrackGroup, 0))
                    .build()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED && !isLooping) {
                    onPlaybackEnded()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("MotionPhotoPlayer", "Failed to play motion photo video", error)
                onPlaybackEnded()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    AnimatedVisibility(
        visible = isPlaying,
        enter = fadeIn(MotionTokens.fastEffectsSpec()),
        exit = fadeOut(MotionTokens.fastEffectsSpec()),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.view_motion_player, null, false) as PlayerView).apply {
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Pixel motion photos carry a second, larger video track holding a single still frame, which
 * ExoPlayer prefers for its resolution. The moving clip is the one with the highest frame rate.
 */
@OptIn(UnstableApi::class)
internal fun findMotionTrack(tracks: Tracks): Tracks.Group? =
    tracks.groups
        .filter { it.type == C.TRACK_TYPE_VIDEO && it.isTrackSupported(0) }
        .maxByOrNull { it.getTrackFormat(0).frameRate }
