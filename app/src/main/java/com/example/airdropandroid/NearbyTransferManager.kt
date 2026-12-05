package com.example.airdropandroid

import android.content.Context
import android.net.Uri
import android.os.Build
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TransferState {
    IDLE,
    SEARCHING,
    CONNECTING,
    WAITING_ACCEPT,
    TRANSFERRING,
    COMPLETED,
    DECLINED
}

data class NearbyDevice(
    val endpointId: String,
    val name: String,
    val state: TransferState = TransferState.IDLE,
    val progress: Float = 0f
)

data class IncomingRequest(
    val endpointId: String,
    val senderName: String
)

class NearbyTransferManager(private val context: Context) {

    private val client = Nearby.getConnectionsClient(context)
    private val serviceId = "com.example.airdropandroid.AIRDROP"
    private val localDeviceName: String = Build.MODEL ?: "Android Device"

    private val _devices = MutableStateFlow<List<NearbyDevice>>(emptyList())
    val devices: StateFlow<List<NearbyDevice>> = _devices.asStateFlow()

    private val _incomingRequest = MutableStateFlow<IncomingRequest?>(null)
    val incomingRequest: StateFlow<IncomingRequest?> = _incomingRequest.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var pendingFileUri: Uri? = null

    fun startAirDrop() {
        _isScanning.value = true
        val advertisingOptions = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_POINT_TO_POINT)
            .build()
        val discoveryOptions = DiscoveryOptions.Builder()
            .setStrategy(Strategy.P2P_POINT_TO_POINT)
            .build()

        client.startAdvertising(
            localDeviceName,
            serviceId,
            connectionLifecycleCallback,
            advertisingOptions
        )
        client.startDiscovery(
            serviceId,
            endpointDiscoveryCallback,
            discoveryOptions
        )
    }

    fun stopAirDrop() {
        _isScanning.value = false
        client.stopAdvertising()
        client.stopDiscovery()
        client.stopAllEndpoints()
        _devices.value = emptyList()
        _incomingRequest.value = null
    }

    fun sendFileToDevice(endpointId: String, fileUri: Uri) {
        pendingFileUri = fileUri
        updateDeviceState(endpointId, TransferState.CONNECTING, 0f)
        client.requestConnection(localDeviceName, endpointId, connectionLifecycleCallback)
    }

    fun acceptIncomingConnection(endpointId: String) {
        _incomingRequest.value = null
        client.acceptConnection(endpointId, payloadCallback)
        updateDeviceState(endpointId, TransferState.TRANSFERRING, 0f)
    }

    fun rejectIncomingConnection(endpointId: String) {
        _incomingRequest.value = null
        client.rejectConnection(endpointId)
        updateDeviceState(endpointId, TransferState.DECLINED, 0f)
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val current = _devices.value.toMutableList()
            if (current.none { it.endpointId == endpointId }) {
                current.add(
                    NearbyDevice(
                        endpointId = endpointId,
                        name = info.endpointName,
                        state = TransferState.IDLE
                    )
                )
                _devices.value = current
            }
        }

        override fun onEndpointLost(endpointId: String) {
            _devices.value = _devices.value.filterNot { it.endpointId == endpointId }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            if (info.isIncomingConnection) {
                _incomingRequest.value = IncomingRequest(endpointId, info.endpointName)
                updateDeviceState(endpointId, TransferState.WAITING_ACCEPT, 0f)
            } else {
                // Outgoing connection: auto-accept on sender side and wait for receiver
                client.acceptConnection(endpointId, payloadCallback)
                updateDeviceState(endpointId, TransferState.WAITING_ACCEPT, 0f)
            }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    val uri = pendingFileUri
                    if (uri != null) {
                        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                        if (pfd != null) {
                            updateDeviceState(endpointId, TransferState.TRANSFERRING, 0f)
                            client.sendPayload(endpointId, Payload.fromFile(pfd))
                        }
                        pendingFileUri = null
                    }
                }
                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> {
                    updateDeviceState(endpointId, TransferState.DECLINED, 0f)
                }
                else -> {
                    updateDeviceState(endpointId, TransferState.IDLE, 0f)
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            updateDeviceState(endpointId, TransferState.IDLE, 0f)
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type == Payload.Type.FILE) {
                updateDeviceState(endpointId, TransferState.TRANSFERRING, 0f)
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> {
                    val total = update.totalBytes.coerceAtLeast(1L)
                    val progress = (update.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    updateDeviceState(endpointId, TransferState.TRANSFERRING, progress)
                }
                PayloadTransferUpdate.Status.SUCCESS -> {
                    updateDeviceState(endpointId, TransferState.COMPLETED, 1f)
                }
                PayloadTransferUpdate.Status.FAILURE,
                PayloadTransferUpdate.Status.CANCELED -> {
                    updateDeviceState(endpointId, TransferState.DECLINED, 0f)
                }
            }
        }
    }

    private fun updateDeviceState(endpointId: String, state: TransferState, progress: Float) {
        _devices.value = _devices.value.map { device ->
            if (device.endpointId == endpointId) {
                device.copy(state = state, progress = progress)
            } else {
                device
            }
        }
    }
}
