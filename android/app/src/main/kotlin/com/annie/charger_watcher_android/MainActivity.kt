package com.annie.charger_watcher_android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {

    private val METHOD_CHANNEL = "com.annie.charger_watcher/control"
    private val EVENT_CHANNEL = "com.annie.charger_watcher/events"

    private var eventSink: EventChannel.EventSink? = null

    private val dataReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val map = mapOf(
                "connected" to intent.getBooleanExtra(ChargerService.EXTRA_CONNECTED, false),
                "plugged" to intent.getIntExtra(ChargerService.EXTRA_PLUGGED, -1),
                "voltage" to intent.getDoubleExtra(ChargerService.EXTRA_VOLTAGE, 0.0),
                "current" to intent.getDoubleExtra(ChargerService.EXTRA_CURRENT, 0.0),
                "watts" to if (intent.hasExtra(ChargerService.EXTRA_WATTS))
                    intent.getDoubleExtra(ChargerService.EXTRA_WATTS, 0.0) else null
            )
            eventSink?.success(map)
        }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        // Start the foreground service
        val serviceIntent = Intent(this, ChargerService::class.java)
        ContextCompat.startForegroundService(this, serviceIntent)

        // Method channel: control commands from Flutter
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, METHOD_CHANNEL)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "startService" -> {
                        ContextCompat.startForegroundService(this, serviceIntent)
                        result.success(null)
                    }
                    else -> result.notImplemented()
                }
            }

        // Event channel: streams live data back to Flutter
        EventChannel(flutterEngine.dartExecutor.binaryMessenger, EVENT_CHANNEL)
            .setStreamHandler(object : EventChannel.StreamHandler {
                override fun onListen(args: Any?, sink: EventChannel.EventSink) {
                    eventSink = sink
                    val filter = IntentFilter(ChargerService.ACTION_DATA)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        registerReceiver(dataReceiver, filter, RECEIVER_NOT_EXPORTED)
                    } else {
                        registerReceiver(dataReceiver, filter)
                    }
                }
                override fun onCancel(args: Any?) {
                    eventSink = null
                    try { unregisterReceiver(dataReceiver) } catch (_: Exception) {}
                }
            })
    }
}
