package ec.edu.unesum.lumbre.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import ec.edu.unesum.lumbre.R
import ec.edu.unesum.lumbre.sensorStatusText
import ec.edu.unesum.lumbre.data.MediaEntry
import ec.edu.unesum.lumbre.model.Sensor
import ec.edu.unesum.lumbre.model.SensorStatus
import ec.edu.unesum.lumbre.ui.theme.statusCardColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.seconds

private val IMAGE_TIME = 10.seconds

/**
 * Read-only TV layout: media carousel on the left, oversized classroom
 * status grid on the right. No login, add, or delete affordances.
 */
@Composable
fun TvScreen(
    sensors: List<Sensor>,
    isLoading: Boolean,
    isConnected: Boolean,
    mediaEntries: List<MediaEntry>,
    backgroundUri: Uri? = null,
    modifier: Modifier = Modifier,
) {
    if (isLoading) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
  Box(modifier = modifier.fillMaxSize()) {
    if (backgroundUri != null) {
        val bitmap = rememberImageBitmap(backgroundUri)
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Dark veil so photos never fight the foreground; the title sits in
        // a light pill below, so legibility does not depend on the image.
        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)))
    }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(48.dp),
        horizontalArrangement = Arrangement.spacedBy(48.dp),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(MaterialTheme.shapes.large),
        ) {
            MediaCarousel(mediaEntries)
        }
        Column(modifier = Modifier.weight(1.35f).fillMaxHeight()) {
            val titleBlock: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.classroom_status_title),
                        style = MaterialTheme.typography.displaySmall,
                    )
                    if (!isConnected) {
                        Text(
                            text = stringResource(R.string.waiting_connection),
                            style = if (backgroundUri != null) {
                                MaterialTheme.typography.titleMedium
                            } else {
                                MaterialTheme.typography.titleLarge
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = if (backgroundUri != null) 0.dp else 12.dp),
                        )
                    }
                }
            }
            if (backgroundUri != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Box(modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp)) {
                        titleBlock()
                    }
                }
            } else {
                titleBlock()
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 24.dp),
            ) {
                items(sensors, key = { it.id }) { sensor ->
                    TvSensorCard(sensor)
                }
            }
        }
    }
  }
}

@Composable
private fun TvSensorCard(sensor: Sensor) {
    val colors = statusCardColors(sensor.status, androidx.compose.foundation.isSystemInDarkTheme())
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.container, contentColor = colors.content),
        modifier = Modifier.aspectRatio(0.95f),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = sensor.name,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.headlineSmall,
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.content.copy(alpha = 0.18f),
                    contentColor = colors.content,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = sensorStatusText(sensor.status),
                            maxLines = 1,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            ),
                        )
                    }
                }
                val metadata = listOfNotNull(sensor.assignmentLabel, sensor.teacherLabel).joinToString(" · ")
                if (metadata.isNotEmpty()) {
                    Text(
                        text = metadata,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        color = colors.content.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaCarousel(entries: List<MediaEntry>) {
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(entries) {
        if (entries.isEmpty()) index = 0 else if (index >= entries.size) index = 0
    }
    if (entries.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.no_media),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val entry = entries[index % entries.size]
    LaunchedEffect(entry) {
        if (!entry.isVideo) {
            delay(IMAGE_TIME)
            index++
        }
    }
    Crossfade(targetState = entry, label = "media") { current ->
        if (current.isVideo) {
            VideoPlayer(uri = current.uri, onEnded = { index++ })
        } else {
            val bitmap = rememberImageBitmap(current.uri)
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = current.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
            }
        }
    }
}

@Composable
private fun VideoPlayer(uri: Uri, onEnded: () -> Unit) {
    val context = LocalContext.current
    val currentOnEnded by rememberUpdatedState(onEnded)
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(uri))
            volume = 0f
            playWhenReady = true
            prepare()
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) currentOnEnded()
                }
            })
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = false } },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun rememberImageBitmap(uri: Uri): Bitmap? {
    val context = LocalContext.current
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) {
        bitmap = withContext(Dispatchers.IO) { decodeSampledBitmap(context, uri) }
    }
    return bitmap
}

private fun decodeSampledBitmap(context: Context, uri: Uri, reqWidth: Int = 1920, reqHeight: Int = 1080): Bitmap? {
    fun open() = context.contentResolver.openInputStream(uri)
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > reqWidth || bounds.outHeight / sample > reqHeight) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        open()?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (e: Exception) {
        null
    }
}
