package fi.jspit.networkacceptance.device

import android.annotation.SuppressLint
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import fi.jspit.networkacceptance.core.NetworkInfo
import fi.jspit.networkacceptance.core.Transport
import fi.jspit.networkacceptance.core.canonicalAddress
import java.net.InetAddress

/** Reads what Android tells about the current connection. It sends nothing. */
class NetworkReader(private val context: Context) {
    private val connectivity = context.getSystemService<ConnectivityManager>()

    val hasNetwork: Boolean get() = connectivity?.activeNetwork != null

    val mayReadWifiName: Boolean
        get() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun read(withWifiName: Boolean): NetworkInfo {
        val network = connectivity?.activeNetwork ?: return NetworkInfo(Transport.NONE)
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return NetworkInfo(Transport.NONE)
        val link = connectivity.getLinkProperties(network)
        val wifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val info = NetworkInfo(
            transport = when {
                wifi -> Transport.WIFI
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Transport.CELLULAR
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Transport.ETHERNET
                else -> Transport.OTHER
            },
            vpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN),
            addresses = link?.linkAddresses.orEmpty().mapNotNull { a -> text(a.address)?.let { "$it/${a.prefixLength}" } },
            gateways = link?.routes.orEmpty().filter { it.isDefaultRoute }.mapNotNull { it.gateway }.filter { !it.isAnyLocalAddress }.mapNotNull(::text).distinct(),
            dnsServers = link?.dnsServers.orEmpty().mapNotNull(::text),
            privateDns = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && link?.isPrivateDnsActive == true,
            proxy = link?.httpProxy != null,
        )
        return if (wifi) withWifi(info, withWifiName && mayReadWifiName) else info
    }

    // The newer way gives the name only through a callback that keeps listening. One question is enough here.
    // UNKNOWN_SSID is a text copied into the application, so it works in older Androids too.
    @SuppressLint("InlinedApi")
    @Suppress("DEPRECATION")
    private fun withWifi(info: NetworkInfo, withName: Boolean): NetworkInfo {
        val wifi = context.applicationContext.getSystemService<WifiManager>()?.connectionInfo ?: return info
        return info.copy(
            wifiName = wifi.ssid?.takeIf { withName && it != WifiManager.UNKNOWN_SSID }?.removeSurrounding("\"")?.take(64),
            wifiFrequencyMhz = wifi.frequency.takeIf { it > 0 },
            wifiSignalDbm = wifi.rssi.takeIf { it in -126..0 },
            wifiSpeedMbps = wifi.linkSpeed.takeIf { it > 0 },
        )
    }

    private fun text(address: InetAddress): String? = address.hostAddress?.substringBefore('%')?.let(::canonicalAddress)
}
