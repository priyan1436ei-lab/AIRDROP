package com.example.airdropandroid

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private lateinit var transferManager: NearbyTransferManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        transferManager = NearbyTransferManager(this)

        setContent {
            val devices by transferManager.devices.collectAsState()
            val incomingRequest by transferManager.incomingRequest.collectAsState()
            val isScanning by transferManager.isScanning.collectAsState()

            var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
            var selectedFileName by remember { mutableStateOf<String?>(null) }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { permissions ->
                if (permissions.values.all { it }) {
                    transferManager.startAirDrop()
                }
            }

            val filePickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    selectedFileUri = uri
                    selectedFileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Selected File"
                }
            }

            AirDropScreen(
                devices = devices,
                incomingRequest = incomingRequest,
                isScanning = isScanning,
                selectedFileName = selectedFileName,
                onPickFile = {
                    filePickerLauncher.launch(arrayOf("*/*"))
                },
                onToggleScan = {
                    if (isScanning) {
                        transferManager.stopAirDrop()
                    } else {
                        val missing = requiredPermissions().filter {
                            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
                        }
                        if (missing.isEmpty()) {
                            transferManager.startAirDrop()
                        } else {
                            permissionLauncher.launch(missing.toTypedArray())
                        }
                    }
                },
                onDeviceClick = { device ->
                    val uri = selectedFileUri
                    if (uri != null) {
                        transferManager.sendFileToDevice(device.endpointId, uri)
                    } else {
                        filePickerLauncher.launch(arrayOf("*/*"))
                    }
                },
                onAcceptIncoming = { endpointId ->
                    transferManager.acceptIncomingConnection(endpointId)
                },
                onDeclineIncoming = { endpointId ->
                    transferManager.rejectIncomingConnection(endpointId)
                }
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        transferManager.stopAirDrop()
    }

    private fun requiredPermissions(): List<String> {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(Manifest.permission.BLUETOOTH_SCAN)
            perms.add(Manifest.permission.BLUETOOTH_ADVERTISE)
            perms.add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            perms.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }
        return perms
    }
}
