package id.hpdealfinder.ui.components

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import id.hpdealfinder.ui.theme.LocalMallHuntColors

@Composable
fun ThreadsAuthorAvatar(
    avatarUrl: String?,
    handle: String,
    size: Dp = 38.dp,
    modifier: Modifier = Modifier
) {
    val cleanHandle = handle.removePrefix("@").trim().ifBlank { "T" }
    val initial = cleanHandle.first().uppercaseChar().toString()
    val context = LocalContext.current

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.5.dp, LocalMallHuntColors.current.hairline),
        modifier = modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!avatarUrl.isNullOrBlank()) {
                val req = remember(avatarUrl) {
                    ImageRequest.Builder(context)
                        .data(avatarUrl)
                        .size(120, 120)
                        .precision(Precision.INEXACT)
                        .crossfade(false)
                        .addHeader("Referer", "https://www.threads.com/")
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = "Foto profil $handle",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
fun PromoMediaPreview(
    imageUrls: List<String>,
    videoUrl: String?,
    promoId: String,
    mediaHeight: Dp = 210.dp,
    allowInlineVideoToggle: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (imageUrls.isEmpty() && videoUrl.isNullOrBlank()) return

    var isPlayingVideo by remember(promoId, videoUrl) {
        mutableStateOf(!allowInlineVideoToggle && !videoUrl.isNullOrBlank())
    }
    val semantic = LocalMallHuntColors.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!videoUrl.isNullOrBlank() && isPlayingVideo) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(mediaHeight + 20.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black)
                    .testTag("video_player_$promoId")
            ) {
                PromoVideoPlayer(
                    videoUrl = videoUrl,
                    modifier = Modifier.fillMaxSize()
                )
                if (allowInlineVideoToggle) {
                    Surface(
                        onClick = { isPlayingVideo = false },
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Tutup Video",
                            tint = Color.White,
                            modifier = Modifier
                                .padding(6.dp)
                                .size(18.dp)
                        )
                    }
                }
            }
        } else if (!videoUrl.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.5.dp, semantic.hairline),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(mediaHeight)
                    .clickable { isPlayingVideo = true }
                    .testTag("video_poster_$promoId")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val poster = imageUrls.firstOrNull()
                    if (poster != null) {
                        ThreadsAsyncImage(
                            url = poster,
                            contentDescription = "Thumbnail video Threads",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f))
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .size(52.dp)
                            .align(Alignment.Center)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Putar Video Threads",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.62f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Video",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        val displayImages = if (!videoUrl.isNullOrBlank() && !isPlayingVideo && imageUrls.size <= 1) {
            emptyList()
        } else {
            imageUrls
        }

        if (displayImages.size == 1) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.5.dp, semantic.hairline),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(mediaHeight)
                    .testTag("promo_image_single_$promoId")
            ) {
                ThreadsAsyncImage(
                    url = displayImages.first(),
                    contentDescription = "Gambar postingan Threads",
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else if (displayImages.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("promo_image_carousel_$promoId")
            ) {
                itemsIndexed(displayImages) { idx, imgUrl ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.5.dp, semantic.hairline),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .width(235.dp)
                            .height(mediaHeight)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            ThreadsAsyncImage(
                                url = imgUrl,
                                contentDescription = "Gambar ${idx + 1} dari ${displayImages.size}",
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Collections,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "${idx + 1}/${displayImages.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreadsAsyncImage(
    url: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val request = remember(url) {
        ImageRequest.Builder(context)
            .data(url)
            .size(720, 540)
            .precision(Precision.INEXACT)
            .crossfade(120)
            .addHeader("Referer", "https://www.threads.com/")
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)
    )
}

@OptIn(UnstableApi::class)
@Composable
fun PromoVideoPlayer(
    videoUrl: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var playerError by remember(videoUrl) { mutableStateOf(false) }

    val exoPlayer = remember(videoUrl) {
        runCatching {
            ExoPlayer.Builder(context).build().apply {
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        playerError = true
                    }
                })
                setMediaItem(MediaItem.fromUri(videoUrl))
                prepare()
                playWhenReady = true
            }
        }.getOrElse {
            playerError = true
            null
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            runCatching { exoPlayer?.release() }
        }
    }

    if (playerError || exoPlayer == null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.background(Color.Black)
        ) {
            Text(
                text = "Video tidak dapat diputar di perangkat ini",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White
            )
        }
        return
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = true
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { view ->
            view.player = exoPlayer
        },
        modifier = modifier
    )
}
