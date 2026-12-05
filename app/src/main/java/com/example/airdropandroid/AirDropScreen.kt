package com.example.airdropandroid

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AirDropScreen(
    deviceName: String,
    devices: List<NearbyDevice>,
    incomingRequest: IncomingRequest?,
    isScanning: Boolean,
    selectedFiles: List<SelectedFile>,
    receivedFiles: List<ReceivedFile>,
    statusNotice: StatusNotice?,
    readiness: NearbyReadinessState,
    permissionPromptMode: PermissionPromptMode,
    onPickMedia: () -> Unit,
    onPickFile: () -> Unit,
    onRemoveSelectedFile: (SelectedFile) -> Unit,
    onClearSelectedFiles: () -> Unit,
    onToggleScan: () -> Unit,
    onRequestPermissions: () -> Unit,
    onConfirmRationale: () -> Unit,
    onDismissPermissionPrompt: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onRenameDevice: (String) -> Unit,
    onConnectDevice: (NearbyDevice) -> Unit,
    onDisconnectDevice: (NearbyDevice) -> Unit,
    onSendToDevice: (NearbyDevice) -> Unit,
    onAcceptIncoming: (String) -> Unit,
    onDeclineIncoming: (String) -> Unit,
    onOpenReceivedFile: (ReceivedFile) -> Unit,
    onDismissNotice: () -> Unit
) {
    var showRenameDialog by remember { mutableStateOf(false) }
    val colorScheme = MaterialTheme.colorScheme

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0B1320),
                        colorScheme.background,
                        colorScheme.background
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header + Device Identity Pill
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(
                    if (isScanning) R.string.status_scanning else R.string.status_idle
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(role = Role.Button) { showRenameDialog = true }
                    .testTag("device_name_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (isScanning) colorScheme.secondary else colorScheme.outline
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.visible_as_format, deviceName),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.cd_edit_device_name),
                        tint = colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Status / Error Banner
            AnimatedVisibility(
                visible = statusNotice != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                statusNotice?.let { notice ->
                    StatusNoticeBanner(
                        notice = notice,
                        onDismiss = onDismissNotice,
                        modifier = Modifier.padding(top = 14.dp)
                    )
                }
            }

            // Runtime Permissions Checklist (Bluetooth, Nearby Wi-Fi, Location)
            AnimatedVisibility(
                visible = !readiness.allPermissionsGranted,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                NearbyPermissionsCard(
                    readiness = readiness,
                    onRequestPermissions = onRequestPermissions,
                    onOpenSettings = onOpenAppSettings,
                    modifier = Modifier.padding(top = 14.dp)
                )
            }

            // Wireless Radios Check (Bluetooth / Wi-Fi / Location toggle)
            AnimatedVisibility(
                visible = readiness.allPermissionsGranted && !readiness.radioStatus.allReady,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                RadioReadinessCard(
                    radioStatus = readiness.radioStatus,
                    onOpenBluetoothSettings = onOpenBluetoothSettings,
                    onOpenWifiSettings = onOpenWifiSettings,
                    onOpenLocationSettings = onOpenLocationSettings,
                    modifier = Modifier.padding(top = 14.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Concentric Radar Hub
            RadarHub(
                isScanning = isScanning,
                onToggleScan = onToggleScan
            )

            Spacer(modifier = Modifier.height(20.dp))

            // File Selection Section
            FilePickerSection(
                selectedFiles = selectedFiles,
                onPickMedia = onPickMedia,
                onPickFile = onPickFile,
                onRemoveSelectedFile = onRemoveSelectedFile,
                onClearSelectedFiles = onClearSelectedFiles
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Discovered Nearby Devices List
            NearbyDeviceList(
                devices = devices,
                isScanning = isScanning,
                selectedFileCount = selectedFiles.size,
                onConnectDevice = onConnectDevice,
                onDisconnectDevice = onDisconnectDevice,
                onSendToDevice = onSendToDevice
            )

            // Received Files Tray
            AnimatedVisibility(
                visible = receivedFiles.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                ReceivedFilesCard(
                    receivedFiles = receivedFiles,
                    onOpenReceivedFile = onOpenReceivedFile,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        // Incoming AirDrop Request Modal
        AnimatedVisibility(
            visible = incomingRequest != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                AnimatedVisibility(
                    visible = incomingRequest != null,
                    enter = fadeIn() + scaleIn(
                        initialScale = 0.86f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
                    ),
                    exit = fadeOut() + scaleOut(targetScale = 0.86f)
                ) {
                    incomingRequest?.let { req ->
                        IncomingAirDropDialog(
                            request = req,
                            onAccept = { onAcceptIncoming(req.endpointId) },
                            onDecline = { onDeclineIncoming(req.endpointId) }
                        )
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        RenameDeviceDialog(
            currentName = deviceName,
            onDismiss = { showRenameDialog = false },
            onSave = { updated ->
                onRenameDevice(updated)
                showRenameDialog = false
            }
        )
    }

    PermissionPromptDialog(
        mode = permissionPromptMode,
        onDismiss = onDismissPermissionPrompt,
        onContinueRequest = onConfirmRationale,
        onOpenSettings = onOpenAppSettings
    )
}

@Composable
private fun StatusNoticeBanner(
    notice: StatusNotice,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val containerColor = if (notice.isError) {
        colorScheme.errorContainer
    } else {
        colorScheme.secondaryContainer
    }
    val contentColor = if (notice.isError) {
        colorScheme.onErrorContainer
    } else {
        colorScheme.onSecondaryContainer
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (notice.isError) {
                    Icons.Rounded.ErrorOutline
                } else {
                    Icons.Rounded.CheckCircle
                },
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = notice.message,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_notice_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_dismiss_banner),
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun RadarHub(
    isScanning: Boolean,
    onToggleScan: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val orbBg by animateColorAsState(
        targetValue = if (isScanning) {
            colorScheme.primary.copy(alpha = 0.22f)
        } else {
            colorScheme.surfaceVariant
        },
        label = "orbBg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isScanning) colorScheme.primary else colorScheme.onSurface,
        label = "iconTint"
    )

    Box(
        modifier = Modifier
            .size(210.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onToggleScan)
            .testTag("radar_toggle_button"),
        contentAlignment = Alignment.Center
    ) {
        if (isScanning) {
            AirDropRippleRings(ringColor = colorScheme.primary)
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = colorScheme.outline.copy(alpha = 0.35f),
                    radius = size.minDimension * 0.34f,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawCircle(
                    color = colorScheme.outline.copy(alpha = 0.18f),
                    radius = size.minDimension * 0.46f,
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = orbBg,
            border = BorderStroke(
                width = 1.5.dp,
                color = if (isScanning) {
                    colorScheme.primary.copy(alpha = 0.65f)
                } else {
                    colorScheme.outline
                }
            ),
            modifier = Modifier.size(88.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.WifiTethering,
                    contentDescription = stringResource(R.string.cd_toggle_radar),
                    tint = iconTint,
                    modifier = Modifier.size(40.dp)
                )
            }
        }
    }
}

@Composable
private fun AirDropRippleRings(ringColor: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "ripple")
    val ring1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1"
    )
    val ring2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, delayMillis = 733, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2"
    )
    val ring3 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, delayMillis = 1466, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring3"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val maxRadius = size.minDimension / 2f
        val startRadius = 44.dp.toPx()

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    ringColor.copy(alpha = 0.22f),
                    Color.Transparent
                ),
                radius = maxRadius
            ),
            radius = maxRadius
        )

        listOf(ring1, ring2, ring3).forEach { progress ->
            val radius = startRadius + (maxRadius - startRadius) * progress
            val alpha = (1f - progress).coerceIn(0f, 1f) * 0.55f
            drawCircle(
                color = ringColor.copy(alpha = alpha),
                radius = radius,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

@Composable
private fun FilePickerSection(
    selectedFiles: List<SelectedFile>,
    onPickMedia: () -> Unit,
    onPickFile: () -> Unit,
    onRemoveSelectedFile: (SelectedFile) -> Unit,
    onClearSelectedFiles: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Primary System File Picker + Secondary Photos Picker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onPickFile,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                ),
                modifier = Modifier
                    .weight(1.45f)
                    .heightIn(min = 54.dp)
                    .testTag("select_local_files_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (selectedFiles.isEmpty()) R.string.pick_any_file
                        else R.string.add_more_files
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FilledTonalButton(
                onClick = onPickMedia,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colorScheme.surfaceVariant,
                    contentColor = colorScheme.onSurface
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 54.dp)
                    .testTag("pick_media_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.pick_photo_video),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Selected Files Queue Card
        AnimatedVisibility(
            visible = selectedFiles.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val totalBytes = selectedFiles.sumOf { it.sizeBytes }
            val summaryText = if (selectedFiles.size == 1) {
                stringResource(R.string.selected_files_summary_one, formatFileSize(totalBytes))
            } else {
                stringResource(
                    R.string.selected_files_summary_many,
                    selectedFiles.size,
                    formatFileSize(totalBytes)
                )
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("selected_files_card")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.selected_files_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.labelMedium,
                                color = colorScheme.primary
                            )
                        }
                        TextButton(
                            onClick = onClearSelectedFiles,
                            modifier = Modifier.testTag("clear_all_files_button")
                        ) {
                            Text(
                                text = stringResource(R.string.clear_all_files),
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    selectedFiles.forEachIndexed { index, file ->
                        if (index > 0) {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    start = 12.dp,
                                    top = 6.dp,
                                    bottom = 6.dp,
                                    end = 4.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = iconForMimeType(file.mimeType),
                                        contentDescription = null,
                                        tint = colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatFileSize(file.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveSelectedFile(file) },
                                    modifier = Modifier.testTag("remove_file_button_$index")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.remove_selected_file),
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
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
private fun ReceivedFilesCard(
    receivedFiles: List<ReceivedFile>,
    onOpenReceivedFile: (ReceivedFile) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.received_files_title),
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))

            receivedFiles.take(5).forEachIndexed { index, file ->
                if (index > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = iconForMimeType(file.mimeType),
                            contentDescription = null,
                            tint = colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = file.fileName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${file.senderName} • ${formatFileSize(file.sizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(
                            onClick = { onOpenReceivedFile(file) },
                            modifier = Modifier.testTag("open_received_file_${file.id}")
                        ) {
                            Text(stringResource(R.string.open_file))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IncomingAirDropDialog(
    request: IncomingRequest,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = colorScheme.surfaceVariant,
        tonalElevation = 12.dp,
        border = BorderStroke(1.dp, colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 380.dp)
            .padding(horizontal = 28.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.incoming_title),
                style = MaterialTheme.typography.titleLarge,
                color = colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.incoming_message_format, request.senderName),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (request.authenticationDigits.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colorScheme.surface
                ) {
                    Text(
                        text = stringResource(
                            R.string.verification_code_format,
                            request.authenticationDigits
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.primary,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onDecline,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.surface,
                        contentColor = colorScheme.error
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("decline_incoming_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_decline),
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("accept_incoming_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_accept),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun RenameDeviceDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var draft by remember(currentName) { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_device_title)) },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= 32) draft = it },
                singleLine = true,
                label = { Text(stringResource(R.string.rename_device_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("device_name_input")
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(draft) },
                enabled = draft.trim().isNotEmpty(),
                modifier = Modifier.testTag("save_device_name_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

private fun iconForMimeType(mimeType: String): ImageVector {
    return when {
        mimeType.startsWith("image/") -> Icons.Rounded.Image
        mimeType.startsWith("video/") -> Icons.Rounded.VideoFile
        mimeType.startsWith("audio/") -> Icons.Rounded.AudioFile
        else -> Icons.Rounded.Description
    }
}
