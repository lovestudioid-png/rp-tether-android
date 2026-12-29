package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cinema.AnamorphicDesqueeze
import com.example.cinema.AspectMatte
import com.example.cinema.CinemaLut
import com.example.cinema.ImageFlipMode
import com.example.cinema.LutEngine
import com.example.cinema.ScopeMode
import com.example.cinema.ScopeSize
import com.example.data.MonitorPreferences
import com.example.ui.theme.ControlHousing
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson
import kotlin.math.roundToInt

/**
 * Interactive 3D LUT selector tray supporting built-in cinema looks,
 * zero-permission .cube file imports, blend intensity, and Raw/LUT split compare.
 */
@Composable
fun LutControlTray(
    availableLuts: List<CinemaLut>,
    preferences: MonitorPreferences,
    onSelectLut: (String) -> Unit,
    onSetIntensity: (Float) -> Unit,
    onToggleSplitCompare: () -> Unit,
    onImportCube: () -> Unit,
    onDeleteCustomLut: (String) -> Unit,
) {
    Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("3D LUT Preview", style = MaterialTheme.typography.labelMedium, color = OpticalWhite)
                val activeLut = availableLuts.find { it.id == preferences.selectedLutId }
                Text(
                    text = activeLut?.description ?: "Bypass",
                    style = MaterialTheme.typography.labelSmall,
                    color = EtchedSilver,
                )
            }
            OutlinedButton(
                onClick = onImportCube,
                border = BorderStroke(1.dp, ExposureAmber.copy(alpha = 0.7f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = ExposureAmber),
                modifier = Modifier.testTag("btn_import_cube_lut"),
            ) {
                Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(".cube", style = MaterialTheme.typography.labelMedium)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(availableLuts, key = { it.id }) { lut ->
                val selected = lut.id == preferences.selectedLutId
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectLut(lut.id) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) TallyCrimson.copy(alpha = 0.22f) else ControlHousing,
                    border = BorderStroke(1.dp, if (selected) TallyCrimson else HairlineBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = lut.name,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp,
                                color = if (selected) OpticalWhite else EtchedSilver,
                            )
                            Text(
                                text = lut.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) ExposureAmber else EtchedSilver.copy(alpha = 0.65f),
                            )
                        }
                        if (lut.isCustom) {
                            IconButton(
                                onClick = { onDeleteCustomLut(lut.id) },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Delete ${lut.name}",
                                    tint = EtchedSilver,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (preferences.selectedLutId != LutEngine.LUT_NONE_ID) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Mix ${(preferences.lutIntensity * 100).roundToInt()}%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = ExposureAmber,
                    modifier = Modifier.width(62.dp),
                )
                Slider(
                    value = preferences.lutIntensity,
                    onValueChange = onSetIntensity,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = TallyCrimson,
                        activeTrackColor = TallyCrimson,
                        inactiveTrackColor = HairlineBorder,
                    ),
                    modifier = Modifier.weight(1f),
                )
                CompactToolChip(
                    label = "Split",
                    icon = Icons.Rounded.Compare,
                    active = preferences.lutSplitCompare,
                    activeColor = OpticalCyan,
                    testTag = "chip_lut_split",
                    onClick = onToggleSplitCompare,
                )
            }
        }
    }
}

/**
 * Cinema-standard monitoring facilities drawer:
 * Scopes, False Color, Blue-Only, Aspect Mattes, Safe Zones,
 * Anamorphic De-Squeeze, Image Flip, and Zebra IRE Threshold.
 */
