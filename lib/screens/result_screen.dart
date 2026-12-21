import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:intl/intl.dart';

import '../models/letter_options.dart';
import '../models/saved_letter.dart';
import '../services/anthropic_client.dart';
import '../services/document_store.dart';
import '../services/export_service.dart';
import '../services/prompt_builder.dart';
import '../services/settings_store.dart';
import '../widgets/common.dart';

enum _Phase { idle, thinking, writing, error }

/// Shows a letter: streams a new one in, or opens one from history. From
/// here the user can edit, refine with Claude, copy, share or export a PDF.
class ResultScreen extends StatefulWidget {
  const ResultScreen.generate({super.key, required LetterRequest this.request})
      : letter = null;

  const ResultScreen.open({super.key, required SavedLetter this.letter})
      : request = null;

  final LetterRequest? request;
  final SavedLetter? letter;

  @override
  State<ResultScreen> createState() => _ResultScreenState();
}

class _ResultScreenState extends State<ResultScreen> {
  final _settings = SettingsStore.instance;
  final _docs = DocumentStore.instance;
  final _editor = TextEditingController();
  final _scroll = ScrollController();

  LetterRequest? _request;
  SavedLetter? _saved;
  AnthropicClient? _client;
  StreamSubscription<ClaudeEvent>? _sub;

  _Phase _phase = _Phase.idle;
  String _body = '';
  String? _previousBody;
  String? _error;
  String _activity = '';
  bool _editing = false;
  bool _dirty = false;

  bool get _busy => _phase == _Phase.thinking || _phase == _Phase.writing;

  @override
  void initState() {
    super.initState();
    if (widget.letter != null) {
      _saved = widget.letter;
      _body = widget.letter!.body;
      _request = _requestFromSaved(widget.letter!);
    } else {
      _request = widget.request;
      WidgetsBinding.instance.addPostFrameCallback((_) => _generate());
    }
  }

  @override
  void dispose() {
    _sub?.cancel();
    _client?.cancel();
    _editor.dispose();
    _scroll.dispose();
    super.dispose();
  }

  /// Rebuilds enough of the original request to refine a saved letter.
  LetterRequest? _requestFromSaved(SavedLetter letter) {
    final resume = _docs.resume;
    if (resume == null || letter.jobDescription.isEmpty) return null;
    return LetterRequest(
      resume: resume,
      jobDescription: letter.jobDescription,
      companyName: letter.company,
      roleTitle: letter.role,
      tone: LetterTone.values.firstWhere((t) => t.name == letter.tone,
          orElse: () => _settings.defaultTone),
      length: _settings.defaultLength,
      quality: _settings.defaultQuality,
      candidateName: _settings.profile.fullName,
      language: _settings.language,
    );
  }

  // ------------------------------------------------------------ generation

  void _generate() => _run(
        PromptBuilder.newLetter(_request!),
        activity: 'Writing your letter',
      );

  void _refine(String instruction) {
    _commitEdits();
    _run(
      PromptBuilder.revision(_request!, _body, instruction),
      activity: 'Revising: ${instruction.length > 48 ? '${instruction.substring(0, 48)}…' : instruction}',
    );
  }

  void _run(List<Map<String, dynamic>> content, {required String activity}) {
    final apiKey = _settings.apiKey;
    if (apiKey == null) {
      setState(() {
        _phase = _Phase.error;
        _error = 'Add your Anthropic API key in Settings first.';
      });
      return;
    }
    _sub?.cancel();
    _client?.cancel();
    final client = AnthropicClient(apiKey);
    _client = client;

    setState(() {
      _previousBody = _body.isEmpty ? _previousBody : _body;
      _body = '';
      _error = null;
      _editing = false;
      _activity = activity;
      _phase = _Phase.thinking;
    });

    final buffer = StringBuffer();
    _sub = client
        .stream(
          model: _settings.model,
          system: PromptBuilder.systemPrompt,
          content: content,
          effort: _request!.quality.effort,
        )
        .listen(
      (event) {
        switch (event) {
          case ClaudeStarted():
            break;
          case ClaudeTextDelta(:final text):
            buffer.write(text);
            setState(() {
              _phase = _Phase.writing;
              _body = buffer.toString().trimLeft();
            });
          case ClaudeDone(:final stopReason):
            _finish(buffer.toString(), truncated: stopReason == 'max_tokens');
        }
      },
      onError: (Object e) {
        if (!mounted) return;
        setState(() {
          _phase = _Phase.error;
          _error = e.toString();
          // Keep what was there before a failed revision.
          if (_previousBody != null && buffer.isEmpty) _body = _previousBody!;
        });
      },
      cancelOnError: true,
    );
  }

