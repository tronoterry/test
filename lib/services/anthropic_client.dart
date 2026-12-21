import 'dart:async';
import 'dart:convert';

import 'package:http/http.dart' as http;

/// An error with a message that's safe and useful to show the user.
class ClaudeException implements Exception {
  ClaudeException(this.message, {this.statusCode});
  final String message;
  final int? statusCode;

  @override
  String toString() => message;
}

/// Events emitted while a letter streams in.
sealed class ClaudeEvent {
  const ClaudeEvent();
}

/// The model has started (it may think before writing any text).
class ClaudeStarted extends ClaudeEvent {
  const ClaudeStarted();
}

/// A piece of the letter text.
class ClaudeTextDelta extends ClaudeEvent {
  const ClaudeTextDelta(this.text);
  final String text;
}

/// The response finished; [stopReason] is the API's stop_reason.
class ClaudeDone extends ClaudeEvent {
  const ClaudeDone(this.stopReason);
  final String? stopReason;
}

/// Calls the Anthropic Messages API directly from the device with the user's
/// own key. Dart has no official Anthropic SDK, so this speaks raw HTTP + SSE.
class AnthropicClient {
  AnthropicClient(this.apiKey);

  final String apiKey;

  static const String _base = 'https://api.anthropic.com/v1';
  static const String _version = '2023-06-01';
  static const String _fallbackBeta = 'server-side-fallback-2026-07-01';

  http.Client? _active;

  /// Models that accept server-side refusal fallbacks (`fallbacks: "default"`).
  static bool _supportsFallbacks(String model) =>
      model.startsWith('claude-opus-5') ||
      model.startsWith('claude-sonnet-5-5') ||
      model.startsWith('claude-fable-5');

  Map<String, String> _headers({bool fallbacks = false}) => {
        'content-type': 'application/json',
        'accept': 'text/event-stream',
        'x-api-key': apiKey,
        'anthropic-version': _version,
        if (fallbacks) 'anthropic-beta': _fallbackBeta,
      };

  /// Checks the key with a lightweight, free call (list models).
  static Future<void> verifyKey(String apiKey) async {
    final http.Response response;
    try {
      response = await http.get(
        Uri.parse('$_base/models?limit=1'),
        headers: {'x-api-key': apiKey.trim(), 'anthropic-version': _version},
      ).timeout(const Duration(seconds: 20));
    } on TimeoutException {
      throw ClaudeException('The request timed out. Check your connection.');
    } catch (_) {
      throw ClaudeException(
          'Could not reach Anthropic. Check your internet connection.');
    }
    if (response.statusCode != 200) {
      throw _errorFor(response.statusCode, response.body);
    }
  }

