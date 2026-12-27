package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CameraUiState
import com.example.model.IntervalometerState
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TactileDeckCard
import com.example.ui.theme.ControlHousing
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MatteObsidian
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson

@Composable
fun TimerScreen(
    uiState: CameraUiState,
    onUpdateConfig: ((IntervalometerState) -> IntervalometerState) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val state = uiState.intervalometer
    val totalPerShot = state.intervalSec + if (state.bulbEnabled) state.bulbDurationSec else 0
    val estDurationSec = state.initialDelaySec + (totalPerShot * state.totalShots)
    val estMin = estDurationSec / 60
    val estSec = estDurationSec % 60
    val progress = if (state.totalShots > 0) state.currentShot.toFloat() / state.totalShots else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MatteObsidian)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeaderRow(
                title = "Intervalometer & Bulb",
                subtitle = "Timelapse sequencing, long exposures, and 3-shot AEB bracketing",
            )

            // Progress Gauge Card
            TactileDeckCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(modifier = Modifier.size(104.dp), contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 8.dp.toPx()
                            drawArc(
                                color = HairlineBorder,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                            drawArc(
                                color = if (state.isRunning) TallyCrimson else ExposureAmber,
                                startAngle = -90f,
                                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${state.currentShot}/${state.totalShots}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = OpticalWhite,
                            )
                            Text(
                                text = if (state.isRunning) "${state.countdownSec}s" else "SHOTS",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isRunning) ExposureAmber else EtchedSilver,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = state.phaseLabel.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.isRunning) FocusGreen else ExposureAmber,
                        )
                        Text(
                            text = "Est. duration: ${estMin}m ${estSec}s",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 14.sp,
                            color = OpticalWhite,
                        )
                        Text(
                            text = if (uiState.isConnected) "USB-C Ready" else "Connect camera to trigger sequence",
                            style = MaterialTheme.typography.bodySmall,
                            color = EtchedSilver,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Button(
                            onClick = { if (state.isRunning) onStop() else onStart() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (state.isRunning) ControlHousing else TallyCrimson,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("btn_interval_toggle"),
                        ) {
                            Icon(
                                imageVector = if (state.isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.isRunning) "Stop Sequence" else "Start Sequence")
                        }
                    }
                }
            }

            // Timing Controls
            TactileDeckCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StepperSettingRow(
                        label = "Initial Delay",
                        valueLabel = "${state.initialDelaySec}s",
                        enabled = !state.isRunning,
                        onDecrement = {
                            onUpdateConfig { it.copy(initialDelaySec = (it.initialDelaySec - 1).coerceAtLeast(0)) }
                        },
                        onIncrement = {
                            onUpdateConfig { it.copy(initialDelaySec = (it.initialDelaySec + 1).coerceAtMost(60)) }
                        },
                    )
                    StepperSettingRow(
                        label = "Interval Between Shots",
                        valueLabel = "${state.intervalSec}s",
                        enabled = !state.isRunning,
                        onDecrement = {
                            onUpdateConfig { it.copy(intervalSec = (it.intervalSec - 1).coerceAtLeast(1)) }
                        },
                        onIncrement = {
                            onUpdateConfig { it.copy(intervalSec = (it.intervalSec + 1).coerceAtMost(300)) }
                        },
                    )
                    StepperSettingRow(
                        label = "Total Shot Count",
                        valueLabel = "${state.totalShots}",
                        enabled = !state.isRunning,
                        onDecrement = {
                            onUpdateConfig { it.copy(totalShots = (it.totalShots - 1).coerceAtLeast(1)) }
                        },
                        onIncrement = {
                            onUpdateConfig { it.copy(totalShots = (it.totalShots + 1).coerceAtMost(999)) }
                        },
                    )
                }
            }

            // Bulb Long Exposure Card
            TactileDeckCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bulb Long Exposure", style = MaterialTheme.typography.titleSmall, color = OpticalWhite)
                            Text("Requires camera dial set to B", style = MaterialTheme.typography.bodySmall, color = EtchedSilver)
                        }
                        Switch(
                            checked = state.bulbEnabled,
                            enabled = !state.isRunning,
                            onCheckedChange = { enabled -> onUpdateConfig { it.copy(bulbEnabled = enabled) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = TallyCrimson),
                            modifier = Modifier.testTag("switch_bulb"),
                        )
                    }
                    if (state.bulbEnabled) {
                        StepperSettingRow(
                            label = "Shutter Hold Duration",
                            valueLabel = "${state.bulbDurationSec}s",
                            enabled = !state.isRunning,
                            onDecrement = {
                                onUpdateConfig { it.copy(bulbDurationSec = (it.bulbDurationSec - 1).coerceAtLeast(1)) }
                            },
                            onIncrement = {
                                onUpdateConfig { it.copy(bulbDurationSec = (it.bulbDurationSec + 1).coerceAtMost(300)) }
                            },
                        )
                    }
                }
            }

            // Auto Exposure Bracketing Card
            TactileDeckCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("3-Shot AEB Bracketing", style = MaterialTheme.typography.titleSmall, color = OpticalWhite)
                            Text("Captures -EV / 0 / +EV sequence per tick", style = MaterialTheme.typography.bodySmall, color = EtchedSilver)
                        }
                        Switch(
                            checked = state.bracketingEnabled,
                            enabled = !state.isRunning,
                            onCheckedChange = { enabled -> onUpdateConfig { it.copy(bracketingEnabled = enabled) } },
                            colors = SwitchDefaults.colors(checkedTrackColor = ExposureAmber),
                            modifier = Modifier.testTag("switch_aeb"),
                        )
                    }
                    if (state.bracketingEnabled) {
                        StepperSettingRow(
                            label = "EV Bracket Step",
                            valueLabel = String.format("±%.1f EV", state.bracketStepEv),
                            enabled = !state.isRunning,
                            onDecrement = {
                                onUpdateConfig { it.copy(bracketStepEv = (it.bracketStepEv - 0.3f).coerceAtLeast(0.3f)) }
                            },
                            onIncrement = {
                                onUpdateConfig { it.copy(bracketStepEv = (it.bracketStepEv + 0.3f).coerceAtMost(3.0f)) }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepperSettingRow(
    label: String,
    valueLabel: String,
    enabled: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = OpticalWhite,
            modifier = Modifier.weight(1f),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onDecrement,
                enabled = enabled,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ControlHousing,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", tint = OpticalWhite, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Text(
                text = valueLabel,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = ExposureAmber,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            IconButton(
                onClick = onIncrement,
                enabled = enabled,
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ControlHousing,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase $label", tint = OpticalWhite, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
