package com.example.airdropandroid

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat

enum class PermissionCategory {
    BLUETOOTH,
    NEARBY_WIFI,
    LOCATION
}

data class PermissionGroupStatus(
    val category: PermissionCategory,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val permissions: List<String>,
    val isGranted: Boolean
)

data class RadioStatus(
    val isBluetoothEnabled: Boolean,
    val isWifiEnabled: Boolean,
    val isLocationEnabled: Boolean,
    val locationServiceRequired: Boolean
) {
    val allReady: Boolean
        get() = isBluetoothEnabled && isWifiEnabled && (!locationServiceRequired || isLocationEnabled)
}

data class NearbyReadinessState(
    val permissionGroups: List<PermissionGroupStatus>,
    val missingPermissions: List<String>,
    val shouldShowRationale: Boolean,
    val isPermanentlyDenied: Boolean,
    val radioStatus: RadioStatus
) {
    val allPermissionsGranted: Boolean
        get() = missingPermissions.isEmpty()
}

private data class PermissionGroupSpec(
    val category: PermissionCategory,
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    val permissions: List<String>
)

object NearbyPermissionHelper {

    private const val PREFS_NAME = "airdrop_permission_prefs"
    private const val KEY_HAS_REQUESTED = "has_requested_permissions"

    fun hasRequestedPermissionsBefore(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_HAS_REQUESTED, false)
    }

    fun markPermissionsRequested(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HAS_REQUESTED, true)
            .apply()
    }

    fun requiredPermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
        return requiredPermissionGroups(sdkInt).flatMap { it.permissions }
    }

    private fun requiredPermissionGroups(sdkInt: Int): List<PermissionGroupSpec> {
        val groups = mutableListOf<PermissionGroupSpec>()

        if (sdkInt >= Build.VERSION_CODES.S) {
            groups.add(
                PermissionGroupSpec(
                    category = PermissionCategory.BLUETOOTH,
                    titleRes = R.string.perm_bluetooth_title,
                    descriptionRes = R.string.perm_bluetooth_desc,
                    permissions = listOf(
                        Manifest.permission.BLUETOOTH_SCAN,
                        Manifest.permission.BLUETOOTH_ADVERTISE,
                        Manifest.permission.BLUETOOTH_CONNECT
                    )
                )
            )
        }

        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            groups.add(
                PermissionGroupSpec(
                    category = PermissionCategory.NEARBY_WIFI,
                    titleRes = R.string.perm_wifi_title,
                    descriptionRes = R.string.perm_wifi_desc,
                    permissions = listOf(Manifest.permission.NEARBY_WIFI_DEVICES)
                )
            )
        }

        if (sdkInt <= Build.VERSION_CODES.S_V2) {
            groups.add(
                PermissionGroupSpec(
                    category = PermissionCategory.LOCATION,
                    titleRes = R.string.perm_location_title,
                    descriptionRes = R.string.perm_location_desc,
                    permissions = listOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            )
        }

        return groups
    }

    fun evaluateReadiness(activity: Activity): NearbyReadinessState {
        val sdkInt = Build.VERSION.SDK_INT
        val groups = requiredPermissionGroups(sdkInt).map { spec ->
            val granted = spec.permissions.all { perm ->
                ContextCompat.checkSelfPermission(activity, perm) ==
                    PackageManager.PERMISSION_GRANTED
            }
            PermissionGroupStatus(
                category = spec.category,
                titleRes = spec.titleRes,
                descriptionRes = spec.descriptionRes,
                permissions = spec.permissions,
                isGranted = granted
            )
        }

        val missing = groups
            .flatMap { it.permissions }
            .filter { perm ->
                ContextCompat.checkSelfPermission(activity, perm) !=
                    PackageManager.PERMISSION_GRANTED
            }

        val shouldShowRationale = missing.any { perm ->
            ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
        }

        val requestedBefore = hasRequestedPermissionsBefore(activity)
        val isPermanentlyDenied = requestedBefore && missing.isNotEmpty() && !shouldShowRationale

        return NearbyReadinessState(
            permissionGroups = groups,
            missingPermissions = missing,
            shouldShowRationale = shouldShowRationale,
            isPermanentlyDenied = isPermanentlyDenied,
            radioStatus = checkRadioStatus(activity, sdkInt)
        )
    }

    private fun checkRadioStatus(context: Context, sdkInt: Int): RadioStatus {
        val bluetoothEnabled = try {
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            btManager?.adapter?.isEnabled ?: false
        } catch (_: SecurityException) {
            true
        } catch (_: Exception) {
            false
        }

        val wifiEnabled = try {
            val wifiManager =
                context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifiManager?.isWifiEnabled ?: false
        } catch (_: Exception) {
            false
        }

        val locationRequired = sdkInt <= Build.VERSION_CODES.S_V2
        val locationEnabled = try {
            val locationManager =
                context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (locationManager != null) {
                LocationManagerCompat.isLocationEnabled(locationManager)
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }

        return RadioStatus(
            isBluetoothEnabled = bluetoothEnabled,
            isWifiEnabled = wifiEnabled,
            isLocationEnabled = locationEnabled,
            locationServiceRequired = locationRequired
        )
    }

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        safeStartActivity(context, intent)
    }

    fun openBluetoothSettings(context: Context) {
        safeStartActivity(context, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }

    fun openWifiSettings(context: Context) {
        safeStartActivity(context, Intent(Settings.ACTION_WIFI_SETTINGS))
    }

    fun openLocationSettings(context: Context) {
        safeStartActivity(context, Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }

    private fun safeStartActivity(context: Context, intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            // Fallback to general Settings if a specific panel is unavailable.
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
            }
        }
    }
}
