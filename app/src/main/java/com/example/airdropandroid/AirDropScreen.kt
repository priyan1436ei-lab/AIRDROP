package com.example.airdropandroid

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val AppleBlue = Color(0xFF007AFF)
private val AppleRed = Color(0xFFFF3B30)
private val AppleCardBg = Color(0xFF1C1C1E)
private val AppleSurfaceBg = Color(0xFF000000)

@Composable
fun AirDropScreen(
    devices: List<NearbyDevice>,
    incomingRequest: IncomingRequest?,
    isScanning: Boolean,
    selectedFileName: String?,
    onPickFile: () -> Unit,
    onToggleScan: () -> Unit,
    onDeviceClick: (NearbyDevice) -> Unit,
    onAcceptIncoming: (String) -> Unit,
    onDeclineIncoming: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A0A0C), AppleSurfaceBg)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 56.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header
            Text(
                text = "AirDrop",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isScanning) "Searching for nearby devices..." else "Tap to start AirDrop",
                color = Color(0xFF8E8E93),
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(36.dp))

            // Apple-style Radar / Concentric Ripple Animation
            Box(
                modifier = Modifier
                    .size(220.dp)
                    .clickable { onToggleScan() },
                contentAlignment = Alignment.Center
            ) {
                if (isScanning) {
                    AirDropRippleRings()
                }
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(
                            if (isScanning) AppleBlue.copy(alpha = 0.2f)
                            else Color(0xFF2C2C2E)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiTethering,
                        contentDescription = "AirDrop",
                        tint = if (isScanning) AppleBlue else Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // File Picker Pill
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF2C2C2E),
                modifier = Modifier.clickable { onPickFile() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = null,
                        tint = AppleBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = selectedFileName ?: "Select a file to share",
                        color = Color.White,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Bottom Sheet Style Nearby Devices Row
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(28.dp),
                color = AppleCardBg
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (devices.isEmpty()) "No nearby devices found" else "Tap a device to send",
                        color = Color(0xFF8E8E93),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        items(devices, key = { it.endpointId }) { device ->
                            AirDropDeviceItem(
                                device = device,
                                onClick = { onDeviceClick(device) }
                            )
                        }
                    }
                }
            }
        }

        // Incoming AirDrop Request Modal (iOS-style)
        AnimatedVisibility(
            visible = incomingRequest != null,
            enter = fadeIn() + scaleIn(
                initialScale = 0.85f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
            ),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            incomingRequest?.let { req ->
                IncomingAirDropDialog(
                    senderName = req.senderName,
                    onAccept = { onAcceptIncoming(req.endpointId) },
                    onDecline = { onDeclineIncoming(req.endpointId) }
                )
            }
        }
    }
}

@Composable
private fun AirDropRippleRings() {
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
            animation = tween(2200, delayMillis = 700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2"
    )
    val ring3 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, delayMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring3"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val maxRadius = size.minDimension / 2f
        listOf(ring1, ring2, ring3).forEach { progress ->
            val radius = 42.dp.toPx() + (maxRadius - 42.dp.toPx()) * progress
            val alpha = (1f - progress).coerceIn(0f, 1f) * 0.45f
            drawCircle(
                color = AppleBlue.copy(alpha = alpha),
                radius = radius,
                style = Stroke(width = 2.dp.toPx())
            )
        }
    }
}

@Composable
private fun AirDropDeviceItem(
    device: NearbyDevice,
    onClick: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = device.progress,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "progress"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(84.dp)
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier.size(68.dp),
            contentAlignment = Alignment.Center
        ) {
            // Circular Progress Ring around Avatar
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (device.state == TransferState.TRANSFERRING || device.state == TransferState.COMPLETED) {
                    drawCircle(
                        color = Color(0xFF3A3A3C),
                        style = Stroke(width = 3.5.dp.toPx())
                    )
                    drawArc(
                        color = AppleBlue,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress,
                        useCenter = false,
                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2C2C2E)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhoneAndroid,
                    contentDescription = device.name,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = device.name,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )

        val statusText = when (device.state) {
            TransferState.IDLE -> ""
            TransferState.SEARCHING -> "Searching"
            TransferState.CONNECTING -> "Connecting..."
            TransferState.WAITING_ACCEPT -> "Waiting..."
            TransferState.TRANSFERRING -> "Sending ${(device.progress * 100).toInt()}%"
            TransferState.COMPLETED -> "Sent"
            TransferState.DECLINED -> "Declined"
        }

        if (statusText.isNotEmpty()) {
            Text(
                text = statusText,
                color = when (device.state) {
                    TransferState.COMPLETED, TransferState.TRANSFERRING -> AppleBlue
                    TransferState.DECLINED -> AppleRed
                    else -> Color(0xFF8E8E93)
                },
                fontSize = 11.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun IncomingAirDropDialog(
    senderName: String,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF2C2C2E),
        tonalElevation = 12.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "AirDrop",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "\"$senderName\" would like to share a file with you.",
                color = Color(0xFFD1D1D6),
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onDecline,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A3A3C)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Decline", color = AppleRed, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = AppleBlue),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Accept", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
