package com.example.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.CameraGalleryItem
import com.example.model.CameraUiState
import com.example.model.GalleryFilter
import com.example.model.GallerySource
import com.example.model.LocalMediaItem
import com.example.model.MediaKind
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TactileDeckCard
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.ControlHousing
import com.example.ui.theme.DeepGlassScrim
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MachinedDeck
import com.example.ui.theme.MatteObsidian
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson
import com.example.usb.FrameAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun GalleryScreen(
    uiState: CameraUiState,
    onSelectSource: (GallerySource) -> Unit,
    onRefreshSd: () -> Unit,
    onRefreshLocal: () -> Unit,
    onSelectFilter: (GalleryFilter) -> Unit,
    onSelectItem: (CameraGalleryItem?) -> Unit,
    onSelectLocalItem: (LocalMediaItem?) -> Unit,
    onDownloadItem: (CameraGalleryItem) -> Unit,
    onOpenLinkScreen: () -> Unit,
) {
    LaunchedEffect(uiState.gallerySource, uiState.isConnected) {
        if (uiState.gallerySource == GallerySource.SD_CARD && uiState.isConnected && uiState.galleryItems.isEmpty() && !uiState.galleryLoading) {
            onRefreshSd()
        } else if (uiState.gallerySource == GallerySource.RECORDED && uiState.localMediaItems.isEmpty() && !uiState.localMediaLoading) {
            onRefreshLocal()
        }
    }

    val filteredSd = remember(uiState.galleryItems, uiState.galleryFilter) {
        when (uiState.galleryFilter) {
            GalleryFilter.ALL -> uiState.galleryItems
            GalleryFilter.JPEG -> uiState.galleryItems.filter { it.mediaKind == MediaKind.JPEG }
            GalleryFilter.RAW -> uiState.galleryItems.filter { it.mediaKind == MediaKind.RAW }
            GalleryFilter.VIDEO -> uiState.galleryItems.filter { it.mediaKind == MediaKind.VIDEO }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MatteObsidian)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
        ) {
            SectionHeaderRow(
                title = if (uiState.gallerySource == GallerySource.SD_CARD) "SD Card Gallery" else "Recorded Clips & Photos",
                subtitle = when (uiState.gallerySource) {
                    GallerySource.SD_CARD -> if (uiState.isConnected) {
                        "${uiState.galleryItems.size} file(s) • tap to preview full photo or download clip"
                    } else {
                        "Connect camera via USB-C to browse SD card"
                    }
                    GallerySource.RECORDED -> "${uiState.localMediaItems.size} saved item(s) in Movies / Pictures › RP Tether"
                },
                trailing = {
                    IconButton(
                        onClick = {
                            if (uiState.gallerySource == GallerySource.SD_CARD) onRefreshSd() else onRefreshLocal()
                        },
                        modifier = Modifier.testTag("btn_refresh_gallery"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh Media",
                            tint = OpticalWhite,
                        )
                    }
                },
            )

            Spacer(modifier = Modifier.height(6.dp))

            // Source switcher + SD filter chips in one sleek row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GallerySource.entries.forEach { source ->
                    val selected = source == uiState.gallerySource
                    Surface(
                        modifier = Modifier
                            .testTag("src_${source.name.lowercase()}")
                            .minimumInteractiveComponentSize()
                            .height(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectSource(source) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) TallyCrimson.copy(alpha = 0.22f) else MachinedDeck,
                        border = BorderStroke(1.dp, if (selected) TallyCrimson else HairlineBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = if (source == GallerySource.SD_CARD) Icons.Rounded.SdCard else Icons.Rounded.VideoLibrary,
                                contentDescription = source.label,
                                tint = if (selected) TallyCrimson else EtchedSilver,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = source.label,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.sp,
                                color = if (selected) OpticalWhite else EtchedSilver,
                            )
                        }
                    }
                }

                if (uiState.gallerySource == GallerySource.SD_CARD) {
                    Spacer(modifier = Modifier.width(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(GalleryFilter.entries) { filter ->
                            val selected = filter == uiState.galleryFilter
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectFilter(filter) },
                                label = { Text(filter.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ExposureAmber.copy(alpha = 0.2f),
                                    selectedLabelColor = ExposureAmber,
                                    containerColor = MachinedDeck,
                                    labelColor = EtchedSilver,
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = HairlineBorder,
                                    selectedBorderColor = ExposureAmber,
                                ),
                                modifier = Modifier.testTag("filter_${filter.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (uiState.gallerySource) {
                GallerySource.SD_CARD -> SdCardGalleryContent(
                    uiState = uiState,
                    filtered = filteredSd,
                    onSelectItem = onSelectItem,
                    onOpenLinkScreen = onOpenLinkScreen,
                )
                GallerySource.RECORDED -> LocalMediaGalleryContent(
                    items = uiState.localMediaItems,
                    loading = uiState.localMediaLoading,
                    onSelectLocal = onSelectLocalItem,
                )
            }
        }
    }

    val selectedSd = uiState.selectedGalleryItem
    if (selectedSd != null) {
        val currentIdx = filteredSd.indexOfFirst { it.objectHandle == selectedSd.objectHandle }
        SdPreviewDialog(
            item = selectedSd,
            canPrev = currentIdx > 0,
            canNext = currentIdx >= 0 && currentIdx < filteredSd.lastIndex,
            onPrev = { if (currentIdx > 0) onSelectItem(filteredSd[currentIdx - 1]) },
            onNext = { if (currentIdx in 0 until filteredSd.lastIndex) onSelectItem(filteredSd[currentIdx + 1]) },
            onDismiss = { onSelectItem(null) },
            onDownload = { onDownloadItem(selectedSd) },
        )
    }

    val selectedLocal = uiState.selectedLocalMedia
    if (selectedLocal != null) {
        val currentIdx = uiState.localMediaItems.indexOfFirst { it.uriString == selectedLocal.uriString }
        LocalMediaPreviewDialog(
            item = selectedLocal,
            canPrev = currentIdx > 0,
            canNext = currentIdx >= 0 && currentIdx < uiState.localMediaItems.lastIndex,
            onPrev = { if (currentIdx > 0) onSelectLocalItem(uiState.localMediaItems[currentIdx - 1]) },
            onNext = { if (currentIdx in 0 until uiState.localMediaItems.lastIndex) onSelectLocalItem(uiState.localMediaItems[currentIdx + 1]) },
            onDismiss = { onSelectLocalItem(null) },
        )
    }
}

@Composable
private fun SdCardGalleryContent(
    uiState: CameraUiState,
    filtered: List<CameraGalleryItem>,
    onSelectItem: (CameraGalleryItem) -> Unit,
    onOpenLinkScreen: () -> Unit,
) {
    when {
        !uiState.isConnected -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                TactileDeckCard(modifier = Modifier.widthIn(max = 440.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Rounded.SdCard, contentDescription = null, tint = ExposureAmber, modifier = Modifier.size(34.dp))
                        Text("Camera Not Connected", style = MaterialTheme.typography.titleMedium, color = OpticalWhite)
                        Text(
                            text = "Connect your Canon camera over USB to preview full photos and clips from the SD card, or switch to Clips & Saved to play recorded proxy videos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = EtchedSilver,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onOpenLinkScreen,
                            colors = ButtonDefaults.buttonColors(containerColor = TallyCrimson),
                            modifier = Modifier.testTag("btn_gallery_open_link"),
                        ) {
                            Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open USB Link")
                        }
                    }
                }
            }
        }
        uiState.galleryLoading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(color = TallyCrimson)
                    Text("Reading SD card via PTP...", color = EtchedSilver, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        filtered.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = EtchedSilver, modifier = Modifier.size(34.dp))
                    Text("No ${uiState.galleryFilter.label} files found", color = OpticalWhite, style = MaterialTheme.typography.titleSmall)
                    Text("Tap refresh after capturing a photo or clip.", color = EtchedSilver, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        else -> {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 116.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 14.dp),
            ) {
                items(filtered, key = { it.objectHandle }) { item ->
                    GalleryThumbnailCard(item = item, onClick = { onSelectItem(item) })
                }
            }
        }
    }
}

