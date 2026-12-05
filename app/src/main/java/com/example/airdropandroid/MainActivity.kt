package com.example.airdropandroid

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.airdropandroid.ui.theme.AirDropTheme

class MainActivity : ComponentActivity() {

    private lateinit var transferManager: NearbyTransferManager
    private var selectedFilesState by mutableStateOf<List<SelectedFile>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        transferManager = NearbyTransferManager(this)
        handleIncomingShareIntent(intent)

        setContent {
            AirDropTheme {
                val deviceName by transferManager.deviceName.collectAsStateWithLifecycle()
                val devices by transferManager.devices.collectAsStateWithLifecycle()
                val incomingRequest by transferManager.incomingRequest.collectAsStateWithLifecycle()
                val isScanning by transferManager.isScanning.collectAsStateWithLifecycle()
                val receivedFiles by transferManager.receivedFiles.collectAsStateWithLifecycle()
                val statusNotice by transferManager.statusNotice.collectAsStateWithLifecycle()

                var readiness by remember {
                    mutableStateOf(NearbyPermissionHelper.evaluateReadiness(this))
                }
                var permissionPromptMode by remember {
                    mutableStateOf(PermissionPromptMode.NONE)
                }
                var pendingStartAfterPermission by remember { mutableStateOf(false) }
                var pendingTargetEndpointId by remember { mutableStateOf<String?>(null) }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            val updated = NearbyPermissionHelper.evaluateReadiness(this@MainActivity)
                            readiness = updated
                            if (pendingStartAfterPermission && updated.allPermissionsGranted) {
                                pendingStartAfterPermission = false
                                transferManager.dismissNotice()
                                transferManager.startAirDrop()
                            }
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { _ ->
                    NearbyPermissionHelper.markPermissionsRequested(this)
                    val updated = NearbyPermissionHelper.evaluateReadiness(this)
                    readiness = updated

                    if (updated.allPermissionsGranted) {
                        val shouldAutoStart = pendingStartAfterPermission
                        pendingStartAfterPermission = false
                        transferManager.dismissNotice()
                        if (shouldAutoStart && !isScanning) {
                            transferManager.startAirDrop()
                        }
                    } else {
                        pendingStartAfterPermission = false
                        if (updated.isPermanentlyDenied) {
                            permissionPromptMode = PermissionPromptMode.SETTINGS
                        } else {
                            transferManager.showNotice(
                                message = getString(R.string.permission_denied_message),
                                isError = true
                            )
                        }
                    }
                }

                fun launchMissingPermissions(startAfterGrant: Boolean) {
                    val current = NearbyPermissionHelper.evaluateReadiness(this)
                    readiness = current
                    if (current.allPermissionsGranted) {
                        if (startAfterGrant) {
                            transferManager.startAirDrop()
                        }
                        return
                    }
                    pendingStartAfterPermission = startAfterGrant
                    when {
                        current.isPermanentlyDenied -> {
                            permissionPromptMode = PermissionPromptMode.SETTINGS
                        }
                        current.shouldShowRationale -> {
                            permissionPromptMode = PermissionPromptMode.RATIONALE
                        }
                        else -> {
                            NearbyPermissionHelper.markPermissionsRequested(this)
                            permissionLauncher.launch(current.missingPermissions.toTypedArray())
                        }
                    }
                }

                fun addPickedUris(uris: List<Uri>) {
                    if (uris.isEmpty()) {
                        pendingTargetEndpointId = null
                        return
                    }
                    val resolved = uris.map { resolveSelectedFile(this, it) }
                    val existingUris = selectedFilesState.mapTo(HashSet()) { it.uri }
                    val merged = selectedFilesState + resolved.filter { it.uri !in existingUris }
                    selectedFilesState = merged

                    val targetEndpoint = pendingTargetEndpointId
                    pendingTargetEndpointId = null
                    if (targetEndpoint != null) {
                        transferManager.sendFilesToDevice(targetEndpoint, resolved)
                    }
                }

                val mediaPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickMultipleVisualMedia()
                ) { uris: List<Uri> ->
                    addPickedUris(uris)
                }

                val filePickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenMultipleDocuments()
                ) { uris: List<Uri> ->
                    addPickedUris(uris)
                }