  Future<void> _finish(String text, {bool truncated = false}) async {
    final body = _tidy(text);
    if (!mounted) return;
    if (body.isEmpty) {
      setState(() {
        _phase = _Phase.error;
        _error = 'Claude returned an empty letter. Please try again.';
        if (_previousBody != null) _body = _previousBody!;
      });
      return;
    }
    setState(() {
      _body = body;
      _phase = _Phase.idle;
      if (truncated) {
        _error = 'The letter was cut off. Try "Make it shorter" or regenerate.';
      }
    });
    await _save();
  }

  void _stop() {
    _sub?.cancel();
    _client?.cancel();
    setState(() {
      _phase = _Phase.idle;
      if (_body.trim().isEmpty && _previousBody != null) {
        _body = _previousBody!;
      } else {
        _body = _tidy(_body);
      }
    });
  }

  void _undo() {
    final previous = _previousBody;
    if (previous == null) return;
    setState(() {
      _previousBody = _body;
      _body = previous;
      _dirty = true;
    });
    _save();
  }

  /// Removes stray markdown and normalises blank lines.
  static String _tidy(String text) => text
      .replaceAll(RegExp(r'\*\*(.+?)\*\*'), r'$1')
      .replaceAll('\r\n', '\n')
      .replaceAll(RegExp(r'\n{3,}'), '\n\n')
      .trim();

  // --------------------------------------------------------------- history

  Future<void> _save() async {
    final r = _request;
    final now = DateTime.now();
    final existing = _saved;
    if (existing != null) {
      existing
        ..body = _body
        ..updatedAt = now;
      await _docs.upsertLetter(existing);
    } else if (r != null) {
      final title = [
        if (r.roleTitle.isNotEmpty) r.roleTitle,
        if (r.companyName.isNotEmpty) r.companyName,
      ].join(' · ');
      _saved = SavedLetter(
        id: now.microsecondsSinceEpoch.toString(),
        title: title.isEmpty ? _guessTitle(r.jobDescription) : title,
        company: r.companyName,
        role: r.roleTitle,
        body: _body,
        createdAt: now,
        updatedAt: now,
        tone: r.tone.name,
        model: _settings.model,
        jobDescription: r.jobDescription,
      );
      await _docs.upsertLetter(_saved!);
    }
    _dirty = false;
  }

  static String _guessTitle(String jobDescription) {
    final firstLine = jobDescription
        .split('\n')
        .map((l) => l.trim())
        .firstWhere((l) => l.isNotEmpty, orElse: () => '');
    if (firstLine.isEmpty) {
      return 'Cover letter ${DateFormat('d MMM').format(DateTime.now())}';
    }
    return firstLine.length > 60 ? '${firstLine.substring(0, 60)}…' : firstLine;
  }

  // ----------------------------------------------------------------- edits

  void _toggleEdit() {
    if (_editing) {
      _commitEdits();
      setState(() => _editing = false);
    } else {
      _editor.text = _body;
      setState(() => _editing = true);
    }
  }

  void _commitEdits() {
    if (!_editing) return;
    final edited = _editor.text.trim();
    if (edited != _body) {
      _previousBody = _body;
      _body = edited;
      _dirty = true;
      _save();
    }
    _editing = false;
  }

  // --------------------------------------------------------------- actions

  Future<void> _copy() async {
    _commitEdits();
    await Clipboard.setData(ClipboardData(text: _body));
    if (mounted) showSnack(context, 'Letter copied');
  }

  String get _company => _saved?.company ?? _request?.companyName ?? '';
  String get _role => _saved?.role ?? _request?.roleTitle ?? '';