  /// Streams a response for one user turn. Cancel with [cancel].
  Stream<ClaudeEvent> stream({
    required String model,
    required String system,
    required List<Map<String, dynamic>> content,
    required String effort,
    int maxTokens = 16000,
  }) async* {
    var useFallbacks = _supportsFallbacks(model);
    for (var attempt = 0; attempt < 2; attempt++) {
      final body = <String, dynamic>{
        'model': model,
        'max_tokens': maxTokens,
        'stream': true,
        'system': system,
        'output_config': {'effort': effort},
        'messages': [
          {'role': 'user', 'content': content},
        ],
        if (useFallbacks) 'fallbacks': 'default',
      };

      final client = http.Client();
      _active = client;
      final request = http.Request('POST', Uri.parse('$_base/messages'))
        ..headers.addAll(_headers(fallbacks: useFallbacks))
        ..body = jsonEncode(body);

      http.StreamedResponse response;
      try {
        response =
            await client.send(request).timeout(const Duration(seconds: 60));
      } on TimeoutException {
        client.close();
        throw ClaudeException('Anthropic took too long to respond. Try again.');
      } catch (e) {
        client.close();
        if (_active == null) return; // cancelled
        throw ClaudeException(
            'Could not reach Anthropic. Check your internet connection.');
      }

      if (response.statusCode != 200) {
        final errorBody = await response.stream.bytesToString();
        client.close();
        // If this account or model rejects the fallback option, retry once
        // without it rather than failing the whole request.
        if (useFallbacks &&
            response.statusCode == 400 &&
            errorBody.toLowerCase().contains('fallback')) {
          useFallbacks = false;
          continue;
        }
        throw _errorFor(response.statusCode, errorBody);
      }

      yield const ClaudeStarted();
      String? stopReason;
      try {
        await for (final event in _sse(response.stream)) {
          final type = event['type'];
          if (type == 'content_block_delta') {
            final delta = event['delta'] as Map<String, dynamic>?;
            if (delta?['type'] == 'text_delta') {
              final text = delta?['text'] as String? ?? '';
              if (text.isNotEmpty) yield ClaudeTextDelta(text);
            }
          } else if (type == 'message_delta') {
            final delta = event['delta'] as Map<String, dynamic>?;
            stopReason = delta?['stop_reason'] as String? ?? stopReason;
          } else if (type == 'error') {
            final error = event['error'] as Map<String, dynamic>?;
            throw ClaudeException(_friendlyApiError(
                error?['type'] as String?, error?['message'] as String?));
          }
        }
      } on ClaudeException {
        rethrow;
      } catch (_) {
        if (_active == null) return; // cancelled mid-stream
        throw ClaudeException('The connection dropped while writing. Try again.');
      } finally {
        client.close();
        _active = null;
      }

      if (stopReason == 'refusal') {
        throw ClaudeException(
            'Claude declined to write this letter. Try rewording the job description or notes.');
      }
      yield ClaudeDone(stopReason);
      return;
    }
  }

  void cancel() {
    final client = _active;
    _active = null;
    client?.close();
  }

  /// Parses a server-sent events byte stream into decoded JSON payloads.
  static Stream<Map<String, dynamic>> _sse(Stream<List<int>> bytes) async* {
    final data = StringBuffer();
    await for (final line
        in bytes.transform(utf8.decoder).transform(const LineSplitter())) {
      if (line.isEmpty) {
        if (data.isNotEmpty) {
          final payload = data.toString();
          data.clear();
          try {
            final decoded = jsonDecode(payload);
            if (decoded is Map<String, dynamic>) yield decoded;
          } catch (_) {
            // Ignore keep-alive or malformed lines.
          }
        }
      } else if (line.startsWith('data:')) {
        if (data.isNotEmpty) data.write('\n');
        data.write(line.substring(5).trimLeft());
      }
    }
  }

  static ClaudeException _errorFor(int status, String body) {
    String? type;
    String? message;
    try {
      final error = (jsonDecode(body) as Map<String, dynamic>)['error']
          as Map<String, dynamic>?;
      type = error?['type'] as String?;
      message = error?['message'] as String?;
    } catch (_) {}
    return ClaudeException(
      switch (status) {
        401 => 'Your API key was rejected. Check it in Settings.',
        403 => 'This API key does not have permission to use this model.',
        404 => 'Model not found. Pick a different model in Settings.',
        413 => 'The resume or job description is too large. Try a shorter file.',
        429 => 'Rate limit or credit limit reached. Wait a moment, or check your Anthropic billing.',
        529 => 'Anthropic is overloaded right now. Try again in a minute.',
        _ => _friendlyApiError(type, message, status: status),
      },
      statusCode: status,
    );
  }

  static String _friendlyApiError(String? type, String? message,
      {int? status}) {
    if (type == 'overloaded_error') {
      return 'Anthropic is overloaded right now. Try again in a minute.';
    }
    final detail = (message ?? '').trim();
    final prefix = status == null ? 'Request failed' : 'Request failed ($status)';
    return detail.isEmpty ? '$prefix. Try again.' : '$prefix: $detail';
  }
}
