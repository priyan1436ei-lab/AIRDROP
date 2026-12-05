package com.example.airdropandroid

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class TransferState {
    IDLE,
    SEARCHING,
    CONNECTING,
    WAITING_ACCEPT,
    CONNECTED,
    TRANSFERRING,
    COMPLETED,
    DECLINED,
    FAILED
}

enum class TransferDirection {
    NONE,
    SENDING,
    RECEIVING
}

data class SelectedFile(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String
)

data class NearbyDevice(
    val endpointId: String,
    val name: String,
    val state: TransferState = TransferState.IDLE,
    val direction: TransferDirection = TransferDirection.NONE,
    val progress: Float = 0f,
    val activeFileName: String? = null,
    val isConnected: Boolean = false
)

data class IncomingRequest(
    val endpointId: String,
    val senderName: String,
    val authenticationDigits: String = ""
)

data class ReceivedFile(
    val id: Long,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val senderName: String,
    val savedUri: Uri,
    val receivedAtMillis: Long
)

data class StatusNotice(
    val message: String,
    val isError: Boolean = false
)

private data class IncomingFileMeta(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)

fun resolveSelectedFile(context: Context, uri: Uri): SelectedFile {
    var displayName: String? = null
    var sizeBytes = -1L

    try {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0) {
                    displayName = cursor.getString(nameIndex)
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    sizeBytes = cursor.getLong(sizeIndex)
                }
            }
        }
    } catch (_: Exception) {
        // Fall back to URI metadata below.
    }

    val safeName = displayName?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
            ?.takeIf { it.isNotBlank() }
        ?: "Shared_File"
    val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"

    return SelectedFile(
        uri = uri,
        displayName = safeName,
        sizeBytes = sizeBytes.coerceAtLeast(0L),
        mimeType = mimeType
    )
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "Unknown size"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format("%.2f GB", bytes / gb)
        bytes >= mb -> String.format("%.1f MB", bytes / mb)
        bytes >= kb -> String.format("%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

class NearbyTransferManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val client = Nearby.getConnectionsClient(appContext)
    private val serviceId = "com.example.airdropandroid.AIRDROP"
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val defaultDeviceName: String =
        Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android Device"

    private val _deviceName = MutableStateFlow(
        prefs.getString(KEY_DEVICE_NAME, defaultDeviceName)?.takeIf { it.isNotBlank() }
            ?: defaultDeviceName
    )
    val deviceName: StateFlow<String> = _deviceName.asStateFlow()

    private val _devices = MutableStateFlow<List<NearbyDevice>>(emptyList())
    val devices: StateFlow<List<NearbyDevice>> = _devices.asStateFlow()

    private val _incomingRequest = MutableStateFlow<IncomingRequest?>(null)
    val incomingRequest: StateFlow<IncomingRequest?> = _incomingRequest.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _receivedFiles = MutableStateFlow<List<ReceivedFile>>(emptyList())
    val receivedFiles: StateFlow<List<ReceivedFile>> = _receivedFiles.asStateFlow()

    private val _statusNotice = MutableStateFlow<StatusNotice?>(null)
    val statusNotice: StateFlow<StatusNotice?> = _statusNotice.asStateFlow()

    private var advertisingActive = false
    private var discoveringActive = false

    private val connectedEndpoints = ConcurrentHashMap.newKeySet<String>()
    private val endpointNames = ConcurrentHashMap<String, String>()
    private val pendingFileQueues = ConcurrentHashMap<String, ArrayDeque<SelectedFile>>()
    private val batchTotals = ConcurrentHashMap<String, Int>()
    private val batchSentCount = ConcurrentHashMap<String, Int>()
    private val outgoingFileNames = ConcurrentHashMap<Long, String>()
    private val incomingFilePayloads = ConcurrentHashMap<Long, Payload>()
    private val incomingFileMeta = ConcurrentHashMap<Long, IncomingFileMeta>()
    private val completedIncomingPayloads = ConcurrentHashMap.newKeySet<Long>()
    private val payloadEndpoints = ConcurrentHashMap<Long, String>()

    fun dismissNotice() {
        _statusNotice.value = null
    }

    fun showNotice(message: String, isError: Boolean = false) {
        _statusNotice.value = StatusNotice(message = message, isError = isError)
    }

    fun updateDeviceName(newName: String) {
        val cleaned = newName.trim().take(32)
        if (cleaned.isEmpty()) return
        prefs.edit().putString(KEY_DEVICE_NAME, cleaned).apply()
        _deviceName.value = cleaned
        if (_isScanning.value) {
            client.stopAdvertising()
            advertisingActive = false
            startAdvertisingInternal()
        }
    }

    fun startAirDrop() {
        _statusNotice.value = null
        _isScanning.value = true
        startAdvertisingInternal()
        startDiscoveryInternal()
    }

    private fun startAdvertisingInternal() {
        val advertisingOptions = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_POINT_TO_POINT)
            .build()

        client.startAdvertising(
            _deviceName.value,
            serviceId,
            connectionLifecycleCallback,
            advertisingOptions
        ).addOnSuccessListener {
            advertisingActive = true
            _isScanning.value = true
        }.addOnFailureListener { error ->
            if (isAlreadyActiveError(error)) {
                advertisingActive = true
                _isScanning.value = true
            } else {
                advertisingActive = false
                handleNearbyFailure("advertising", error)
            }
        }
    }

    private fun startDiscoveryInternal() {
        val discoveryOptions = DiscoveryOptions.Builder()
            .setStrategy(Strategy.P2P_POINT_TO_POINT)
            .build()

        client.startDiscovery(
            serviceId,
            endpointDiscoveryCallback,
            discoveryOptions
        ).addOnSuccessListener {
            discoveringActive = true
            _isScanning.value = true
        }.addOnFailureListener { error ->
            if (isAlreadyActiveError(error)) {
                discoveringActive = true
                _isScanning.value = true
            } else {
                discoveringActive = false
                handleNearbyFailure("discovery", error)
            }
        }
    }

    fun stopAirDrop() {
        advertisingActive = false
        discoveringActive = false
        _isScanning.value = false
        try {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
        } catch (_: Exception) {
            // Safe cleanup if Play Services is unavailable.
        }
        connectedEndpoints.clear()
        endpointNames.clear()
        pendingFileQueues.clear()
        batchTotals.clear()
        batchSentCount.clear()
        outgoingFileNames.clear()
        incomingFilePayloads.clear()
        incomingFileMeta.clear()
        completedIncomingPayloads.clear()
        payloadEndpoints.clear()
        _devices.value = emptyList()
        _incomingRequest.value = null
    }

    fun release() {
        stopAirDrop()
        scope.cancel()
    }

    fun connectToDevice(endpointId: String) {
        _statusNotice.value = null
        val peerName = endpointNames[endpointId] ?: "device"

        if (connectedEndpoints.contains(endpointId)) {
            updateDeviceState(
                endpointId = endpointId,
                state = TransferState.CONNECTED,
                direction = TransferDirection.NONE,
                progress = 0f,
                isConnected = true
            )
            showNotice("Already connected to $peerName.")
            return
        }

        updateDeviceState(
            endpointId = endpointId,
            state = TransferState.CONNECTING,
            direction = TransferDirection.NONE,
            progress = 0f,
            isConnected = false
        )

        client.requestConnection(_deviceName.value, endpointId, connectionLifecycleCallback)
            .addOnFailureListener { error ->
                val statusCode = (error as? ApiException)?.statusCode
                if (statusCode == ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT) {
                    connectedEndpoints.add(endpointId)
                    updateDeviceState(
                        endpointId = endpointId,
                        state = TransferState.CONNECTED,
                        direction = TransferDirection.NONE,
                        progress = 0f,
                        isConnected = true
                    )
                } else {
                    updateDeviceState(
                        endpointId = endpointId,
                        state = TransferState.FAILED,
                        direction = TransferDirection.NONE,
                        progress = 0f,
                        isConnected = false
                    )
                    showNotice(
                        message = friendlyErrorMessage("connection", error),
                        isError = true
                    )
                }
            }
    }

    fun disconnectFromDevice(endpointId: String) {
        val peerName = endpointNames[endpointId] ?: "device"
        clearPendingQueue(endpointId)
        connectedEndpoints.remove(endpointId)
        try {
            client.disconnectFromEndpoint(endpointId)
        } catch (_: Exception) {
        }
        if (_incomingRequest.value?.endpointId == endpointId) {
            _incomingRequest.value = null
        }
        updateDeviceState(
            endpointId = endpointId,
            state = TransferState.IDLE,
            direction = TransferDirection.NONE,
            progress = 0f,
            isConnected = false
        )
        showNotice("Disconnected from $peerName.")
    }

    fun sendFileToDevice(endpointId: String, file: SelectedFile) {
        sendFilesToDevice(endpointId, listOf(file))
    }

    fun sendFilesToDevice(endpointId: String, files: List<SelectedFile>) {
        if (files.isEmpty()) return
        _statusNotice.value = null

        val queue = pendingFileQueues.computeIfAbsent(endpointId) { ArrayDeque() }
        synchronized(queue) {
            queue.addAll(files)
        }
        batchTotals[endpointId] = (batchTotals[endpointId] ?: 0) + files.size
        batchSentCount.putIfAbsent(endpointId, 0)

        val firstFile = files.first()
        if (connectedEndpoints.contains(endpointId)) {
            transmitNextPendingFile(endpointId)
            return
        }

        updateDeviceState(
            endpointId = endpointId,
            state = TransferState.CONNECTING,
            direction = TransferDirection.SENDING,
            progress = 0f,
            activeFileName = firstFile.displayName
        )

        client.requestConnection(_deviceName.value, endpointId, connectionLifecycleCallback)
            .addOnFailureListener { error ->
                val statusCode = (error as? ApiException)?.statusCode
                if (statusCode == ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT) {
                    connectedEndpoints.add(endpointId)
                    transmitNextPendingFile(endpointId)
                } else {
                    clearPendingQueue(endpointId)
                    updateDeviceState(
                        endpointId = endpointId,
                        state = TransferState.FAILED,
                        direction = TransferDirection.SENDING,
                        progress = 0f,
                        activeFileName = firstFile.displayName
                    )
                    showNotice(
                        message = friendlyErrorMessage("connection", error),
                        isError = true
                    )
                }
            }
    }

    private fun clearPendingQueue(endpointId: String) {
        pendingFileQueues.remove(endpointId)
        batchTotals.remove(endpointId)
        batchSentCount.remove(endpointId)
    }

    private fun hasPendingFiles(endpointId: String): Boolean {
        val queue = pendingFileQueues[endpointId] ?: return false
        return synchronized(queue) { queue.isNotEmpty() }
    }

    fun acceptIncomingConnection(endpointId: String) {
        _incomingRequest.value = null
        client.acceptConnection(endpointId, payloadCallback)
            .addOnSuccessListener {
                updateDeviceState(
                    endpointId = endpointId,
                    state = TransferState.CONNECTING,
                    direction = TransferDirection.RECEIVING,
                    progress = 0f
                )
            }
            .addOnFailureListener { error ->
                updateDeviceState(
                    endpointId = endpointId,
                    state = TransferState.FAILED,
                    direction = TransferDirection.RECEIVING,
                    progress = 0f,
                    isConnected = false
                )
                showNotice(friendlyErrorMessage("accepting transfer", error), isError = true)
            }
    }

    fun rejectIncomingConnection(endpointId: String) {
        _incomingRequest.value = null
        client.rejectConnection(endpointId)
        updateDeviceState(
            endpointId = endpointId,
            state = TransferState.DECLINED,
            direction = TransferDirection.RECEIVING,
            progress = 0f,
            isConnected = false
        )
    }

    private fun transmitNextPendingFile(endpointId: String) {
        val queue = pendingFileQueues[endpointId] ?: return
        val file = synchronized(queue) {
            if (queue.isEmpty()) null else queue.removeFirst()
        } ?: return

        var pfd: ParcelFileDescriptor? = null
        try {
            pfd = appContext.contentResolver.openFileDescriptor(file.uri, "r")
            if (pfd == null) {
                clearPendingQueue(endpointId)
                updateDeviceState(
                    endpointId = endpointId,
                    state = TransferState.FAILED,
                    direction = TransferDirection.SENDING,
                    progress = 0f,
                    activeFileName = file.displayName
                )
                showNotice("Unable to open \"${file.displayName}\".", isError = true)
                return
            }

            val filePayload = Payload.fromFile(pfd)
            val safeName = file.displayName.replace("|", "_")
            val safeMime = file.mimeType.replace("|", "_")
            val metaString = "META|${filePayload.id}|$safeName|$safeMime|${file.sizeBytes}"
            val metaPayload = Payload.fromBytes(metaString.toByteArray(Charsets.UTF_8))

            outgoingFileNames[filePayload.id] = file.displayName
            payloadEndpoints[filePayload.id] = endpointId

            updateDeviceState(
                endpointId = endpointId,
                state = TransferState.TRANSFERRING,
                direction = TransferDirection.SENDING,
                progress = 0f,
                activeFileName = file.displayName
            )

            client.sendPayload(endpointId, metaPayload)
            client.sendPayload(endpointId, filePayload)
                .addOnFailureListener { error ->
                    outgoingFileNames.remove(filePayload.id)
                    payloadEndpoints.remove(filePayload.id)
                    clearPendingQueue(endpointId)
                    updateDeviceState(
                        endpointId = endpointId,
                        state = TransferState.FAILED,
                        direction = TransferDirection.SENDING,
                        progress = 0f,
                        activeFileName = file.displayName
                    )
                    showNotice(friendlyErrorMessage("sending file", error), isError = true)
                }
        } catch (e: Exception) {
            try {
                pfd?.close()
            } catch (_: Exception) {
            }
            clearPendingQueue(endpointId)
            updateDeviceState(
                endpointId = endpointId,
                state = TransferState.FAILED,
                direction = TransferDirection.SENDING,
                progress = 0f,
                activeFileName = file.displayName
            )
            showNotice("Could not read \"${file.displayName}\": ${e.localizedMessage ?: "error"}", isError = true)
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            endpointNames[endpointId] = info.endpointName
            upsertDevice(endpointId, info.endpointName)
        }

        override fun onEndpointLost(endpointId: String) {
            if (!connectedEndpoints.contains(endpointId)) {
                _devices.value = _devices.value.filterNot { it.endpointId == endpointId }
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            endpointNames[endpointId] = info.endpointName
            upsertDevice(endpointId, info.endpointName)

            if (info.isIncomingConnection) {
                _incomingRequest.value = IncomingRequest(
                    endpointId = endpointId,
                    senderName = info.endpointName,
                    authenticationDigits = info.authenticationDigits
                )
                updateDeviceState(
                    endpointId = endpointId,
                    state = TransferState.WAITING_ACCEPT,
                    direction = TransferDirection.RECEIVING,
                    progress = 0f
                )
            } else {
                client.acceptConnection(endpointId, payloadCallback)
                updateDeviceState(
                    endpointId = endpointId,
                    state = TransferState.WAITING_ACCEPT,
                    direction = TransferDirection.SENDING,
                    progress = 0f
                )
            }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    connectedEndpoints.add(endpointId)
                    val peerName = endpointNames[endpointId] ?: "Device"
                    if (hasPendingFiles(endpointId)) {
                        updateDeviceState(
                            endpointId = endpointId,
                            isConnected = true
                        )
                        transmitNextPendingFile(endpointId)
                    } else {
                        updateDeviceState(
                            endpointId = endpointId,
                            state = TransferState.CONNECTED,
                            direction = TransferDirection.NONE,
                            progress = 0f,
                            isConnected = true
                        )
                        showNotice("Connected to $peerName. Ready to share files.")
                    }
                }
                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> {
                    clearPendingQueue(endpointId)
                    val peerName = endpointNames[endpointId] ?: "Device"
                    updateDeviceState(
                        endpointId = endpointId,
                        state = TransferState.DECLINED,
                        progress = 0f,
                        isConnected = false
                    )
                    showNotice("$peerName declined the connection.", isError = true)
                }
                else -> {
                    clearPendingQueue(endpointId)
                    updateDeviceState(
                        endpointId = endpointId,
                        state = TransferState.FAILED,
                        progress = 0f,
                        isConnected = false
                    )
                    showNotice("Connection failed (code ${result.status.statusCode}).", isError = true)
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectedEndpoints.remove(endpointId)
            clearPendingQueue(endpointId)
            if (_incomingRequest.value?.endpointId == endpointId) {
                _incomingRequest.value = null
            }
            val current = _devices.value.find { it.endpointId == endpointId }
            if (current != null &&
                current.state != TransferState.COMPLETED &&
                current.state != TransferState.DECLINED
            ) {
                updateDeviceState(
                    endpointId = endpointId,
                    state = TransferState.IDLE,
                    direction = TransferDirection.NONE,
                    progress = 0f,
                    isConnected = false
                )
            } else {
                updateDeviceState(
                    endpointId = endpointId,
                    isConnected = false
                )
            }
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> {
                    val text = payload.asBytes()?.toString(Charsets.UTF_8) ?: return
                    if (text.startsWith("META|")) {
                        val parts = text.split("|", limit = 5)
                        if (parts.size >= 5) {
                            val filePayloadId = parts[1].toLongOrNull() ?: return
                            val fileName = parts[2].ifBlank { "Received_File" }
                            val mimeType = parts[3].ifBlank { "application/octet-stream" }
                            val sizeBytes = parts[4].toLongOrNull() ?: 0L

                            incomingFileMeta[filePayloadId] = IncomingFileMeta(
                                fileName = fileName,
                                mimeType = mimeType,
                                sizeBytes = sizeBytes
                            )
                            updateDeviceState(
                                endpointId = endpointId,
                                activeFileName = fileName
                            )

                            if (completedIncomingPayloads.remove(filePayloadId)) {
                                finalizeIncomingFile(endpointId, filePayloadId)
                            }
                        }
                    }
                }
                Payload.Type.FILE -> {
                    incomingFilePayloads[payload.id] = payload
                    payloadEndpoints[payload.id] = endpointId
                    val meta = incomingFileMeta[payload.id]
                    updateDeviceState(
                        endpointId = endpointId,
                        state = TransferState.TRANSFERRING,
                        direction = TransferDirection.RECEIVING,
                        progress = 0f,
                        activeFileName = meta?.fileName
                    )
                }
                else -> Unit
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            val payloadId = update.payloadId
            val isIncomingFile = incomingFilePayloads.containsKey(payloadId)
            val isOutgoingFile = outgoingFileNames.containsKey(payloadId)
            if (!isIncomingFile && !isOutgoingFile) {
                return
            }

            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> {
                    val total = update.totalBytes.coerceAtLeast(1L)
                    val progress = (update.bytesTransferred.toFloat() / total.toFloat())
                        .coerceIn(0f, 1f)
                    updateDeviceState(
                        endpointId = endpointId,
                        state = TransferState.TRANSFERRING,
                        direction = if (isIncomingFile) {
                            TransferDirection.RECEIVING
                        } else {
                            TransferDirection.SENDING
                        },
                        progress = progress
                    )
                }
                PayloadTransferUpdate.Status.SUCCESS -> {
                    if (isIncomingFile) {
                        if (incomingFileMeta.containsKey(payloadId)) {
                            finalizeIncomingFile(endpointId, payloadId)
                        } else {
                            completedIncomingPayloads.add(payloadId)
                            scope.launch {
                                delay(600L)
                                if (completedIncomingPayloads.remove(payloadId)) {
                                    finalizeIncomingFile(endpointId, payloadId)
                                }
                            }
                        }
                    } else {
                        val fileName = outgoingFileNames.remove(payloadId) ?: "File"
                        payloadEndpoints.remove(payloadId)
                        val sentSoFar = (batchSentCount[endpointId] ?: 0) + 1
                        batchSentCount[endpointId] = sentSoFar
                        val totalInBatch = batchTotals[endpointId] ?: sentSoFar

                        if (hasPendingFiles(endpointId)) {
                            transmitNextPendingFile(endpointId)
                        } else {
                            clearPendingQueue(endpointId)
                            val peerName = endpointNames[endpointId] ?: "device"
                            updateDeviceState(
                                endpointId = endpointId,
                                state = TransferState.COMPLETED,
                                direction = TransferDirection.SENDING,
                                progress = 1f,
                                activeFileName = fileName
                            )
                            val message = if (totalInBatch > 1) {
                                "Sent $totalInBatch files to $peerName."
                            } else {
                                "Sent \"$fileName\" to $peerName."
                            }
                            showNotice(message)
                        }
                    }
                }
                PayloadTransferUpdate.Status.FAILURE,
                PayloadTransferUpdate.Status.CANCELED -> {
                    incomingFilePayloads.remove(payloadId)
                    incomingFileMeta.remove(payloadId)
                    outgoingFileNames.remove(payloadId)
                    payloadEndpoints.remove(payloadId)
                    completedIncomingPayloads.remove(payloadId)
                    if (!isIncomingFile) {
                        clearPendingQueue(endpointId)
                    }
                    updateDeviceState(
                        endpointId = endpointId,
                        state = TransferState.FAILED,
                        progress = 0f
                    )
                    showNotice("File transfer was canceled or failed.", isError = true)
                }
            }
        }
    }

    private fun finalizeIncomingFile(endpointId: String, payloadId: Long) {
        val payload = incomingFilePayloads.remove(payloadId) ?: return
        val meta = incomingFileMeta.remove(payloadId)
        payloadEndpoints.remove(payloadId)

        val fileName = sanitizeFileName(meta?.fileName ?: "AirDrop_${System.currentTimeMillis()}")
        val mimeType = meta?.mimeType ?: "application/octet-stream"
        val senderName = endpointNames[endpointId] ?: "Nearby Device"

        scope.launch {
            val savedResult = savePayloadToDownloads(payload, fileName, mimeType)
            if (savedResult != null) {
                val (savedUri, writtenBytes) = savedResult
                val entry = ReceivedFile(
                    id = payloadId,
                    fileName = fileName,
                    mimeType = mimeType,
                    sizeBytes = writtenBytes.takeIf { it > 0L } ?: (meta?.sizeBytes ?: 0L),
                    senderName = senderName,
                    savedUri = savedUri,
                    receivedAtMillis = System.currentTimeMillis()
                )
                _receivedFiles.value = listOf(entry) + _receivedFiles.value
                updateDeviceState(
                    endpointId = endpointId,
                    state = TransferState.COMPLETED,
                    direction = TransferDirection.RECEIVING,
                    progress = 1f,
                    activeFileName = fileName
                )
                showNotice("Saved \"$fileName\" to Downloads/AirDrop.")
            } else {
                updateDeviceState(
                    endpointId = endpointId,
                    state = TransferState.FAILED,
                    direction = TransferDirection.RECEIVING,
                    progress = 0f,
                    activeFileName = fileName
                )
                showNotice("Received \"$fileName\" but could not save to Downloads.", isError = true)
            }
        }
    }

    private fun savePayloadToDownloads(
        payload: Payload,
        fileName: String,
        mimeType: String
    ): Pair<Uri, Long>? {
        val payloadFile = payload.asFile() ?: return null
        val sourceUri = payloadFile.asUri()

        val inputStream: InputStream = try {
            if (sourceUri != null) {
                appContext.contentResolver.openInputStream(sourceUri)
            } else {
                payloadFile.asParcelFileDescriptor()?.let {
                    ParcelFileDescriptor.AutoCloseInputStream(it)
                }
            }
        } catch (_: Exception) {
            null
        } ?: return null

        return try {
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveViaMediaStore(inputStream, fileName, mimeType)
            } else {
                saveViaAppDownloads(inputStream, fileName)
            }
            if (sourceUri != null) {
                try {
                    appContext.contentResolver.delete(sourceUri, null, null)
                } catch (_: Exception) {
                }
            }
            result
        } catch (_: Exception) {
            null
        } finally {
            try {
                inputStream.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun saveViaMediaStore(
        inputStream: InputStream,
        fileName: String,
        mimeType: String
    ): Pair<Uri, Long>? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = appContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AirDrop")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return null

        var totalBytes = 0L
        try {
            resolver.openOutputStream(destUri)?.use { out ->
                totalBytes = inputStream.copyTo(out)
            } ?: return null

            val doneValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(destUri, doneValues, null, null)
            return destUri to totalBytes
        } catch (e: Exception) {
            try {
                resolver.delete(destUri, null, null)
            } catch (_: Exception) {
            }
            throw e
        }
    }

    private fun saveViaAppDownloads(
        inputStream: InputStream,
        fileName: String
    ): Pair<Uri, Long>? {
        val baseDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: appContext.filesDir
        val targetDir = File(baseDir, "AirDrop").apply { mkdirs() }
        val targetFile = uniqueFile(targetDir, fileName)
        var totalBytes = 0L
        FileOutputStream(targetFile).use { out ->
            totalBytes = inputStream.copyTo(out)
        }
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            targetFile
        )
        return uri to totalBytes
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dotIndex = name.lastIndexOf('.')
        val base = if (dotIndex > 0) name.substring(0, dotIndex) else name
        val ext = if (dotIndex > 0) name.substring(dotIndex) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$index$ext")
            index++
        }
        return candidate
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        return cleaned.ifEmpty { "AirDrop_File" }
    }

    private fun upsertDevice(endpointId: String, name: String) {
        val current = _devices.value.toMutableList()
        val index = current.indexOfFirst { it.endpointId == endpointId }
        if (index >= 0) {
            current[index] = current[index].copy(name = name)
        } else {
            current.add(NearbyDevice(endpointId = endpointId, name = name))
        }
        _devices.value = current
    }

    private fun updateDeviceState(
        endpointId: String,
        state: TransferState? = null,
        direction: TransferDirection? = null,
        progress: Float? = null,
        activeFileName: String? = null,
        isConnected: Boolean? = null
    ) {
        _devices.value = _devices.value.map { device ->
            if (device.endpointId == endpointId) {
                device.copy(
                    state = state ?: device.state,
                    direction = direction ?: device.direction,
                    progress = progress ?: device.progress,
                    activeFileName = activeFileName ?: device.activeFileName,
                    isConnected = isConnected ?: device.isConnected
                )
            } else {
                device
            }
        }
    }

    private fun isAlreadyActiveError(error: Exception): Boolean {
        val code = (error as? ApiException)?.statusCode
        return code == ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING ||
            code == ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING
    }

    private fun handleNearbyFailure(action: String, error: Exception) {
        if (!advertisingActive && !discoveringActive) {
            _isScanning.value = false
        }
        showNotice(friendlyErrorMessage(action, error), isError = true)
    }

    private fun friendlyErrorMessage(action: String, error: Exception): String {
        val code = (error as? ApiException)?.statusCode
        return when (code) {
            ConnectionsStatusCodes.STATUS_RADIO_ERROR ->
                "Bluetooth or Wi-Fi radio is unavailable or off. Enable both to start AirDrop."
            ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH,
            ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_SCAN,
            ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_ADVERTISE,
            ConnectionsStatusCodes.MISSING_PERMISSION_BLUETOOTH_CONNECT,
            ConnectionsStatusCodes.MISSING_PERMISSION_ACCESS_FINE_LOCATION,
            ConnectionsStatusCodes.MISSING_PERMISSION_NEARBY_WIFI_DEVICES ->
                "Nearby Bluetooth or Wi-Fi permissions are missing."
            else ->
                "Nearby $action unavailable on this device (${error.localizedMessage ?: "error"})."
        }
    }

    companion object {
        private const val PREFS_NAME = "airdrop_prefs"
        private const val KEY_DEVICE_NAME = "device_name"
    }
}