@Composable
fun CinemaToolsTray(
    preferences: MonitorPreferences,
    onSetScopeMode: (ScopeMode) -> Unit,
    onSetScopeSize: (ScopeSize) -> Unit,
    onToggleFalseColor: () -> Unit,
    onToggleBlueOnly: () -> Unit,
    onToggleSafeZones: () -> Unit,
    onSetAspectMatte: (AspectMatte) -> Unit,
    onSetMatteOpacity: (Float) -> Unit,
    onSetDesqueeze: (AnamorphicDesqueeze) -> Unit,
    onSetFlipMode: (ImageFlipMode) -> Unit,
    onSetZebraIre: (Int) -> Unit,
) {
    Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Aspect Ratio Guide (top-level so framelines are immediately visible)
        TrayChipRow(
            title = "Aspect Ratio Guide (Monitor)",
            items = AspectMatte.displayOrder,
            label = { it.label },
            isSelected = { it == preferences.aspectMatte },
            activeColor = OpticalCyan,
            onSelect = onSetAspectMatte,
        )

        if (preferences.aspectMatte != AspectMatte.NONE) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val pct = (preferences.matteOpacity * 100).roundToInt()
                Text(
                    text = if (pct <= 1) "Lines Only" else "Matte $pct%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = EtchedSilver,
                    modifier = Modifier.width(74.dp),
                )
                Slider(
                    value = preferences.matteOpacity,
                    onValueChange = onSetMatteOpacity,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = OpticalCyan,
                        activeTrackColor = OpticalCyan,
                        inactiveTrackColor = HairlineBorder,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Scopes selector
        TrayChipRow(
            title = "Video Scope",
            items = ScopeMode.entries,
            label = { it.label },
            isSelected = { it == preferences.scopeMode },
            activeColor = FocusGreen,
            onSelect = onSetScopeMode,
        )

        TrayChipRow(
            title = "Scope Size",
            items = ScopeSize.entries,
            label = { it.label },
            isSelected = { it == preferences.scopeSize },
            activeColor = FocusGreen,
            onSelect = onSetScopeSize,
        )

        // Exposure Assist toggles
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Exposure & Calibration", style = MaterialTheme.typography.labelMedium, color = EtchedSilver)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    SelectablePill("False Color", preferences.showFalseColor, TallyCrimson, "pill_false_color", onToggleFalseColor)
                }
                item {
                    SelectablePill("Blue-Only", preferences.showBlueOnly, OpticalCyan, "pill_blue_only", onToggleBlueOnly)
                }
                item {
                    SelectablePill("Safe Zones", preferences.showSafeZones, ExposureAmber, "pill_safe_zones", onToggleSafeZones)
                }
            }
        }

        // Zebra IRE threshold
        TrayChipRow(
            title = "Zebra IRE Threshold",
            items = listOf(70, 85, 95, 100),
            label = { "$it%" },
            isSelected = { it == preferences.zebraIreThreshold },
            activeColor = ExposureAmber,
            onSelect = onSetZebraIre,
        )

        // Anamorphic De-Squeeze
        TrayChipRow(
            title = "Anamorphic De-Squeeze (3:2 / 16:9)",
            items = AnamorphicDesqueeze.entries,
            label = { if (it == AnamorphicDesqueeze.OFF) it.label else "${it.label} (${it.aspectLabel(1.5f)})" },
            isSelected = { it == preferences.anamorphicDesqueeze },
            activeColor = ExposureAmber,
            onSelect = onSetDesqueeze,
        )

        // Rig Flip / Mirror
        TrayChipRow(
            title = "Monitor Flip / Mirror",
            items = ImageFlipMode.entries,
            label = { it.label },
            isSelected = { it == preferences.flipMode },
            activeColor = FocusGreen,
            onSelect = onSetFlipMode,
        )
    }
}

@Composable
private fun <T> TrayChipRow(
    title: String,
    items: List<T>,
    label: (T) -> String,
    isSelected: (T) -> Boolean,
    activeColor: Color,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = EtchedSilver)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(items) { item ->
                val selected = isSelected(item)
                SelectablePill(
                    text = label(item),
                    selected = selected,
                    activeColor = activeColor,
                    testTag = "cinema_chip_${label(item).lowercase().replace(" ", "_")}",
                    onClick = { onSelect(item) },
                )
            }
        }
    }
}

@Composable
private fun SelectablePill(
    text: String,
    selected: Boolean,
    activeColor: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize()
            .height(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) activeColor.copy(alpha = 0.2f) else ControlHousing,
        border = BorderStroke(1.dp, if (selected) activeColor else HairlineBorder),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp,
                color = if (selected) activeColor else OpticalWhite,
            )
        }
    }
}
