import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const SideSwipeApp());
}

class SideSwipeApp extends StatelessWidget {
  const SideSwipeApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Side-Swipe',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        useMaterial3: true,
        colorScheme: ColorScheme.fromSeed(
          seedColor: const Color(0xFF1E88E5),
          brightness: Brightness.light,
        ),
      ),
      darkTheme: ThemeData(
        useMaterial3: true,
        colorScheme: ColorScheme.fromSeed(
          seedColor: const Color(0xFF1E88E5),
          brightness: Brightness.dark,
        ),
      ),
      themeMode: ThemeMode.system,
      home: const SettingsScreen(),
    );
  }
}

class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key});

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen>
    with WidgetsBindingObserver {
  static const MethodChannel _channel =
      MethodChannel('com.example.side_swipe/gesture_service');

  bool _isOverlayGranted = false;
  bool _isAccessibilityEnabled = false;
  bool _isUsageAccessGranted = false;
  bool _isServiceRunning = false;
  bool _isLoading = true;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _refreshStatus();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    // Automatically re-evaluate permissions when returning from system settings
    if (state == AppLifecycleState.resumed) {
      _refreshStatus();
    }
  }

  Future<void> _refreshStatus() async {
    setState(() => _isLoading = true);
    try {
      final bool overlayGranted =
          await _channel.invokeMethod<bool>('checkOverlayPermission') ?? false;
      final bool accessibilityEnabled =
          await _channel.invokeMethod<bool>('checkAccessibilityEnabled') ?? false;
      final bool usageGranted =
          await _channel.invokeMethod<bool>('checkUsagePermission') ?? false;
      final bool serviceRunning =
          await _channel.invokeMethod<bool>('isOverlayServiceRunning') ?? false;

      if (mounted) {
        setState(() {
          _isOverlayGranted = overlayGranted;
          _isAccessibilityEnabled = accessibilityEnabled;
          _isUsageAccessGranted = usageGranted;
          _isServiceRunning = serviceRunning;
          _isLoading = false;
        });
      }
    } on PlatformException catch (e) {
      debugPrint('Error communicating with native side: ${e.message}');
      if (mounted) {
        setState(() => _isLoading = false);
      }
    }
  }

  Future<void> _requestOverlayPermission() async {
    try {
      await _channel.invokeMethod('requestOverlayPermission');
    } on PlatformException catch (e) {
      _showSnackBar('Failed to open overlay settings: ${e.message}');
    }
  }

  Future<void> _openAccessibilitySettings() async {
    try {
      await _channel.invokeMethod('openAccessibilitySettings');
    } on PlatformException catch (e) {
      _showSnackBar('Failed to open accessibility settings: ${e.message}');
    }
  }

  Future<void> _requestUsagePermission() async {
    try {
      await _channel.invokeMethod('requestUsagePermission');
    } on PlatformException catch (e) {
      _showSnackBar('Failed to open usage access settings: ${e.message}');
    }
  }

  Future<void> _toggleService(bool enable) async {
    if (enable) {
      if (!_allPermissionsGranted) {
        _showSnackBar('All permissions must be granted before starting service.');
        return;
      }
      try {
        final bool success =
            await _channel.invokeMethod<bool>('startOverlayService') ?? false;
        if (success) {
          setState(() => _isServiceRunning = true);
          _showSnackBar('Side-Swipe gesture overlay started!');
        } else {
          _showSnackBar('Failed to start overlay service.');
        }
      } on PlatformException catch (e) {
        _showSnackBar('Error starting service: ${e.message}');
      }
    } else {
      try {
        final bool success =
            await _channel.invokeMethod<bool>('stopOverlayService') ?? false;
        if (success) {
          setState(() => _isServiceRunning = false);
          _showSnackBar('Side-Swipe overlay stopped.');
        }
      } on PlatformException catch (e) {
        _showSnackBar('Error stopping service: ${e.message}');
      }
    }
  }

  void _showSnackBar(String message) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(message),
        duration: const Duration(seconds: 3),
        behavior: SnackBarBehavior.floating,
      ),
    );
  }

  bool get _allPermissionsGranted =>
      _isOverlayGranted && _isAccessibilityEnabled && _isUsageAccessGranted;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colorScheme = theme.colorScheme;

    return Scaffold(
      appBar: AppBar(
        title: const Text('Side-Swipe'),
        centerTitle: true,
        actions: [
          IconButton(
            icon: const Icon(Icons.refresh),
            tooltip: 'Refresh Status',
            onPressed: _refreshStatus,
          ),
        ],
      ),
      body: _isLoading
          ? const Center(child: CircularProgressIndicator())
          : RefreshIndicator(
              onRefresh: _refreshStatus,
              child: ListView(
                padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
                children: [
                  // App Intro Card
                  Card(
                    elevation: 0,
                    color: colorScheme.primaryContainer.withValues(alpha: 0.4),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(16),
                      side: BorderSide(
                        color: colorScheme.primary.withValues(alpha: 0.2),
                      ),
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(16.0),
                      child: Row(
                        children: [
                          Icon(
                            Icons.swipe,
                            size: 40,
                            color: colorScheme.primary,
                          ),
                          const SizedBox(width: 16),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  'Gesture Quick-Switch',
                                  style: theme.textTheme.titleMedium?.copyWith(
                                    fontWeight: FontWeight.bold,
                                  ),
                                ),
                                const SizedBox(height: 4),
                                Text(
                                  'A thin overlay strip at the bottom of the screen. Swipe left or right on it to instantly switch back to your previous application.',
                                  style: theme.textTheme.bodySmall,
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),

                  const SizedBox(height: 20),

                  // Permissions Header
                  Text(
                    'REQUIRED PERMISSIONS',
                    style: theme.textTheme.labelMedium?.copyWith(
                      color: colorScheme.primary,
                      letterSpacing: 1.1,
                      fontWeight: FontWeight.bold,
                    ),
                  ),
                  const SizedBox(height: 10),

                  // Overlay Permission Card
                  _PermissionCard(
                    title: 'Draw Over Other Apps',
                    description:
                        'Allows the thin gesture strip to float at the bottom of the screen across all applications.',
                    isGranted: _isOverlayGranted,
                    icon: Icons.layers_outlined,
                    buttonLabel: _isOverlayGranted
                        ? 'Permission Granted'
                        : 'Grant Overlay Permission',
                    onButtonPressed: _requestOverlayPermission,
                  ),

                  const SizedBox(height: 12),

                  // Accessibility Service Card
                  _PermissionCard(
                    title: 'Accessibility Service',
                    description:
                        'Enables system-level actions and window state tracking.',
                    isGranted: _isAccessibilityEnabled,
                    icon: Icons.accessibility_new_rounded,
                    buttonLabel: _isAccessibilityEnabled
                        ? 'Service Active'
                        : 'Enable Accessibility Service',
                    onButtonPressed: _openAccessibilitySettings,
                  ),

                  const SizedBox(height: 12),

                  // Usage Access Card
                  _PermissionCard(
                    title: 'Usage Access (App Tracking)',
                    description:
                        'Allows Side-Swipe to continuously track the foreground app stack so swiping jumps directly to your previous app without root.',
                    isGranted: _isUsageAccessGranted,
                    icon: Icons.history_rounded,
                    buttonLabel: _isUsageAccessGranted
                        ? 'Usage Access Granted'
                        : 'Grant Usage Access',
                    onButtonPressed: _requestUsagePermission,
                  ),

                  const SizedBox(height: 24),

                  // Service Control Header
                  Text(
                    'SERVICE CONTROL',
                    style: theme.textTheme.labelMedium?.copyWith(
                      color: colorScheme.primary,
                      letterSpacing: 1.1,
                      fontWeight: FontWeight.bold,
                    ),
                  ),
                  const SizedBox(height: 10),

                  // Toggle Card
                  Card(
                    elevation: 0,
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(16),
                      side: BorderSide(
                        color: _isServiceRunning
                            ? colorScheme.primary
                            : colorScheme.outlineVariant,
                        width: _isServiceRunning ? 2 : 1,
                      ),
                    ),
                    child: SwitchListTile(
                      contentPadding: const EdgeInsets.symmetric(
                        horizontal: 16,
                        vertical: 10,
                      ),
                      secondary: Icon(
                        _isServiceRunning
                            ? Icons.power_rounded
                            : Icons.power_off_rounded,
                        color: _isServiceRunning
                            ? colorScheme.primary
                            : colorScheme.onSurfaceVariant,
                        size: 32,
                      ),
                      title: Text(
                        'Gesture Overlay Strip',
                        style: theme.textTheme.titleMedium?.copyWith(
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                      subtitle: Text(
                        !_allPermissionsGranted
                            ? 'Disabled until all 3 permissions are granted'
                            : (_isServiceRunning
                                ? 'Active. Swipe horizontally at the bottom to quick-switch to your previous app.'
                                : 'Turn on to activate the bottom gesture strip.'),
                        style: theme.textTheme.bodySmall?.copyWith(
                          color: !_allPermissionsGranted
                              ? colorScheme.error
                              : null,
                        ),
                      ),
                      value: _isServiceRunning,
                      onChanged: _allPermissionsGranted
                          ? (value) => _toggleService(value)
                          : null,
                    ),
                  ),

                  const SizedBox(height: 24),

                  // Device & System Notes
                  Card(
                    elevation: 0,
                    color: theme.brightness == Brightness.dark
                        ? Colors.grey.shade900
                        : Colors.grey.shade100,
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(16),
                    ),
                    child: Padding(
                      padding: const EdgeInsets.all(16.0),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Icon(
                                Icons.info_outline,
                                size: 18,
                                color: colorScheme.onSurfaceVariant,
                              ),
                              const SizedBox(width: 8),
                              Text(
                                'Android 10 & Funtouch OS 10 Notes',
                                style: theme.textTheme.titleSmall?.copyWith(
                                  fontWeight: FontWeight.bold,
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 8),
                          Text(
                            '• Vivo Funtouch OS may require granting "Background pop-up" or "Floating window" inside iManager or App Info.\n'
                            '• Ensure battery optimization is disabled for Side-Swipe so the overlay isn\'t killed when switching apps.\n'
                            '• The strip is located at the bottom edge of the display with a subtle center indicator.',
                            style: theme.textTheme.bodySmall?.copyWith(
                              height: 1.45,
                              color: colorScheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                  const SizedBox(height: 32),
                ],
              ),
            ),
    );
  }
}

class _PermissionCard extends StatelessWidget {
  final String title;
  final String description;
  final bool isGranted;
  final IconData icon;
  final String buttonLabel;
  final VoidCallback onButtonPressed;

  const _PermissionCard({
    required this.title,
    required this.description,
    required this.isGranted,
    required this.icon,
    required this.buttonLabel,
    required this.onButtonPressed,
  });

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final colorScheme = theme.colorScheme;

    return Card(
      elevation: 0,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(16),
        side: BorderSide(
          color: isGranted ? Colors.green.shade400 : colorScheme.outlineVariant,
          width: isGranted ? 1.5 : 1,
        ),
      ),
      child: Padding(
        padding: const EdgeInsets.all(16.0),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                Icon(icon, color: isGranted ? Colors.green : colorScheme.primary),
                const SizedBox(width: 12),
                Expanded(
                  child: Text(
                    title,
                    style: theme.textTheme.titleMedium?.copyWith(
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                ),
                Container(
                  padding:
                      const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                  decoration: BoxDecoration(
                    color: isGranted
                        ? Colors.green.withValues(alpha: 0.12)
                        : Colors.orange.withValues(alpha: 0.12),
                    borderRadius: BorderRadius.circular(20),
                    border: Border.all(
                      color: isGranted ? Colors.green : Colors.orange,
                      width: 1,
                    ),
                  ),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(
                        isGranted ? Icons.check_circle : Icons.warning_amber,
                        size: 14,
                        color: isGranted ? Colors.green : Colors.orange.shade800,
                      ),
                      const SizedBox(width: 4),
                      Text(
                        isGranted ? 'Granted' : 'Needed',
                        style: TextStyle(
                          fontSize: 12,
                          fontWeight: FontWeight.bold,
                          color: isGranted
                              ? Colors.green.shade800
                              : Colors.orange.shade800,
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Text(
              description,
              style: theme.textTheme.bodySmall?.copyWith(
                color: colorScheme.onSurfaceVariant,
              ),
            ),
            const SizedBox(height: 14),
            SizedBox(
              width: double.infinity,
              child: FilledButton.tonal(
                onPressed: onButtonPressed,
                style: FilledButton.styleFrom(
                  backgroundColor: isGranted
                      ? Colors.green.withValues(alpha: 0.1)
                      : colorScheme.secondaryContainer,
                  foregroundColor: isGranted
                      ? Colors.green.shade700
                      : colorScheme.onSecondaryContainer,
                ),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    Icon(
                      isGranted ? Icons.check : Icons.open_in_new,
                      size: 18,
                    ),
                    const SizedBox(width: 8),
                    Text(buttonLabel),
                  ],
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
