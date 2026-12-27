package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.CameraGalleryItem
import com.example.model.CameraUiState
import com.example.model.GalleryFilter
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
import com.example.ui.theme.MachinedDeck
import com.example.ui.theme.MatteObsidian
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson

@Composable
fun GalleryScreen(
    uiState: CameraUiState,
    onRefresh: () -> Unit,
    onSelectFilter: (GalleryFilter) -> Unit,
    onSelectItem: (CameraGalleryItem?) -> Unit,
    onDownloadItem: (CameraGalleryItem) -> Unit,
    onOpenLinkScreen: () -> Unit,
) {
    LaunchedEffect(uiState.isConnected) {
        if (uiState.isConnected && uiState.galleryItems.isEmpty() && !uiState.galleryLoading) {
            onRefresh()
        }
    }

    val filtered = remember(uiState.galleryItems, uiState.galleryFilter) {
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
                .widthIn(max = 840.dp),
        ) {
            SectionHeaderRow(
                title = "SD Card Gallery",
                subtitle = if (uiState.isConnected) {
                    "${uiState.galleryItems.size} file(s) loaded via PTP"
                } else {
                    "Browse & save photos directly over USB-C"
                },
                trailing = {
                    if (uiState.isConnected) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.testTag("btn_refresh_gallery"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh SD Card",
                                tint = OpticalWhite,
                            )
                        }
                    }
                },
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(GalleryFilter.entries) { filter ->
                    val selected = filter == uiState.galleryFilter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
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

            Spacer(modifier = Modifier.height(10.dp))

            when {
                !uiState.isConnected -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        TactileDeckCard(modifier = Modifier.widthIn(max = 420.dp)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SdCard,
                                    contentDescription = null,
                                    tint = ExposureAmber,
                                    modifier = Modifier.size(38.dp),
                                )
                                Text(
                                    text = "Camera Not Connected",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = OpticalWhite,
                                )
                                Text(
                                    text = "Attach your Canon EOS RP with USB-C to browse SD card thumbnails and transfer JPEGs to Pictures/RP Tether.",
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
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(color = TallyCrimson)
                            Text("Reading SD card via PTP...", color = EtchedSilver, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                filtered.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = EtchedSilver, modifier = Modifier.size(36.dp))
                            Text("No ${uiState.galleryFilter.label} files found", color = OpticalWhite, style = MaterialTheme.typography.titleSmall)
                            Text("Tap refresh after capturing a photo.", color = EtchedSilver, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 116.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(filtered, key = { it.objectHandle }) { item ->
                            GalleryThumbnailCard(
                                item = item,
                                onClick = { onSelectItem(item) },
                            )
                        }
                    }
                }
            }
        }
    }

    val selected = uiState.selectedGalleryItem
    if (selected != null) {
        GalleryPreviewDialog(
            item = selected,
            onDismiss = { onSelectItem(null) },
            onDownload = { onDownloadItem(selected) },
        )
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

            // Format badge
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

            // Footer filename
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
private fun GalleryPreviewDialog(
    item: CameraGalleryItem,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp),
            shape = RoundedCornerShape(16.dp),
            color = AnodizedSurface,
            border = BorderStroke(1.dp, HairlineBorder),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.filename, style = MaterialTheme.typography.titleMedium, color = OpticalWhite, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${item.mediaKind.label} • ${item.fileSizeLabel} • ${item.width}x${item.height}",
                            style = MaterialTheme.typography.labelMedium,
                            color = EtchedSilver,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Preview", tint = OpticalWhite)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 2f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = item.thumbnail
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = item.filename,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text("No embedded thumbnail", style = MaterialTheme.typography.bodySmall, color = EtchedSilver)
                    }
                }

                if (item.captureDate.isNotBlank()) {
                    Text(
                        text = "Captured: ${item.captureDate}",
                        style = MaterialTheme.typography.labelMedium,
                        color = EtchedSilver,
                    )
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
                        if (item.isDownloading) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = OpticalWhite, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Transferring...")
                        } else if (item.savedToDevice) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Saved to Phone")
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save to Phone")
                        }
                    }
                }
            }
        }
    }
}
