package com.example.airdropandroid

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun NearbyDeviceList(
    devices: List<NearbyDevice>,
    isScanning: Boolean,
    selectedFileCount: Int,
    onConnectDevice: (NearbyDevice) -> Unit,
    onDisconnectDevice: (NearbyDevice) -> Unit,
    onSendToDevice: (NearbyDevice) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    var selectedEndpointId by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("nearby_devices_list"),
        shape = RoundedCornerShape(28.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp)
        ) {
            // Section Header with Live Count Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.nearby_devices_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )

                val countBadgeText = when {
                    devices.size == 1 -> stringResource(R.string.nearby_devices_count_one)
                    devices.size > 1 -> stringResource(R.string.nearby_devices_count_many, devices.size)
                    isScanning -> stringResource(R.string.nearby_devices_badge_scanning)
                    else -> stringResource(R.string.nearby_devices_badge_idle)
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (devices.isNotEmpty()) {
                        colorScheme.primaryContainer
                    } else {
                        colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = countBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (devices.isNotEmpty()) {
                            colorScheme.primary
                        } else {
                            colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (devices.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radar,
                        contentDescription = null,
                        tint = colorScheme.outline,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            if (isScanning) R.string.nearby_devices_empty_scanning
                            else R.string.nearby_devices_empty_idle
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.nearby_devices_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    devices.forEach { device ->
                        val isExpanded = selectedEndpointId == device.endpointId
                        NearbyDeviceRow(
                            device = device,
                            isSelected = isExpanded,
                            selectedFileCount = selectedFileCount,
                            onToggleSelect = {
                                selectedEndpointId = if (isExpanded) null else device.endpointId
                            },
                            onConnect = { onConnectDevice(device) },
                            onDisconnect = { onDisconnectDevice(device) },
                            onSend = { onSendToDevice(device) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyDeviceRow(
    device: NearbyDevice,
    isSelected: Boolean,
    selectedFileCount: Int,
    onToggleSelect: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSend: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val animatedProgress by animateFloatAsState(
        targetValue = device.progress,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "device_progress"
    )

    val accentColor = when {
        device.state == TransferState.DECLINED || device.state == TransferState.FAILED ->
            colorScheme.error
        device.state == TransferState.CONNECTED ||
            device.state == TransferState.COMPLETED ||
            device.direction == TransferDirection.RECEIVING ->
            colorScheme.secondary
        else -> colorScheme.primary
    }

    val statusText = when (device.state) {
        TransferState.IDLE -> {
            if (device.isConnected) stringResource(R.string.device_status_connected)
            else stringResource(R.string.device_status_available)
        }
        TransferState.SEARCHING -> stringResource(R.string.device_status_available)
        TransferState.CONNECTING -> stringResource(R.string.device_status_connecting)
        TransferState.WAITING_ACCEPT -> stringResource(R.string.device_status_waiting)
        TransferState.CONNECTED -> stringResource(R.string.device_status_connected)
        TransferState.TRANSFERRING -> {
            val pct = (device.progress * 100).toInt()
            val verb = if (device.direction == TransferDirection.RECEIVING) "Receiving" else "Sending"
            val namePart = device.activeFileName?.let { " $it" }.orEmpty()
            "$verb$namePart • $pct%"
        }
        TransferState.COMPLETED -> {
            val doneLabel = if (device.direction == TransferDirection.RECEIVING) "Saved" else "Sent"
            if (device.isConnected) "$doneLabel • Connected" else doneLabel
        }
        TransferState.DECLINED -> stringResource(R.string.device_status_declined)
        TransferState.FAILED -> stringResource(R.string.device_status_failed)
    }

    val isBusyConnecting =
        device.state == TransferState.CONNECTING || device.state == TransferState.WAITING_ACCEPT
    val isTransferring = device.state == TransferState.TRANSFERRING

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colorScheme.surfaceVariant,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                device.isConnected -> colorScheme.secondary.copy(alpha = 0.55f)
                isSelected -> colorScheme.primary.copy(alpha = 0.55f)
                else -> colorScheme.outline.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onToggleSelect)
            .testTag("nearby_device_${device.endpointId}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar + Circular Ring + Connection Dot
                Box(
                    modifier = Modifier.size(52.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val showRing = isTransferring ||
                            device.state == TransferState.COMPLETED ||
                            device.state == TransferState.CONNECTED ||
                            isBusyConnecting
                        if (showRing) {
                            drawCircle(
                                color = colorScheme.outline,
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                            val sweep = when {
                                isTransferring -> 360f * animatedProgress
                                device.state == TransferState.COMPLETED ||
                                    device.state == TransferState.CONNECTED -> 360f
                                else -> 110f
                            }
                            drawArc(
                                color = accentColor,
                                startAngle = -90f,
                                sweepAngle = sweep,
                                useCenter = false,
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = device.name,
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    if (device.isConnected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(colorScheme.secondary)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            device.state == TransferState.DECLINED ||
                                device.state == TransferState.FAILED -> colorScheme.error
                            device.isConnected ||
                                device.state == TransferState.COMPLETED -> colorScheme.secondary
                            isTransferring -> accentColor
                            else -> colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Primary Action Control per Connection State
                when {
                    isBusyConnecting -> {
                        IconButton(
                            onClick = onDisconnect,
                            modifier = Modifier.testTag("disconnect_device_${device.endpointId}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LinkOff,
                                contentDescription = stringResource(R.string.cd_disconnect_device),
                                tint = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    isTransferring -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${(device.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    device.isConnected -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Button(
                                onClick = onSend,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorScheme.primary,
                                    contentColor = colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("send_to_device_${device.endpointId}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (selectedFileCount > 0) {
                                        stringResource(R.string.action_send_count, selectedFileCount)
                                    } else {
                                        stringResource(R.string.action_send)
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            IconButton(
                                onClick = onDisconnect,
                                modifier = Modifier.testTag("disconnect_device_${device.endpointId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LinkOff,
                                    contentDescription = stringResource(R.string.cd_disconnect_device),
                                    tint = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    else -> {
                        Button(
                            onClick = onConnect,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colorScheme.primary,
                                contentColor = colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("connect_device_${device.endpointId}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_connect),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Progress Bar during active connection / transfer
            if (isTransferring) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = accentColor,
                    trackColor = colorScheme.outline.copy(alpha = 0.5f)
                )
            } else if (isBusyConnecting) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = colorScheme.primary,
                    trackColor = colorScheme.outline.copy(alpha = 0.5f)
                )
            }

            // Expandable detail & quick-send bar when a discovered device row is selected
            AnimatedVisibility(
                visible = isSelected || (!device.isConnected && !isBusyConnecting && !isTransferring && selectedFileCount > 0),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.device_id_format, device.endpointId.take(8)),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )

                    if (!device.isConnected && !isBusyConnecting && !isTransferring && selectedFileCount > 0) {
                        FilledTonalButton(
                            onClick = onSend,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("send_to_device_${device.endpointId}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_connect_and_send, selectedFileCount),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