@Composable
private fun LocalMediaGalleryContent(
    items: List<LocalMediaItem>,
    loading: Boolean,
    onSelectLocal: (LocalMediaItem) -> Unit,
) {
    when {
        loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ExposureAmber)
            }
        }
        items.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = EtchedSilver, modifier = Modifier.size(34.dp))
                    Text("No saved clips or photos yet", color = OpticalWhite, style = MaterialTheme.typography.titleSmall)
                    Text("Enable PRX on the monitor and tap REC to save 24fps clips here.", color = EtchedSilver, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        else -> {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 136.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 14.dp),
            ) {
                items(items, key = { it.uriString }) { item ->
                    LocalMediaCard(item = item, onClick = { onSelectLocal(item) })
                }
            }
        }
    }
}

@Composable
private fun LocalMediaCard(
    item: LocalMediaItem,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .aspectRatio(16f / 10f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = AnodizedSurface,
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val thumb = item.thumbnail
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = item.filename,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (item.isVideo) Icons.Rounded.Videocam else Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = EtchedSilver,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            if (item.isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(34.dp)
                        .background(DeepGlassScrim, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play Clip", tint = OpticalWhite, modifier = Modifier.size(20.dp))
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                shape = RoundedCornerShape(4.dp),
                color = DeepGlassScrim,
            ) {
                Text(
                    text = if (item.isVideo) "MP4 ${item.durationLabel}" else "JPG",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.isVideo) ExposureAmber else OpticalWhite,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(DeepGlassScrim)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Text(
                    text = item.filename,
                    style = MaterialTheme.typography.labelSmall,
                    color = OpticalWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun GalleryThumbnailCard(
    item: CameraGalleryItem,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = AnodizedSurface,
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val thumb = item.thumbnail
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = item.filename,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (item.mediaKind == MediaKind.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = EtchedSilver,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            if (item.mediaKind == MediaKind.VIDEO) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(30.dp)
                        .background(DeepGlassScrim, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Video", tint = OpticalWhite, modifier = Modifier.size(18.dp))
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                shape = RoundedCornerShape(4.dp),
                color = DeepGlassScrim,
            ) {
                Text(
                    text = item.mediaKind.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (item.mediaKind) {
                        MediaKind.RAW -> ExposureAmber
                        MediaKind.VIDEO -> TallyCrimson
                        MediaKind.JPEG -> OpticalWhite
                    },
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }

            if (item.savedToDevice) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Saved",
                    tint = FocusGreen,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(16.dp),
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(DeepGlassScrim)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Text(
                    text = item.filename,
                    style = MaterialTheme.typography.labelSmall,
                    color = OpticalWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SdPreviewDialog(
    item: CameraGalleryItem,
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 760.dp),
            shape = RoundedCornerShape(14.dp),
            color = AnodizedSurface,
            border = BorderStroke(1.dp, HairlineBorder),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.filename, style = MaterialTheme.typography.titleSmall, color = OpticalWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${item.mediaKind.label} • ${item.fileSizeLabel} • ${item.width}x${item.height}" +
                                if (item.captureDate.isNotBlank()) " • ${item.captureDate}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = EtchedSilver,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onPrev, enabled = canPrev) {
                            Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous", tint = if (canPrev) OpticalWhite else HairlineBorder)
                        }
                        IconButton(onClick = onNext, enabled = canNext) {
                            Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next", tint = if (canNext) OpticalWhite else HairlineBorder)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close Preview", tint = OpticalWhite)
                        }
                    }
                }

                if (item.mediaKind == MediaKind.VIDEO && item.localVideoUri != null) {
                    EmbeddedVideoPlayer(
                        uriString = item.localVideoUri,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = item.fullPreview ?: item.thumbnail
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = item.filename,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = if (item.mediaKind == MediaKind.VIDEO) "Download clip below to play" else "No embedded thumbnail",
                                style = MaterialTheme.typography.bodySmall,
                                color = EtchedSilver,
                            )
                        }
                        if (item.isLoadingPreview) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = DeepGlassScrim,
                                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(12.dp), color = ExposureAmber, strokeWidth = 1.5.dp)
                                    Text("Loading HD preview...", fontSize = 10.sp, color = OpticalWhite)
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(
                        onClick = onDownload,
                        enabled = !item.isDownloading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (item.savedToDevice) FocusGreen else TallyCrimson,
                            disabledContainerColor = ControlHousing,
                        ),
                        modifier = Modifier.testTag("btn_download_photo"),
                    ) {
                        when {
                            item.isDownloading -> {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = OpticalWhite, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (item.downloadProgress > 0) "Transferring ${item.downloadProgress}%..."
                                    else "Transferring...",
                                )
                            }
                            item.savedToDevice -> {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    when (item.mediaKind) {
                                        MediaKind.VIDEO -> "Saved (Playing Above)"
                                        MediaKind.RAW -> "Saved to Download/RP Tether"
                                        MediaKind.JPEG -> "Saved to Phone"
                                    }
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = if (item.mediaKind == MediaKind.VIDEO) Icons.Rounded.PlayArrow else Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    when (item.mediaKind) {
                                        MediaKind.VIDEO -> "Download & Play Clip"
                                        MediaKind.RAW -> "Save RAW (.CR3)"
                                        MediaKind.JPEG -> "Save to Phone"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalMediaPreviewDialog(
    item: LocalMediaItem,
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val fullPhoto by produceState(initialValue = item.thumbnail, key1 = item.uriString, key2 = item.isVideo) {
        if (!item.isVideo) {
            value = withContext(Dispatchers.IO) {
                FrameAnalyzer.decodeUriScaled(context, item.uriString, maxLongEdge = 1920)
            } ?: item.thumbnail
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 780.dp),
            shape = RoundedCornerShape(14.dp),
            color = AnodizedSurface,
            border = BorderStroke(1.dp, HairlineBorder),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.filename, style = MaterialTheme.typography.titleSmall, color = OpticalWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = buildString {
                                append(if (item.isVideo) "Proxy Video" else "Saved Photo")
                                append(" • ${item.sizeLabel}")
                                if (item.width > 0 && item.height > 0) append(" • ${item.width}x${item.height}")
                                if (item.isVideo && item.durationMs > 0L) append(" • ${item.durationLabel}")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = EtchedSilver,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onPrev, enabled = canPrev) {
                            Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous", tint = if (canPrev) OpticalWhite else HairlineBorder)
                        }
                        IconButton(onClick = onNext, enabled = canNext) {
                            Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next", tint = if (canNext) OpticalWhite else HairlineBorder)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close Preview", tint = OpticalWhite)
                        }
                    }
                }

                if (item.isVideo) {
                    EmbeddedVideoPlayer(
                        uriString = item.uriString,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = fullPhoto
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = item.filename,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            CircularProgressIndicator(color = ExposureAmber)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmbeddedVideoPlayer(
    uriString: String,
    modifier: Modifier = Modifier,
) {
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var isLooping by remember { mutableStateOf(true) }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var mediaPlayerRef by remember { mutableStateOf<android.media.MediaPlayer?>(null) }

    LaunchedEffect(videoViewRef, isPlaying) {
        while (true) {
            val vv = videoViewRef
            if (vv != null && vv.duration > 0) {
                durationMs = vv.duration
                if (vv.isPlaying) {
                    positionMs = vv.currentPosition
                }
            }
            delay(200L)
        }
    }

    DisposableEffect(uriString) {
        onDispose {
            try {
                videoViewRef?.stopPlayback()
            } catch (_: Exception) {
            }
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.parse(uriString))
                        setOnPreparedListener { mp ->
                            mediaPlayerRef = mp
                            mp.isLooping = isLooping
                            val vol = if (isMuted) 0f else 1f
                            mp.setVolume(vol, vol)
                            durationMs = mp.duration.coerceAtLeast(0)
                            start()
                            isPlaying = true
                        }
                        setOnCompletionListener {
                            if (!isLooping) isPlaying = false
                        }
                        videoViewRef = this
                    }
                },
                update = { vv ->
                    videoViewRef = vv
                    mediaPlayerRef?.let { mp ->
                        try {
                            mp.isLooping = isLooping
                            val vol = if (isMuted) 0f else 1f
                            mp.setVolume(vol, vol)
                        } catch (_: Exception) {
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Compact hardware playback transport bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = {
                    val vv = videoViewRef ?: return@IconButton
                    if (vv.isPlaying) {
                        vv.pause()
                        isPlaying = false
                    } else {
                        vv.start()
                        isPlaying = true
                    }
                },
                modifier = Modifier.testTag("btn_video_play_pause"),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = ExposureAmber,
                )
            }
            Text(
                text = formatMs(positionMs),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = OpticalWhite,
            )
            Slider(
                value = if (durationMs > 0) positionMs.toFloat().coerceIn(0f, durationMs.toFloat()) else 0f,
                onValueChange = { pos ->
                    positionMs = pos.toInt()
                    videoViewRef?.seekTo(positionMs)
                },
                valueRange = 0f..(durationMs.coerceAtLeast(1).toFloat()),
                colors = SliderDefaults.colors(
                    thumbColor = ExposureAmber,
                    activeTrackColor = ExposureAmber,
                    inactiveTrackColor = HairlineBorder,
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = formatMs(durationMs),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = EtchedSilver,
            )
            IconButton(onClick = { isLooping = !isLooping }) {
                Icon(
                    imageVector = Icons.Rounded.Repeat,
                    contentDescription = "Loop",
                    tint = if (isLooping) FocusGreen else EtchedSilver,
                )
            }
            IconButton(onClick = { isMuted = !isMuted }) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Mute",
                    tint = if (isMuted) TallyCrimson else OpticalWhite,
                )
            }
        }
    }
}

private fun formatMs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    return String.format("%02d:%02d", totalSec / 60, totalSec % 60)
}
