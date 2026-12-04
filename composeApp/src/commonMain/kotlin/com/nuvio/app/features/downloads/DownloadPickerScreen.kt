package com.nuvio.app.features.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import com.nuvio.app.core.ui.NuvioAsyncImage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.debrid.toastMessage
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamLaunch
import com.nuvio.app.features.streams.StreamsRepository
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Lets the info page hand a title to the download picker without threading a callback through
 * every layout. MainAppContent sets [openPicker] / [openDownloads]; null means "not available".
 */
object DownloadNavigation {
    var openPicker: ((StreamLaunch) -> Unit)? = null
    var openDownloads: (() -> Unit)? = null
}

/** One stream the user can save to disk, with what we know about its file. */
internal data class DownloadOption(
    val stream: StreamItem,
    val provider: String,
    val qualityP: Int?,
    val sizeBytes: Long?,
)

// "(?!\s*/\s*s)": "0.18 MB/s" is a speed, not a file size.
private val SIZE_REGEX = Regex("""(?i)(\d+(?:[.,]\d+)?)\s*(TB|TiB|GB|GiB|MB|MiB|KB|KiB)\b(?!\s*/\s*s)""")
private const val MIN_FILE_BYTES = 20L * 1024 * 1024
private val QUALITY_REGEX = Regex("""(?i)\b(4320|2160|1440|1080|720|576|540|480|360|240)p\b""")
private val VIDEO_FILE_REGEX = Regex("""(?i)\.(mkv|mp4|m4v|avi|webm|mov)(?:[?#]|$)""")
private val NOT_A_FILE_TYPES = setOf("hls", "m3u8", "dash", "mpd", "external", "youtube", "torrent", "magnet")

internal fun parseSizeBytes(text: String): Long? =
    // First plausible file size: anything under 20 MB (subtitle sizes, bitrates) is skipped.
    SIZE_REGEX.findAll(text).firstNotNullOfOrNull { m ->
        val value = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@firstNotNullOfOrNull null
        val unit = when (m.groupValues[2].uppercase()) {
            "TB", "TIB" -> 1024.0 * 1024 * 1024 * 1024
            "GB", "GIB" -> 1024.0 * 1024 * 1024
            "MB", "MIB" -> 1024.0 * 1024
            else -> 1024.0
        }
        (value * unit).toLong().takeIf { it >= MIN_FILE_BYTES }
    }

internal fun parseQualityP(text: String): Int? {
    QUALITY_REGEX.find(text)?.let { return it.groupValues[1].toInt() }
    return when {
        Regex("""(?i)\b(4k|uhd)\b""").containsMatchIn(text) -> 2160
        Regex("""(?i)\bfhd\b""").containsMatchIn(text) -> 1080
        else -> null
    }
}

/**
 * Only real files can be saved: HLS/DASH playlists, site players, torrents and links that still
 * need resolving are left out. Debrid links count when the user's debrid can turn them into files.
 */
internal fun StreamItem.toDownloadOption(): DownloadOption? {
    if (shouldOpenExternally) return null
    val text = listOfNotNull(name, title, description).joinToString(" ")
    val size = behaviorHints.videoSize?.takeIf { it > 0 } ?: parseSizeBytes(description.orEmpty()) ?: parseSizeBytes(text)
    val option = DownloadOption(
        stream = this,
        provider = addonName,
        qualityP = parseQualityP(text),
        sizeBytes = size,
    )
    if (DirectDebridPlaybackResolver.shouldResolveToPlayableStream(this)) return option
    if (clientResolve != null) return null
    val url = playableDirectUrl?.trim() ?: return null
    val lower = url.lowercase()
    if (!lower.startsWith("https://") && !lower.startsWith("http://")) return null
    if (".m3u8" in lower || ".mpd" in lower || ".torrent" in lower) return null
    if (streamType != null && streamType in NOT_A_FILE_TYPES) return null
    // Without a known size or a video file name we can't tell a file from a playlist: leave it out.
    if (size == null && !VIDEO_FILE_REGEX.containsMatchIn(url)) return null
    return option
}

