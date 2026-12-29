package com.example.service

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.FocusBlockApp
import com.example.data.local.BlockedWebsiteEntity
import com.example.data.local.WebsiteGuardConfigEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local on-device DNS-only VpnService for system-wide website blocking across ALL browsers,
 * in-app WebViews, and Incognito/Secret tabs.
 *
 * Only DNS packets destined for the virtual local resolver (10.215.173.2/32) enter the TUN;
 * normal HTTPS/video/web traffic for allowed websites bypasses the VPN completely at full speed.
 */
class FocusDnsVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicBoolean(false)
    private var vpnInterface: ParcelFileDescriptor? = null
    private var readerThread: Thread? = null
    private var forwardExecutor: ExecutorService? = null

    @Volatile private var compiledRuleSet = WebsiteRuleEvaluator.compileRules(emptyList())
    @Volatile private var cachedConfig = WebsiteGuardConfigEntity()

    override fun onCreate() {
        super.onCreate()
        val app = application as? FocusBlockApp ?: return
        serviceScope.launch {
            compiledRuleSet = WebsiteRuleEvaluator.compileRules(app.repository.getEnabledBlockedWebsites())
            cachedConfig = app.repository.getWebsiteGuardConfigSnapshot()
        }
        serviceScope.launch {
            app.repository.blockedWebsites.collect { all ->
                compiledRuleSet = WebsiteRuleEvaluator.compileRules(all.filter { it.isEnabled })
            }
        }
        serviceScope.launch {
            app.repository.websiteGuardConfig.collect { cfg ->
                cachedConfig = cfg
                if (!cfg.isEnabled && running.get()) {
                    stopVpn()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_NOT_STICKY
        }

        val app = application as? FocusBlockApp
        if (app == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Verify user already granted VPN permission before establishing TUN
        if (prepare(this) != null) {
            Log.w(TAG, "VPN permission not granted yet; stopping FocusDnsVpnService")
            _isRunningFlow.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = app.notificationHelper.buildGuardServiceNotification(
            "로컬 DNS 웹 차단 및 우회 접속 보호가 작동 중입니다"
        )
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    FocusNotificationHelper.NOTIF_ID_DNS_VPN,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(FocusNotificationHelper.NOTIF_ID_DNS_VPN, notification)
            }
        }.onFailure { err ->
            Log.w(TAG, "Unable to promote DNS VPN to foreground: ${err.message}")
        }

        if (running.compareAndSet(false, true)) {
            startTunnel(app)
        }
        return START_STICKY
    }

    private fun startTunnel(app: FocusBlockApp) {
        val builder = Builder()
            .setSession("포커스블록 웹 차단")
            .setMtu(1500)
            .addAddress(VPN_CLIENT_IP, 32)
            .addDnsServer(VPN_DNS_IP)
            .addRoute(VPN_DNS_IP, 32)
            .setBlocking(true)

        runCatching { builder.addDisallowedApplication(packageName) }

        val tun = runCatching { builder.establish() }.getOrNull()
        if (tun == null) {
            Log.e(TAG, "Failed to establish local DNS TUN interface")
            running.set(false)
            _isRunningFlow.value = false
            stopSelf()
            return
        }

        vpnInterface = tun
        _isRunningFlow.value = true
        val executor = Executors.newFixedThreadPool(4)
        forwardExecutor = executor

        val writeLock = Any()
        val inputStream = FileInputStream(tun.fileDescriptor)
        val outputStream = FileOutputStream(tun.fileDescriptor)

        readerThread = Thread({
            val buffer = ByteArray(4096)
            while (running.get() && !Thread.currentThread().isInterrupted) {
                val readLen = try {
                    inputStream.read(buffer)
                } catch (_: Exception) {
                    if (running.get()) -1 else 0
                }
                if (readLen <= 0) {
                    if (!running.get()) break
                    continue
                }

                val parsed = DnsPacketCodec.parseIpv4UdpDnsQuery(buffer, readLen) ?: continue
                val ruleSet = compiledRuleSet
                val configSnapshot = cachedConfig

                val decision = ruleSet.evaluateDomain(
                    rawDomain = parsed.queryDomain,
                    blockDohResolvers = configSnapshot.blockDohResolvers
                )

                if (decision.isBlocked) {
                    val nxPayload = DnsPacketCodec.buildNxdomainResponse(parsed.dnsPayload)
                    val responsePacket = DnsPacketCodec.buildIpv4UdpDnsResponse(parsed, nxPayload)
                    synchronized(writeLock) {
                        runCatching { outputStream.write(responsePacket) }
                    }
                    _lastBlockedDomainFlow.value = parsed.queryDomain
                    if (!decision.isDohBypassAttempt) {
                        serviceScope.launch {
                            app.enforcementEngine.enforceBlockedWebsite(
                                domainOrUrl = parsed.queryDomain,
                                matchedLabel = decision.matchedLabel,
                                sourceLabel = "로컬 DNS 방화벽",
                                triggerHomeEjection = false
                            )
                        }
                    }
                } else {
                    executor.execute {
                        val upstreamReply = forwardDnsQuery(parsed.dnsPayload)
                        if (upstreamReply != null && running.get()) {
                            val responsePacket = DnsPacketCodec.buildIpv4UdpDnsResponse(parsed, upstreamReply)
                            synchronized(writeLock) {
                                runCatching { outputStream.write(responsePacket) }
                            }
                        }
                    }
                }
            }
        }, "FocusDnsVpnReader").apply {
            isDaemon = true
            start()
        }

        Log.i(TAG, "Local DNS VPN Firewall started on $VPN_DNS_IP")
    }

    private fun forwardDnsQuery(dnsPayload: ByteArray): ByteArray? {
        for (upstreamHost in UPSTREAM_DNS_SERVERS) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket()
                if (!protect(socket)) {
                    socket.close()
                    continue
                }
                socket.soTimeout = UPSTREAM_TIMEOUT_MS
                val address = InetAddress.getByName(upstreamHost)
                val outPacket = DatagramPacket(dnsPayload, dnsPayload.size, address, 53)
                socket.send(outPacket)

                val recvBuf = ByteArray(4096)
                val inPacket = DatagramPacket(recvBuf, recvBuf.size)
                socket.receive(inPacket)
                return recvBuf.copyOfRange(0, inPacket.length)
            } catch (_: Exception) {
                // Try fallback upstream resolver
            } finally {
                runCatching { socket?.close() }
            }
        }
        return null
    }

    private fun stopVpn() {
        running.set(false)
        _isRunningFlow.value = false
        readerThread?.interrupt()
        readerThread = null
        forwardExecutor?.shutdownNow()
        forwardExecutor = null
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        stopSelf()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        running.set(false)
        _isRunningFlow.value = false
        readerThread?.interrupt()
        forwardExecutor?.shutdownNow()
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "FocusDnsVpnService"
        private const val VPN_CLIENT_IP = "10.215.173.1"
        private const val VPN_DNS_IP = "10.215.173.2"
        private const val UPSTREAM_TIMEOUT_MS = 2500
        private val UPSTREAM_DNS_SERVERS = listOf("8.8.8.8", "1.1.1.1")

        const val ACTION_START = "com.example.action.START_DNS_VPN"
        const val ACTION_STOP = "com.example.action.STOP_DNS_VPN"

        private val _isRunningFlow = MutableStateFlow(false)
        val isRunningFlow: StateFlow<Boolean> = _isRunningFlow.asStateFlow()

        private val _lastBlockedDomainFlow = MutableStateFlow<String?>(null)
        val lastBlockedDomainFlow: StateFlow<String?> = _lastBlockedDomainFlow.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, FocusDnsVpnService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }.onFailure { err ->
                Log.w(TAG, "Unable to start FocusDnsVpnService: ${err.message}")
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FocusDnsVpnService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
