package com.jim.sharetocomputer.ext

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.OpenableColumns
import com.jim.sharetocomputer.R
import com.jim.sharetocomputer.logging.MyLog
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale


internal fun Context.getAppName(): String = getString(R.string.app_name)

internal fun Context.getFileName(uri: Uri): String {
    var result: String? = null
    if (uri.scheme == "content") {
        contentResolver.query(uri, null, null, null, null).use { cursor ->
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    result = cursor.getString(index)
                }
            }
        }
    }
    if (result == null) {
        result = uri.path
        val cut = result!!.lastIndexOf('/')
        if (cut != -1) {
            result = result!!.substring(cut + 1)
        }
    }
    return result ?: "unknown"
}

internal fun Context.getFileSize(uri: Uri): Long {
    if (uri.scheme == "content") {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (index >= 0 && !cursor.isNull(index)) {
                            val size = cursor.getLong(index)
                            if (size >= 0L) return size
                        }
                    }
                }
        } catch (e: Exception) {
            MyLog.w("Failed to query file size for $uri", e)
        }
    } else if (uri.scheme == "file") {
        val path = uri.path
        if (path != null) {
            val file = File(path)
            if (file.exists()) return file.length()
        }
    }
    return -1L
}

internal fun Context.getIp(): String {
    val wifiManager =
        applicationContext?.getSystemService(Context.WIFI_SERVICE) as WifiManager?
    if (wifiManager != null) {
        @Suppress("DEPRECATION")
        val ipAddress = wifiManager.connectionInfo?.ipAddress ?: 0
        if (ipAddress != 0) {
            val ipAddressFormat = String.format(
                Locale.US,
                "%d.%d.%d.%d",
                ipAddress and 0xff,
                ipAddress shr 8 and 0xff,
                ipAddress shr 16 and 0xff,
                ipAddress shr 24 and 0xff
            )
            MyLog.i("IP address: $ipAddressFormat")
            return ipAddressFormat
        }
    }
    val fallbackIp = getAvailableLocalIps().firstOrNull()?.second
    if (fallbackIp != null) {
        MyLog.i("IP address (network interface): $fallbackIp")
        return fallbackIp
    }
    MyLog.e("Failed to get phone IP address")
    return "0.0.0.0"
}

internal fun getAvailableLocalIps(): List<Pair<String, String>> {
    val candidates = mutableListOf<Pair<String, String>>()
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
        for (intf in interfaces) {
            if (!intf.isUp || intf.isLoopback) continue
            for (addr in intf.inetAddresses) {
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val host = addr.hostAddress ?: continue
                    candidates.add(intf.name to host)
                }
            }
        }
    } catch (e: Exception) {
        MyLog.w("Failed to enumerate network interfaces", e)
    }
    return candidates.sortedBy { (name, _) ->
        when {
            name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap") -> 0
            name.startsWith("eth") || name.startsWith("rndis") || name.startsWith("usb") -> 1
            name.startsWith("tun") || name.startsWith("wg") || name.startsWith("ppp") -> 2
            else -> 3
        }
    }
}

internal fun Context.isHotspotEnabled(): Boolean {
    return try {
        val wifiManager =
            applicationContext?.getSystemService(Context.WIFI_SERVICE) as WifiManager?
                ?: return false
        val method = wifiManager.javaClass.getDeclaredMethod("isWifiApEnabled")
        method.isAccessible = true
        (method.invoke(wifiManager) as? Boolean) == true
    } catch (e: Exception) {
        false
    }
}

internal fun Context.getAppVersionName(): String {
    var v = ""
    try {
        v = packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (e: PackageManager.NameNotFoundException) {
    }
    return v
}

internal fun Context.getAppVersionCode(): Long {
    var v = 0L
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            v = packageManager.getPackageInfo(packageName, 0).longVersionCode
        } else {
            @Suppress("DEPRECATION")
            v = packageManager.getPackageInfo(packageName, 0).versionCode.toLong()
        }
    } catch (e: PackageManager.NameNotFoundException) {
    }
    return v
}

internal fun Context.isOnWifi(): Boolean {
    if (isHotspotEnabled()) return true
    val connectivityManager =
        getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager? ?: return false
    @Suppress("DEPRECATION")
    connectivityManager.allNetworks.forEach {
        val caps = connectivityManager.getNetworkCapabilities(it) ?: return@forEach
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        ) {
            return true
        }
    }
    return false
}

internal fun Context.convertDpToPx(dp: Float): Float {
    return dp * this.resources.displayMetrics.density
}
