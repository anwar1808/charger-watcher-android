package com.annie.charger_watcher_android

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.*
import android.os.BatteryManager.*
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class ChargerService : Service() {

    companion object {
        const val CHANNEL_ID = "charger_status"
        const val NOTIF_ID = 1
        const val ACTION_DATA = "com.annie.charger_watcher_android.DATA"
        const val EXTRA_WATTS = "watts"
        const val EXTRA_VOLTAGE = "voltage"
        const val EXTRA_CURRENT = "current"
        const val EXTRA_PLUGGED = "plugged"
        const val EXTRA_CONNECTED = "connected"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastPlugged = false

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Delay slightly to let charging negotiate
            handler.postDelayed({ updateChargerState(context) }, 400)
        }
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            updateChargerState(this@ChargerService)
            handler.postDelayed(this, 3000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        registerReceiver(powerReceiver, filter)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification("Waiting for charger data…", false)
        startForeground(NOTIF_ID, notification)
        handler.post(pollRunnable)
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(pollRunnable)
        unregisterReceiver(powerReceiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ── Data reading ──────────────────────────────────────────────────────────

    private fun updateChargerState(ctx: Context) {
        val bm = ctx.getSystemService(BATTERY_SERVICE) as BatteryManager
        val batteryIntent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val plugged = batteryIntent?.getIntExtra(EXTRA_PLUGGED, -1) ?: -1
        val connected = plugged > 0

        // Voltage in mV → V
        val voltageMv = batteryIntent?.getIntExtra(EXTRA_VOLTAGE, 0) ?: 0
        val voltageV = voltageMv / 1000.0

        // Current in µA — may be negative on some devices when discharging
        val currentUa = bm.getLongProperty(BATTERY_PROPERTY_CURRENT_NOW)
        val currentA = Math.abs(currentUa) / 1_000_000.0

        val watts = if (currentUa != Long.MIN_VALUE && currentA > 0 && voltageV > 0)
            voltageV * currentA else null

        // Notify Flutter via broadcast
        val dataIntent = Intent(ACTION_DATA).apply {
            putExtra(EXTRA_CONNECTED, connected)
            putExtra(EXTRA_PLUGGED, plugged)
            putExtra(EXTRA_VOLTAGE, voltageV)
            putExtra(EXTRA_CURRENT, currentA)
            watts?.let { putExtra(EXTRA_WATTS, it) }
        }
        sendBroadcast(dataIntent)

        // Post/dismiss notification
        if (connected) {
            val label = watts?.let { "⚡ %.1fW".format(it) } ?: "⚡ Charging"
            val detail = if (watts != null)
                "%.2fV · %.3fA · %s".format(voltageV, currentA, pluggedLabel(plugged))
            else
                pluggedLabel(plugged)

            val notif = buildNotification("$label  —  $detail", true)
            NotificationManagerCompat.from(this).notify(NOTIF_ID, notif)
        } else {
            val notif = buildNotification("No charger connected", false)
            NotificationManagerCompat.from(this).notify(NOTIF_ID, notif)
        }

        // Toast-style notification on connect/disconnect transition
        if (connected != lastPlugged) {
            lastPlugged = connected
            sendConnectNotification(connected, watts)
        }
    }

    private fun pluggedLabel(plugged: Int) = when (plugged) {
        BATTERY_PLUGGED_AC -> "AC"
        BATTERY_PLUGGED_USB -> "USB"
        BATTERY_PLUGGED_WIRELESS -> "Wireless"
        else -> "Unknown"
    }

    // ── Notifications ─────────────────────────────────────────────────────────

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Charger Status",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live charger wattage"
            setShowBadge(false)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)

        // Separate channel for connect/disconnect alerts
        val alertChannel = NotificationChannel(
            "charger_alert",
            "Charger Connect / Disconnect",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        nm.createNotificationChannel(alertChannel)
    }

    private fun buildNotification(text: String, ongoing: Boolean): Notification {
        val tapIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle("Charger Watcher")
            .setContentText(text)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setContentIntent(tapIntent)
            .build()
    }

    private fun sendConnectNotification(connected: Boolean, watts: Double?) {
        val title = if (connected) "Charger Connected" else "Charger Disconnected"
        val body = if (connected)
            watts?.let { "%.1fW adapter plugged in".format(it) } ?: "Adapter plugged in"
        else
            "Running on battery"

        val notif = NotificationCompat.Builder(this, "charger_alert")
            .setSmallIcon(android.R.drawable.ic_menu_info_details)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(this).notify(2, notif)
    }
}
