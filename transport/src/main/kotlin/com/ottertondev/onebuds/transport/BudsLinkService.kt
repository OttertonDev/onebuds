package com.ottertondev.onebuds.transport

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Keeps the buds link alive as a connected-device foreground service, so the
 * socket is not torn down when the watch screen turns off or the app leaves the
 * foreground.
 *
 * The service owns the single [RfcommBudsLink] instance for the process; the UI
 * reads it through [BudsLinkHolder] rather than binding to the service, because
 * it only ever needs the observable state.
 */
class BudsLinkService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        BudsLinkHolder.set(buildLink())
        startInForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Started, not bound: if the system kills us, recreate with the last intent.
        return START_STICKY
    }

    override fun onDestroy() {
        BudsLinkHolder.peek()?.disconnect()
        BudsLinkHolder.clear()
        scope.cancel()
        super.onDestroy()
    }

    /**
     * No adapter means a simulator or a radio-less device. The link still works
     * as a state machine and reports [LinkFailure.NoAdapter], so the UI path is
     * the same as on hardware.
     */
    private fun buildLink(): RfcommBudsLink {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        val factory = adapter?.let(::BluetoothBudsSocketFactory)
        return RfcommBudsLink(
            socketFactory = factory,
            scope = scope,
            log = { message -> Log.d("OneBudsAnc", message) },
        )
    }

    private fun startInForeground() {
        ensureChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Buds connection",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps the link to your Galaxy Buds open"
                setShowBadge(false)
            },
        )
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("OneBuds")
            .setContentText("Connected to your earbuds")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    companion object {
        private const val CHANNEL_ID = "onebuds_link"
        private const val NOTIFICATION_ID = 1

        /**
         * Start the service if it is not already running. The connected-device
         * type requires `BLUETOOTH_CONNECT` on API 33+, so a caller without the
         * permission is a no-op rather than a crash.
         */
        fun start(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.BLUETOOTH_CONNECT,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            ContextCompat.startForegroundService(
                context,
                Intent(context, BudsLinkService::class.java),
            )
        }
    }
}

/**
 * The process-wide buds link, owned by [BudsLinkService].
 *
 * A holder rather than a bound connection: every consumer only needs the
 * observable state, and binding would add a lifecycle to unbind for no gain.
 *
 * Published as a flow because the service and the UI start concurrently: the UI
 * composes before `startForegroundService` has reached `onCreate`, so a one-shot
 * getter would hand the UI a null link and it would stay null forever.
 */
object BudsLinkHolder {

    private val _link = MutableStateFlow<BudsLink?>(null)

    /** The current link, or null until the service has created it. */
    val link: StateFlow<BudsLink?> = _link.asStateFlow()

    @Synchronized
    fun set(created: BudsLink) {
        _link.value = created
    }

    fun peek(): BudsLink? = _link.value

    @Synchronized
    fun clear() {
        _link.value = null
    }
}