  Future<void> _export() async {
    _commitEdits();
    setState(() {});
    final choice = await showModalBottomSheet<String>(
      context: context,
      showDragHandle: true,
      builder: (context) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const ListTile(
              title: Text('Share or export'),
              subtitle: Text('PDFs include your letterhead from Settings.'),
            ),
            for (final style in PdfStyle.values)
              ListTile(
                leading: const Icon(Icons.picture_as_pdf_outlined),
                title: Text('PDF · ${style.label}'),
                subtitle: Text(style.description),
                onTap: () => Navigator.pop(context, style.name),
              ),
            ListTile(
              leading: const Icon(Icons.notes_outlined),
              title: const Text('Plain text'),
              subtitle: const Text('Paste into an email or online form'),
              onTap: () => Navigator.pop(context, 'text'),
            ),
            const SizedBox(height: 8),
          ],
        ),
      ),
    );
    if (choice == null || !mounted) return;
    try {
      if (choice == 'text') {
        await ExportService.shareText(body: _body, company: _company, role: _role);
      } else {
        if (_settings.profile.fullName.isEmpty) {
          showSnack(context, 'Tip: add your name and contact details in Settings for a letterhead.');
        }
        await ExportService.sharePdf(
          body: _body,
          profile: _settings.profile,
          company: _company,
          role: _role,
          style: PdfStyle.values.byName(choice),
        );
      }
    } catch (e) {
      if (mounted) showSnack(context, 'Could not export: $e');
    }
  }

  Future<void> _openRefine() async {
    final instruction = await showModalBottomSheet<String>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (_) => const _RefineSheet(),
    );
    if (instruction != null && instruction.trim().isNotEmpty) {
      _refine(instruction.trim());
    }
  }

  Future<void> _confirmRegenerate() async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Write a fresh version?'),
        content: const Text(
            'This replaces the current text with a new letter. You can undo it afterwards.'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: const Text('Cancel')),
          TextButton(
              onPressed: () => Navigator.pop(context, true),
              child: const Text('Regenerate')),
        ],
      ),
    );
    if (ok == true) {
      _commitEdits();
      _generate();
    }
  }

  Future<void> _delete() async {
    final saved = _saved;
    if (saved == null) return;
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: const Text('Delete this letter?'),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: const Text('Cancel')),
          TextButton(
              onPressed: () => Navigator.pop(context, true),
              child: const Text('Delete')),
        ],
      ),
    );
    if (ok == true) {
      await _docs.deleteLetter(saved.id);
      if (mounted) Navigator.pop(context);
    }
  }

  // -------------------------------------------------------------------- UI

  int get _words =>
      _body.trim().isEmpty ? 0 : _body.trim().split(RegExp(r'\s+')).length;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final title = _saved?.title ??
        ([_request?.roleTitle, _request?.companyName]
                .where((s) => s != null && s.isNotEmpty)
                .join(' · ')
                .ifEmpty('Your cover letter'));

    return PopScope(
      onPopInvokedWithResult: (didPop, _) {
        if (didPop && (_editing || _dirty)) {
          _commitEdits();
          if (_dirty) _save();
        }
      },
      child: Scaffold(
        appBar: AppBar(
          title: Text(title, maxLines: 1, overflow: TextOverflow.ellipsis),
          actions: [
            if (_previousBody != null && !_busy)
              IconButton(
                tooltip: 'Undo last change',
                onPressed: _undo,
                icon: const Icon(Icons.undo),
              ),
            PopupMenuButton<String>(
              enabled: !_busy,
              onSelected: (v) {
                switch (v) {
                  case 'regenerate':
                    _confirmRegenerate();
                  case 'delete':
                    _delete();
                }
              },
              itemBuilder: (_) => [
                PopupMenuItem(
                  value: 'regenerate',
                  enabled: _request != null,
                  child: const ListTile(
                    leading: Icon(Icons.refresh),
                    title: Text('Regenerate'),
                    contentPadding: EdgeInsets.zero,
                  ),
                ),
                if (_saved != null)
                  const PopupMenuItem(
                    value: 'delete',
                    child: ListTile(
                      leading: Icon(Icons.delete_outline),
                      title: Text('Delete'),
                      contentPadding: EdgeInsets.zero,
                    ),
                  ),
              ],
            ),
          ],
        ),
        body: Column(
          children: [
            if (_busy) const LinearProgressIndicator(minHeight: 3),
            Expanded(
              child: ListView(
                controller: _scroll,
                padding: const EdgeInsets.fromLTRB(16, 12, 16, 24),
                children: [
                  _statusRow(context),
                  if (_error != null) ...[
                    Notice(
                      kind: NoticeKind.error,
                      message: _error!,
                      action: _request != null && _body.isEmpty ? 'Retry' : null,
                      onAction: _generate,
                      onClose: () => setState(() => _error = null),
                    ),
                    const SizedBox(height: 12),
                  ],
                  if (_request == null && widget.letter != null)
                    const Padding(
                      padding: EdgeInsets.only(bottom: 12),
                      child: Notice(
                        message:
                            'Add a resume on the Write tab to refine or regenerate this letter.',
                      ),
                    ),
                  _paper(context),
                ],
              ),
            ),
            if (!_busy && _body.isNotEmpty) _actionBar(context),
            if (_busy)
              SafeArea(
                top: false,
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
                  child: OutlinedButton.icon(
                    onPressed: _stop,
                    icon: const Icon(Icons.stop_circle_outlined),
                    label: const Text('Stop'),
                    style: OutlinedButton.styleFrom(
                      minimumSize: const Size.fromHeight(48),
                      foregroundColor: scheme.error,
                    ),
                  ),
                ),
              ),
          ],
        ),
      ),
    );
  }

  Widget _statusRow(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    final String label;
    final IconData icon;
    switch (_phase) {
      case _Phase.thinking:
        label = '$_activity · thinking…';
        icon = Icons.psychology_outlined;
      case _Phase.writing:
        label = '$_activity…';
        icon = Icons.edit_outlined;
      case _Phase.idle || _Phase.error:
        if (_body.isEmpty) return const SizedBox(height: 4);
        final saved = _saved;
        label = [
          '$_words words',
          if (saved != null) 'Saved ${DateFormat('d MMM, h:mm a').format(saved.updatedAt)}',
          if (_editing) 'Editing',
        ].join('  ·  ');
        icon = _editing ? Icons.edit_note : Icons.check_circle_outline;
    }
    return Padding(
      padding: const EdgeInsets.only(bottom: 12, left: 4),
      child: Row(
        children: [
          Icon(icon, size: 16, color: scheme.primary),
          const SizedBox(width: 6),
          Expanded(
            child: Text(label,
                style: text.labelMedium?.copyWith(color: scheme.onSurfaceVariant),
                maxLines: 1,
                overflow: TextOverflow.ellipsis),
          ),
        ],
      ),
    );
  }

  Widget _paper(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final paper = isDark ? const Color(0xFF1B2029) : Colors.white;
    final ink = isDark ? const Color(0xFFE6E8EE) : const Color(0xFF1D232E);
    final style = TextStyle(fontSize: 15.5, height: 1.6, color: ink);

    Widget content;
    if (_editing) {
      content = TextField(
        controller: _editor,
        maxLines: null,
        autofocus: true,
        style: style,
        decoration: const InputDecoration(
          filled: false,
          border: InputBorder.none,
          enabledBorder: InputBorder.none,
          focusedBorder: InputBorder.none,
          contentPadding: EdgeInsets.zero,
        ),
      );
    } else if (_body.isEmpty && _busy) {
      content = _Skeleton(color: ink.withValues(alpha: 0.08));
    } else {
      content = SelectableText(
        _phase == _Phase.writing ? '$_body ▍' : _body,
        style: style,
      );
    }

    return Container(
      padding: const EdgeInsets.fromLTRB(22, 24, 22, 28),
      decoration: BoxDecoration(
        color: paper,
        borderRadius: BorderRadius.circular(14),
        boxShadow: [
          BoxShadow(
            color: Colors.black.withValues(alpha: isDark ? 0.3 : 0.07),
            blurRadius: 18,
            offset: const Offset(0, 6),
          ),
        ],
      ),
      child: content,
    );
  }

  Widget _actionBar(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Material(
      color: scheme.surfaceContainerLow,
      child: SafeArea(
        top: false,
        child: Container(
          decoration: BoxDecoration(
            border: Border(
                top: BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.5))),
          ),
          padding: const EdgeInsets.fromLTRB(8, 8, 8, 8),
          child: Row(
            children: [
              _ActionButton(
                icon: _editing ? Icons.check : Icons.edit_outlined,
                label: _editing ? 'Done' : 'Edit',
                onTap: _toggleEdit,
              ),
              _ActionButton(
                icon: Icons.auto_fix_high_outlined,
                label: 'Refine',
                onTap: _request == null ? null : _openRefine,
              ),
              _ActionButton(
                icon: Icons.copy_outlined,
                label: 'Copy',
                onTap: _copy,
              ),
              Expanded(
                flex: 2,
                child: Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 6),
                  child: FilledButton.icon(
                    style: FilledButton.styleFrom(minimumSize: const Size(0, 48)),
                    onPressed: _export,
                    icon: const Icon(Icons.ios_share, size: 20),
                    label: const Text('Export'),
                  ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _ActionButton extends StatelessWidget {
  const _ActionButton({required this.icon, required this.label, this.onTap});
  final IconData icon;
  final String label;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final color = onTap == null
        ? scheme.onSurface.withValues(alpha: 0.38)
        : scheme.onSurfaceVariant;
    return Expanded(
      child: InkWell(
        borderRadius: BorderRadius.circular(12),
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(vertical: 6),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Icon(icon, color: color),
              const SizedBox(height: 2),
              Text(label,
                  style: Theme.of(context)
                      .textTheme
                      .labelSmall
                      ?.copyWith(color: color)),
            ],
          ),
        ),
      ),
    );
  }
}

/// Grey placeholder lines shown while Claude is thinking.
class _Skeleton extends StatelessWidget {
  const _Skeleton({required this.color});
  final Color color;

  @override
  Widget build(BuildContext context) {
    const widths = [0.4, 1.0, 0.95, 1.0, 0.7, 0.0, 1.0, 0.92, 0.98, 0.6];
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (final w in widths)
          w == 0
              ? const SizedBox(height: 18)
              : FractionallySizedBox(
                  widthFactor: w,
                  child: Container(
                    height: 12,
                    margin: const EdgeInsets.only(bottom: 10),
                    decoration: BoxDecoration(
                      color: color,
                      borderRadius: BorderRadius.circular(6),
                    ),
                  ),
                ),
      ],
    );
  }
}

