package com.th0rgal.razrairdrop

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Foreground service (connectedDevice) that keeps Apple Continuity BLE wake
 * advertising alive while this device is Discoverable.
 */
class AirDropWakeService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                AirDropBleWake.stopInternal()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TURN_OFF_ALL -> {
                AirDropBleWake.stopInternal()
                stopForeground(STOP_FOREGROUND_REMOVE)
                CoroutineScope(Dispatchers.IO).launch {
                    runCatching { AirDropController.setMode(ReceiveMode.OFF, applicationContext) }
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }

        ensureChannel()
        val deviceName = AirDropController.readCachedState()?.deviceName
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.contains("Razr", ignoreCase = true) }
            ?: "Galaxy S23"
        val notification = buildNotification(deviceName)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to enter foreground", e)
            stopSelf()
            return START_NOT_STICKY
        }

        val lowPower = intent?.getBooleanExtra(EXTRA_LOW_POWER, true) ?: true
        AirDropBleWake.startInternal(applicationContext, lowPower)
        return START_STICKY
    }

    override fun onDestroy() {
        AirDropBleWake.stopInternal()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "AirDrop Discoverable",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Quiet indicator shown only while AirDrop is discoverable"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(deviceName: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val turnOffIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AirDropWakeService::class.java).setAction(ACTION_TURN_OFF_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_airdrop)
            .setContentTitle("AirDrop Discoverable")
            .setContentText("Nearby Apple devices can find and send files to $deviceName")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(openIntent)
            .addAction(0, "Turn Off", turnOffIntent)
            .build()
    }

    companion object {
        private const val TAG = "AirDropWakeService"
        private const val CHANNEL_ID = "airdrop_discoverable_min"
        private const val NOTIF_ID = 4201
        private const val ACTION_STOP = "com.th0rgal.razrairdrop.WAKE_STOP"
        private const val ACTION_TURN_OFF_ALL = "com.th0rgal.razrairdrop.WAKE_TURN_OFF_ALL"
        private const val EXTRA_LOW_POWER = "low_power"

        fun sync(context: Context, active: Boolean, lowPower: Boolean) {
            val appCtx = context.applicationContext
            if (active) {
                val intent = Intent(appCtx, AirDropWakeService::class.java)
                    .putExtra(EXTRA_LOW_POWER, lowPower)
                runCatching {
                    ContextCompat.startForegroundService(appCtx, intent)
                }.onFailure { e ->
                    Log.w(TAG, "startForegroundService failed; falling back to direct BLE", e)
                    AirDropBleWake.startInternal(appCtx, lowPower)
                }
            } else {
                val intent = Intent(appCtx, AirDropWakeService::class.java).setAction(ACTION_STOP)
                runCatching { appCtx.stopService(intent) }
                AirDropBleWake.stopInternal()
            }
        }
    }
}
