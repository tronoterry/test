import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';

import 'screens/home_shell.dart';
import 'services/document_store.dart';
import 'services/settings_store.dart';
import 'theme/app_theme.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await Future.wait([
    SettingsStore.instance.load(),
    DocumentStore.instance.load(),
  ]);
  SystemChrome.setEnabledSystemUIMode(SystemUiMode.edgeToEdge);
  runApp(const LetterCraftApp());
}

class LetterCraftApp extends StatelessWidget {
  const LetterCraftApp({super.key});

  @override
  Widget build(BuildContext context) {
    final settings = SettingsStore.instance;
    return ListenableBuilder(
      listenable: settings,
      builder: (context, _) => MaterialApp(
        title: 'LetterCraft',
        debugShowCheckedModeBanner: false,
        theme: AppTheme.light(),
        darkTheme: AppTheme.dark(),
        themeMode: settings.themeMode,
        home: const HomeShell(),
      ),
    );
  }
}