                AirDropScreen(
                    deviceName = deviceName,
                    devices = devices,
                    incomingRequest = incomingRequest,
                    isScanning = isScanning,
                    selectedFiles = selectedFilesState,
                    receivedFiles = receivedFiles,
                    statusNotice = statusNotice,
                    readiness = readiness,
                    permissionPromptMode = permissionPromptMode,
                    onPickMedia = {
                        pendingTargetEndpointId = null
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageAndVideo
                            )
                        )
                    },
                    onPickFile = {
                        pendingTargetEndpointId = null
                        filePickerLauncher.launch(arrayOf("*/*"))
                    },
                    onRemoveSelectedFile = { fileToRemove ->
                        selectedFilesState = selectedFilesState.filterNot { it.uri == fileToRemove.uri }
                    },
                    onClearSelectedFiles = {
                        selectedFilesState = emptyList()
                    },
                    onToggleScan = {
                        if (isScanning) {
                            transferManager.stopAirDrop()
                        } else {
                            launchMissingPermissions(startAfterGrant = true)
                        }
                    },
                    onRequestPermissions = {
                        launchMissingPermissions(startAfterGrant = true)
                    },
                    onConfirmRationale = {
                        permissionPromptMode = PermissionPromptMode.NONE
                        val missing = NearbyPermissionHelper.evaluateReadiness(this).missingPermissions
                        if (missing.isNotEmpty()) {
                            NearbyPermissionHelper.markPermissionsRequested(this)
                            permissionLauncher.launch(missing.toTypedArray())
                        }
                    },
                    onDismissPermissionPrompt = {
                        permissionPromptMode = PermissionPromptMode.NONE
                        pendingStartAfterPermission = false
                    },
                    onOpenAppSettings = {
                        permissionPromptMode = PermissionPromptMode.NONE
                        NearbyPermissionHelper.openAppSettings(this)
                    },
                    onOpenBluetoothSettings = {
                        NearbyPermissionHelper.openBluetoothSettings(this)
                    },
                    onOpenWifiSettings = {
                        NearbyPermissionHelper.openWifiSettings(this)
                    },
                    onOpenLocationSettings = {
                        NearbyPermissionHelper.openLocationSettings(this)
                    },
                    onRenameDevice = { newName ->
                        transferManager.updateDeviceName(newName)
                    },
                    onConnectDevice = { device ->
                        transferManager.connectToDevice(device.endpointId)
                    },
                    onDisconnectDevice = { device ->
                        transferManager.disconnectFromDevice(device.endpointId)
                    },
                    onSendToDevice = { device ->
                        if (selectedFilesState.isNotEmpty()) {
                            transferManager.sendFilesToDevice(device.endpointId, selectedFilesState)
                        } else {
                            pendingTargetEndpointId = device.endpointId
                            filePickerLauncher.launch(arrayOf("*/*"))
                        }
                    },
                    onAcceptIncoming = { endpointId ->
                        transferManager.acceptIncomingConnection(endpointId)
                    },
                    onDeclineIncoming = { endpointId ->
                        transferManager.rejectIncomingConnection(endpointId)
                    },
                    onOpenReceivedFile = { received ->
                        openReceivedFile(received)
                    },
                    onDismissNotice = {
                        transferManager.dismissNotice()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        transferManager.release()
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                val sharedUri = IntentCompat.getParcelableExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                )
                if (sharedUri != null) {
                    val file = resolveSelectedFile(this, sharedUri)
                    if (selectedFilesState.none { it.uri == file.uri }) {
                        selectedFilesState = selectedFilesState + file
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val sharedUris = IntentCompat.getParcelableArrayListExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                )
                if (!sharedUris.isNullOrEmpty()) {
                    val existing = selectedFilesState.mapTo(HashSet()) { it.uri }
                    val resolved = sharedUris
                        .filter { it !in existing }
                        .map { resolveSelectedFile(this, it) }
                    selectedFilesState = selectedFilesState + resolved
                }
            }
        }
    }

    private fun openReceivedFile(received: ReceivedFile) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(received.savedUri, received.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(viewIntent, received.fileName))
        } catch (_: ActivityNotFoundException) {
            transferManager.showNotice(
                message = getString(R.string.no_viewer_app_message),
                isError = false
            )
        } catch (_: Exception) {
            transferManager.showNotice(
                message = getString(R.string.no_viewer_app_message),
                isError = false
            )
        }
    }
}
