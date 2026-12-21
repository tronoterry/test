import 'dart:convert';
import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:path_provider/path_provider.dart';

import '../models/letter_options.dart';
import '../models/saved_letter.dart';

/// Persists the saved resume and the letter history as JSON files in the
/// app's private documents folder (excluded from backups via allowBackup=false).
class DocumentStore extends ChangeNotifier {
  DocumentStore._();
  static final DocumentStore instance = DocumentStore._();

  late Directory _dir;
  ResumeData? resume;
  final List<SavedLetter> letters = [];

  File get _resumeFile => File('${_dir.path}/resume.json');
  File get _historyFile => File('${_dir.path}/letters.json');

  Future<void> load() async {
    _dir = await getApplicationDocumentsDirectory();
    try {
      if (await _resumeFile.exists()) {
        resume = ResumeData.fromJson(
            jsonDecode(await _resumeFile.readAsString()) as Map<String, dynamic>);
      }
    } catch (e) {
      debugPrint('Could not load saved resume: $e');
    }
    try {
      if (await _historyFile.exists()) {
        final list = jsonDecode(await _historyFile.readAsString()) as List;
        letters
          ..clear()
          ..addAll(list
              .whereType<Map<String, dynamic>>()
              .map(SavedLetter.fromJson));
        _sort();
      }
    } catch (e) {
      debugPrint('Could not load history: $e');
    }
  }

  Future<void> saveResume(ResumeData? value) async {
    resume = value;
    if (value == null) {
      if (await _resumeFile.exists()) await _resumeFile.delete();
    } else {
      await _resumeFile.writeAsString(jsonEncode(value.toJson()), flush: true);
    }
    notifyListeners();
  }

  Future<void> upsertLetter(SavedLetter letter) async {
    final index = letters.indexWhere((l) => l.id == letter.id);
    if (index >= 0) {
      letters[index] = letter;
    } else {
      letters.add(letter);
    }
    _sort();
    await _persistHistory();
  }

  Future<void> deleteLetter(String id) async {
    letters.removeWhere((l) => l.id == id);
    await _persistHistory();
  }

  Future<void> clearHistory() async {
    letters.clear();
    await _persistHistory();
  }

  void _sort() => letters.sort((a, b) => b.updatedAt.compareTo(a.updatedAt));

  Future<void> _persistHistory() async {
    final tmp = File('${_historyFile.path}.tmp');
    await tmp.writeAsString(
        jsonEncode(letters.map((l) => l.toJson()).toList()),
        flush: true);
    await tmp.rename(_historyFile.path);
    notifyListeners();
  }
}
