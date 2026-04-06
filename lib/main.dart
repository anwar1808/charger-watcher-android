import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

void main() {
  runApp(const ChargerWatcherApp());
}

class ChargerWatcherApp extends StatelessWidget {
  const ChargerWatcherApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Charger Watcher',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(
          seedColor: const Color(0xFF1A73E8),
          brightness: Brightness.dark,
        ),
        useMaterial3: true,
      ),
      home: const ChargerScreen(),
    );
  }
}

class ChargerData {
  final bool connected;
  final int plugged; // 1=AC, 2=USB, 4=wireless
  final double voltage;
  final double current;
  final double? watts;

  ChargerData({
    required this.connected,
    required this.plugged,
    required this.voltage,
    required this.current,
    this.watts,
  });

  factory ChargerData.fromMap(Map map) {
    return ChargerData(
      connected: map['connected'] as bool? ?? false,
      plugged: (map['plugged'] as int?) ?? -1,
      voltage: (map['voltage'] as num?)?.toDouble() ?? 0.0,
      current: (map['current'] as num?)?.toDouble() ?? 0.0,
      watts: (map['watts'] as num?)?.toDouble(),
    );
  }

  String get pluggedLabel => switch (plugged) {
    1 => 'AC',
    2 => 'USB',
    4 => 'Wireless',
    _ => 'Unknown',
  };
}

class ChargerScreen extends StatefulWidget {
  const ChargerScreen({super.key});

  @override
  State<ChargerScreen> createState() => _ChargerScreenState();
}

class _ChargerScreenState extends State<ChargerScreen> {
  static const _eventChannel = EventChannel('com.annie.charger_watcher/events');

  ChargerData? _data;

  @override
  void initState() {
    super.initState();
    _eventChannel.receiveBroadcastStream().listen((event) {
      if (event is Map) {
        setState(() => _data = ChargerData.fromMap(event));
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final data = _data;
    final connected = data?.connected ?? false;

    return Scaffold(
      backgroundColor: const Color(0xFF0D0D0D),
      appBar: AppBar(
        backgroundColor: Colors.transparent,
        title: const Text('Charger Watcher',
            style: TextStyle(color: Colors.white70)),
        centerTitle: true,
      ),
      body: SafeArea(
        child: Center(
          child: data == null
              ? const CircularProgressIndicator()
              : connected
                  ? _ConnectedView(data: data)
                  : const _DisconnectedView(),
        ),
      ),
    );
  }
}

class _ConnectedView extends StatelessWidget {
  final ChargerData data;
  const _ConnectedView({required this.data});

  @override
  Widget build(BuildContext context) {
    final watts = data.watts;

    return Column(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        const Text('⚡', style: TextStyle(fontSize: 64)),
        const SizedBox(height: 12),
        Text(
          watts != null ? '${watts.toStringAsFixed(1)}W' : 'Charging',
          style: const TextStyle(
            fontSize: 72,
            fontWeight: FontWeight.bold,
            color: Colors.white,
            letterSpacing: -2,
          ),
        ),
        const SizedBox(height: 8),
        Text(
          data.pluggedLabel,
          style: const TextStyle(fontSize: 18, color: Colors.white38),
        ),
        const SizedBox(height: 48),
        _StatRow(label: 'Voltage', value: '${data.voltage.toStringAsFixed(2)} V'),
        _StatRow(
            label: 'Current',
            value: '${(data.current * 1000).toStringAsFixed(0)} mA'),
        if (watts != null)
          _StatRow(label: 'Power', value: '${watts.toStringAsFixed(2)} W'),
      ],
    );
  }
}

class _DisconnectedView extends StatelessWidget {
  const _DisconnectedView();

  @override
  Widget build(BuildContext context) {
    return const Column(
      mainAxisAlignment: MainAxisAlignment.center,
      children: [
        Text('🔋', style: TextStyle(fontSize: 64)),
        SizedBox(height: 16),
        Text(
          'No charger',
          style: TextStyle(
            fontSize: 36,
            fontWeight: FontWeight.bold,
            color: Colors.white54,
          ),
        ),
        SizedBox(height: 8),
        Text(
          'Running on battery',
          style: TextStyle(fontSize: 16, color: Colors.white30),
        ),
      ],
    );
  }
}

class _StatRow extends StatelessWidget {
  final String label;
  final String value;
  const _StatRow({required this.label, required this.value});

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 40, vertical: 6),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(label,
              style: const TextStyle(fontSize: 16, color: Colors.white38)),
          Text(value,
              style: const TextStyle(
                  fontSize: 16,
                  color: Colors.white70,
                  fontWeight: FontWeight.w500)),
        ],
      ),
    );
  }
}