class _RefineSheet extends StatefulWidget {
  const _RefineSheet();

  @override
  State<_RefineSheet> createState() => _RefineSheetState();
}

class _RefineSheetState extends State<_RefineSheet> {
  final _controller = TextEditingController();

  static const _quick = [
    ('Shorter', 'Make it noticeably shorter and tighter, without losing the strongest points.'),
    ('More formal', 'Make the tone more formal and polished.'),
    ('Warmer', 'Make the tone warmer and more personable.'),
    ('Stronger opening', 'Rewrite the opening paragraph to be more specific and compelling.'),
    ('Show results', 'Emphasise concrete, measurable results that appear in the resume.'),
    ('Fix flow', 'Improve grammar, flow and transitions without changing the content.'),
    ('Less generic', 'Remove any generic or cliched phrases and make every sentence specific to this job.'),
  ];

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    return Padding(
      padding: EdgeInsets.only(
        left: 20,
        right: 20,
        bottom: MediaQuery.of(context).viewInsets.bottom + 20,
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text('Refine with Claude', style: text.titleLarge),
          const SizedBox(height: 4),
          Text('Pick a quick change or describe your own. Your manual edits are kept.',
              style: text.bodyMedium?.copyWith(
                  color: Theme.of(context).colorScheme.onSurfaceVariant)),
          const SizedBox(height: 16),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final (label, instruction) in _quick)
                ActionChip(
                  label: Text(label),
                  onPressed: () => Navigator.pop(context, instruction),
                ),
            ],
          ),
          const SizedBox(height: 16),
          TextField(
            controller: _controller,
            minLines: 2,
            maxLines: 4,
            textCapitalization: TextCapitalization.sentences,
            decoration: const InputDecoration(
              labelText: 'Your own instruction',
              hintText: 'e.g. Mention my shutdown planning experience in paragraph two',
              alignLabelWithHint: true,
            ),
          ),
          const SizedBox(height: 12),
          FilledButton.icon(
            onPressed: () => Navigator.pop(context, _controller.text),
            icon: const Icon(Icons.auto_fix_high),
            label: const Text('Apply'),
          ),
        ],
      ),
    );
  }
}

extension on String {
  String ifEmpty(String fallback) => isEmpty ? fallback : this;
}