/** Smallest file first (like Netflix's "Standard" download); same size -> higher quality first. */
internal fun List<DownloadOption>.sortedForDownload(): List<DownloadOption> =
    sortedWith(
        compareBy<DownloadOption> { it.sizeBytes == null }
            .thenBy { it.sizeBytes ?: Long.MAX_VALUE }
            .thenByDescending { it.qualityP ?: 0 },
    )

internal fun formatDownloadSize(bytes: Long): String {
    val gb = bytes / (1024.0 * 1024 * 1024)
    if (gb >= 1) return ((gb * 100).roundToInt() / 100.0).toString() + " GB"
    val mb = bytes / (1024.0 * 1024)
    return mb.roundToInt().toString() + " MB"
}

private fun qualityLabel(p: Int?): String = when {
    p == null -> "Unknown quality"
    p >= 2160 -> "4K (2160p)"
    else -> "${p}p"
}

@Composable
fun DownloadPickerScreen(
    launch: StreamLaunch,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by StreamsRepository.uiState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var selectedProvider by rememberSaveable(launch.videoId) { mutableStateOf<String?>(null) }

    LaunchedEffect(launch.type, launch.videoId, launch.seasonNumber, launch.episodeNumber) {
        StreamsRepository.load(
            type = launch.type,
            videoId = launch.videoId,
            parentMetaId = launch.parentMetaId,
            title = launch.title,
            season = launch.seasonNumber,
            episode = launch.episodeNumber,
            manualSelection = true,
        )
    }

    val allOptions = remember(uiState.groups) {
        uiState.groups.flatMap { group -> group.streams.mapNotNull { it.toDownloadOption() } }
            .distinctBy { it.stream.playableDirectUrl ?: it.stream.streamLabel + it.provider }
            // Mirrors of the same file (same provider, size and quality) are one choice for the user.
            .distinctBy { if (it.sizeBytes != null) "${it.provider}|${it.sizeBytes}|${it.qualityP}" else it.stream.playableDirectUrl ?: it.stream.streamLabel }
    }
    val providers = remember(allOptions) {
        allOptions.groupingBy { it.provider }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    }
    val shown = remember(allOptions, selectedProvider) {
        allOptions.filter { selectedProvider == null || it.provider == selectedProvider }.sortedForDownload()
    }
    val deferred = StreamsRepository.deferredCount("movies", uiState) + StreamsRepository.deferredCount("anime", uiState)
    val queued = remember(launch.videoId) { mutableStateListOf<String>() }
    // The player checks the fastest providers first; the best download sources (full files with
    // sizes) are mostly in the later groups, so the picker asks every provider straight away.
    LaunchedEffect(deferred) {
        if (deferred > 0) {
            if (StreamsRepository.deferredCount("movies", uiState) > 0) StreamsRepository.loadMoreProviders("movies")
            if (StreamsRepository.deferredCount("anime", uiState) > 0) StreamsRepository.loadMoreProviders("anime")
        }
    }
    val heading = buildString {
        append(launch.title)
        if (launch.seasonNumber != null && launch.episodeNumber != null) {
            append(" · S").append(launch.seasonNumber).append(" E").append(launch.episodeNumber)
        }
    }

    val enqueue: (StreamItem) -> Unit = enqueue@{ stream ->
        // One tap, one download: a second tap on a queued (or still resolving) row does nothing.
        val key = stream.playableDirectUrl ?: stream.streamLabel
        if (key in queued) return@enqueue
        queued.add(key)
        scope.launch {
            val target = if (DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream)) {
                when (val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(
                    stream = stream,
                    season = launch.seasonNumber,
                    episode = launch.episodeNumber,
                )) {
                    is DirectDebridPlayableResult.Success -> resolved.stream
                    else -> {
                        resolved.toastMessage()?.let(NuvioToastController::show)
                        null
                    }
                }
            } else {
                stream
            }
            if (target != null) {
                val result = DownloadsRepository.enqueueFromStream(
                    contentType = launch.type,
                    videoId = launch.videoId,
                    parentMetaId = launch.parentMetaId ?: launch.videoId,
                    parentMetaType = launch.parentMetaType ?: launch.type,
                    title = launch.title,
                    logo = launch.logo,
                    poster = launch.poster,
                    background = launch.background,
                    seasonNumber = launch.seasonNumber,
                    episodeNumber = launch.episodeNumber,
                    episodeTitle = launch.episodeTitle,
                    episodeThumbnail = launch.episodeThumbnail,
                    stream = target,
                )
                NuvioToastController.show(result.toastMessage())
            } else {
                queued.remove(key)
            }
        }
    }

    val bg = MaterialTheme.colorScheme.background
    val artwork = launch.background ?: launch.episodeThumbnail ?: launch.poster
    // No Surface above this screen, so set the text colour here or it defaults to black on black.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    Box(modifier = modifier.fillMaxSize().background(bg)) {
    // The title's artwork behind the list, faded like the info page's hero.
    if (artwork != null) {
        NuvioAsyncImage(
            model = artwork,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alpha = 0.55f,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to bg, 0.45f to bg.copy(alpha = 0.85f), 1f to bg.copy(alpha = 0.35f),
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Transparent, 0.6f to bg.copy(alpha = 0.6f), 1f to bg),
            ),
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                val logo = launch.logo?.takeIf { it.isNotBlank() }
                if (logo != null) {
                    NuvioAsyncImage(
                        model = logo,
                        contentDescription = launch.title,
                        modifier = Modifier.height(48.dp).widthIn(max = 280.dp),
                        alignment = Alignment.CenterStart,
                        contentScale = ContentScale.Fit,
                    )
                }
                Text("Download", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    heading,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DownloadNavigation.openDownloads?.let { open ->
                TextButton(onClick = open) { Text("My downloads") }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ProviderChip("All (${allOptions.size})", selectedProvider == null) { selectedProvider = null }
            providers.forEach { (name, count) ->
                ProviderChip("$name ($count)", selectedProvider == name) { selectedProvider = name }
            }
        }
        Spacer(Modifier.size(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (shown.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        if (uiState.isAnyLoading) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(12.dp))
                                Text("Finding files you can download…")
                            }
                        } else {
                            Text(
                                "No downloadable files from these providers. Streams that only play online (HLS) can't be saved.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(shown) { option ->
                DownloadOptionRow(
                    option = option,
                    queued = (option.stream.playableDirectUrl ?: option.stream.streamLabel) in queued,
                    onClick = { enqueue(option.stream) },
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (uiState.isAnyLoading && shown.isNotEmpty()) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Still checking providers…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                    if (deferred > 0) {
                        Spacer(Modifier.width(12.dp))
                        TextButton(onClick = {
                            if (StreamsRepository.deferredCount("movies", uiState) > 0) StreamsRepository.loadMoreProviders("movies")
                            if (StreamsRepository.deferredCount("anime", uiState) > 0) StreamsRepository.loadMoreProviders("anime")
                        }) { Text("Load more providers ($deferred)") }
                    }
                }
            }
        }
    }
    }
    }
}

@Composable
private fun ProviderChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) colors.onBackground else colors.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            color = if (selected) colors.background else colors.onSurfaceVariant,
            fontSize = 13.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun DownloadOptionRow(option: DownloadOption, queued: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .widthIn(max = 900.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface.copy(alpha = 0.62f))
            .border(1.dp, colors.outline.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(qualityLabel(option.qualityP), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(
                    "  ·  " + (option.sizeBytes?.let(::formatDownloadSize) ?: "Size unknown"),
                    fontSize = 15.sp,
                    color = colors.onSurfaceVariant,
                )
            }
            Text(
                option.provider + " · " + option.stream.streamLabel,
                fontSize = 12.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            if (queued) Icons.Rounded.Check else Icons.Rounded.Download,
            contentDescription = if (queued) "Queued" else "Download",
            tint = if (queued) colors.primary else colors.onSurface,
        )
    }
}
