import 'dart:convert';

import 'package:material_ui/material_ui.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../models/letter_options.dart';
import '../models/user_profile.dart';

/// A Claude model the user can pick in Settings.
class ClaudeModelOption {
  const ClaudeModelOption(this.id, this.label, this.description);
  final String id;
  final String label;
  final String description;
}

/// App-wide settings. The API key lives in Keystore-backed secure storage;
/// everything else (non-secret) lives in SharedPreferences. Widgets listen to
/// this object to rebuild when settings change.
class SettingsStore extends ChangeNotifier {
  SettingsStore._();
  static final SettingsStore instance = SettingsStore._();

  static const String defaultModel = 'claude-opus-5-5';

  static const List<ClaudeModelOption> models = [
    ClaudeModelOption('claude-opus-5-5', 'Claude Opus 5.5',
        'Best writing quality. Recommended.'),
    ClaudeModelOption('claude-sonnet-5-5', 'Claude Sonnet 5.5',
        'Fast and very capable, lower cost.'),
    ClaudeModelOption('claude-haiku-5-5', 'Claude Haiku 5.5',
        'Fastest and cheapest.'),
  ];

  static const _apiKeyKey = 'anthropic_api_key';
  static const _modelKey = 'model';
  static const _themeKey = 'theme_mode';
  static const _profileKey = 'profile';
  static const _toneKey = 'default_tone';
  static const _lengthKey = 'default_length';
  static const _qualityKey = 'default_quality';
  static const _languageKey = 'language';

  final FlutterSecureStorage _secure = const FlutterSecureStorage();
  late SharedPreferences _prefs;

  String? _apiKey;
  String model = defaultModel;
  ThemeMode themeMode = ThemeMode.system;
  UserProfile profile = const UserProfile();
  LetterTone defaultTone = LetterTone.professional;
  LetterLength defaultLength = LetterLength.standard;
  WritingQuality defaultQuality = WritingQuality.balanced;
  String language = 'Australian English';

  bool get hasApiKey => _apiKey != null && _apiKey!.trim().isNotEmpty;
  String? get apiKey => _apiKey;

  ClaudeModelOption get modelOption => models.firstWhere(
        (m) => m.id == model,
        orElse: () => ClaudeModelOption(model, model, 'Custom model ID'),
      );

  Future<void> load() async {
    _prefs = await SharedPreferences.getInstance();
    try {
      _apiKey = await _secure.read(key: _apiKeyKey);
    } catch (_) {
      // Keystore entries can become unreadable after a device restore;
      // treat that as "no key" rather than crashing on launch.
      _apiKey = null;
    }
    model = _prefs.getString(_modelKey) ?? defaultModel;
    themeMode = ThemeMode.values.firstWhere(
      (m) => m.name == _prefs.getString(_themeKey),
      orElse: () => ThemeMode.system,
    );
    final profileJson = _prefs.getString(_profileKey);
    if (profileJson != null) {
      try {
        profile = UserProfile.fromJson(
            jsonDecode(profileJson) as Map<String, dynamic>);
      } catch (_) {}
    }
    defaultTone = _enumByName(
        LetterTone.values, _prefs.getString(_toneKey), LetterTone.professional);
    defaultLength = _enumByName(LetterLength.values,
        _prefs.getString(_lengthKey), LetterLength.standard);
    defaultQuality = _enumByName(WritingQuality.values,
        _prefs.getString(_qualityKey), WritingQuality.balanced);
    language = _prefs.getString(_languageKey) ?? 'Australian English';
  }

  static T _enumByName<T extends Enum>(List<T> values, String? name, T fallback) =>
      values.firstWhere((v) => v.name == name, orElse: () => fallback);

  Future<void> setApiKey(String value) async {
    final trimmed = value.trim();
    if (trimmed.isEmpty) {
      await _secure.delete(key: _apiKeyKey);
      _apiKey = null;
    } else {
      await _secure.write(key: _apiKeyKey, value: trimmed);
      _apiKey = trimmed;
    }
    notifyListeners();
  }

  Future<void> setModel(String value) async {
    model = value.trim().isEmpty ? defaultModel : value.trim();
    await _prefs.setString(_modelKey, model);
    notifyListeners();
  }

  Future<void> setThemeMode(ThemeMode mode) async {
    themeMode = mode;
    await _prefs.setString(_themeKey, mode.name);
    notifyListeners();
  }

  Future<void> setProfile(UserProfile value) async {
    profile = value;
    await _prefs.setString(_profileKey, jsonEncode(value.toJson()));
    notifyListeners();
  }

  Future<void> setDefaults({
    LetterTone? tone,
    LetterLength? length,
    WritingQuality? quality,
    String? language,
  }) async {
    if (tone != null) {
      defaultTone = tone;
      await _prefs.setString(_toneKey, tone.name);
    }
    if (length != null) {
      defaultLength = length;
      await _prefs.setString(_lengthKey, length.name);
    }
    if (quality != null) {
      defaultQuality = quality;
      await _prefs.setString(_qualityKey, quality.name);
    }
    if (language != null) {
      this.language = language;
      await _prefs.setString(_languageKey, language);
    }
    notifyListeners();
  }
}
