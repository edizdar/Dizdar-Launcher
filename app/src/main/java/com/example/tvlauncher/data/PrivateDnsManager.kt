package com.example.tvlauncher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Locale

data class DnsPreset(
    val id: String,
    val name: String,
    val hostname: String,
    val descTr: String,
    val descEn: String
)

data class PrivateDnsState(
    val isSupported: Boolean,
    val mode: String,
    val specifier: String,
    val networkActive: Boolean,
    val networkServer: String,
    val hasPermission: Boolean
)

object PrivateDnsManager {

    const val MODE_OFF = "off"
    const val MODE_AUTO = "opportunistic"
    const val MODE_HOSTNAME = "hostname"

    private val IPV4_REGEX = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")
    private val LABEL_REGEX = Regex("""^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$""")
    private val TLD_REGEX = Regex("""^[a-z]{2,63}$""")

    val presets = listOf(
        DnsPreset("cloudflare", "Cloudflare DNS", "one.one.one.one", "En hızlı, gizlilik odaklı DNS-over-TLS", "Fastest privacy-first DNS-over-TLS"),
        DnsPreset("adguard", "AdGuard DNS", "dns.adguard-dns.com", "Reklam, pop-up ve izleyici engelleme", "Ad, pop-up, and tracker blocking"),
        DnsPreset("google", "Google Public DNS", "dns.google", "Yüksek kararlılık ve küresel erişim", "High reliability and global reach"),
        DnsPreset("quad9", "Quad9 Security", "dns.quad9.net", "Zararlı yazılım ve kimlik avı koruması", "Malware and phishing protection"),
        DnsPreset("cloudflare_sec", "Cloudflare Security", "security.cloudflare-dns.com", "Cloudflare hızı + zararlı site engeli", "Cloudflare speed + malware blocking"),
        DnsPreset("mullvad", "Mullvad AdBlock DNS", "adblock.dns.mullvad.net", "Kayıt tutmayan, reklam engelleyici DNS", "No-log DNS with ad & tracker blocking")
    )

    internal fun isValidDotHostname(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase(Locale.ROOT)
        if (host.isBlank() || host.length > 253) return false
        if (host.contains(" ") || host.contains("/") || host.contains(":")) return false
        if (host.startsWith(".") || host.endsWith(".") || host.contains("..")) return false
        if (IPV4_REGEX.matches(host)) return false

        val labels = host.split(".")
        if (labels.size < 2) return false
        if (labels.any { !LABEL_REGEX.matches(it) }) return false
        if (!TLD_REGEX.matches(labels.last())) return false
        return true
    }

    fun hasWriteSecureSettings(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun readState(context: Context): PrivateDnsState {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return PrivateDnsState(false, MODE_OFF, "", false, "", false)
        }
        val cr = context.contentResolver
        val mode = runCatching { Settings.Global.getString(cr, "private_dns_mode") }
            .getOrNull()?.ifBlank { MODE_AUTO } ?: MODE_AUTO
        val specifier = runCatching { Settings.Global.getString(cr, "private_dns_specifier") }
            .getOrNull().orEmpty()

        var netActive = false
        var netServer = ""
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val lp = cm?.getLinkProperties(cm.activeNetwork)
            if (lp != null) {
                netActive = lp.isPrivateDnsActive
                netServer = lp.privateDnsServerName.orEmpty()
            }
        } catch (_: Exception) {}

        return PrivateDnsState(
            isSupported = true,
            mode = mode,
            specifier = specifier,
            networkActive = netActive,
            networkServer = netServer,
            hasPermission = hasWriteSecureSettings(context)
        )
    }

    fun applyHostname(context: Context, rawHost: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return Result.failure(UnsupportedOperationException("Android 9+ gereklidir."))
        }
        val host = rawHost.trim().lowercase(Locale.ROOT)
        if (!isValidDotHostname(host)) {
            return Result.failure(
                IllegalArgumentException("Geçersiz DoT sunucu adı (IP değil, alan adı girin: one.one.one.one)")
            )
        }
        if (!hasWriteSecureSettings(context)) {
            return Result.failure(
                SecurityException("WRITE_SECURE_SETTINGS izni gerekli (ADB üzerinden verin).")
            )
        }
        return try {
            val cr = context.contentResolver
            Settings.Global.putString(cr, "private_dns_specifier", host)
            Settings.Global.putString(cr, "private_dns_mode", MODE_HOSTNAME)
            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(SecurityException("WRITE_SECURE_SETTINGS izni gerekli (ADB üzerinden verin).", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun applyMode(context: Context, mode: String): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return Result.failure(UnsupportedOperationException("Android 9+ gereklidir."))
        }
        if (!hasWriteSecureSettings(context)) {
            return Result.failure(
                SecurityException("WRITE_SECURE_SETTINGS izni gerekli (ADB üzerinden verin).")
            )
        }
        return try {
            Settings.Global.putString(context.contentResolver, "private_dns_mode", mode)
            Result.success(Unit)
        } catch (e: SecurityException) {
            Result.failure(SecurityException("WRITE_SECURE_SETTINGS izni gerekli (ADB üzerinden verin).", e))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun testDotLatencyMs(hostname: String): Long? = withContext(Dispatchers.IO) {
        if (!isValidDotHostname(hostname)) return@withContext null
        val start = System.nanoTime()
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(hostname, 853), 2500)
            }
            ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        }
    }
}
