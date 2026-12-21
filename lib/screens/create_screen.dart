import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:intl/intl.dart';

import '../models/letter_options.dart';
import '../services/document_store.dart';
import '../services/file_text_service.dart';
import '../services/settings_store.dart';
import '../theme/app_theme.dart';
import '../widgets/common.dart';
import 'home_shell.dart';
import 'result_screen.dart';

/// The "Write" tab: resume, job details and style options, then Generate.
class CreateScreen extends StatefulWidget {
  const CreateScreen({super.key});

  @override
  State<CreateScreen> createState() => _CreateScreenState();
}

class _CreateScreenState extends State<CreateScreen> {
  final _settings = SettingsStore.instance;
  final _docs = DocumentStore.instance;

  final _job = TextEditingController();
  final _company = TextEditingController();
  final _role = TextEditingController();
  final _manager = TextEditingController();
  final _highlights = TextEditingController();

  late LetterTone _tone = _settings.defaultTone;
  late LetterLength _length = _settings.defaultLength;
  late WritingQuality _quality = _settings.defaultQuality;

  bool _readingResume = false;
  bool _readingJob = false;
  bool _showMore = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _job.addListener(_refresh);
  }

  void _refresh() => setState(() {});

  @override
  void dispose() {
    _job.removeListener(_refresh);
    for (final c in [_job, _company, _role, _manager, _highlights]) {
      c.dispose();
    }
    super.dispose();
  }

  bool get _canGenerate =>
      _docs.resume != null &&
      _job.text.trim().length >= 40 &&
      !_readingResume &&
      !_readingJob;

  String? get _blocker {
    if (_docs.resume == null) return 'Add your resume to continue.';
    if (_job.text.trim().isEmpty) return 'Add the job description to continue.';
    if (_job.text.trim().length < 40) {
      return 'The job description looks too short. Paste the full ad.';
    }
    return null;
  }

  // ---------------------------------------------------------------- resume

  Future<void> _pickResume() async {
    setState(() {
      _error = null;
      _readingResume = true;
    });
    try {
      final result =
          await FileTextService.pickAndExtract(FileTextService.resumeExtensions);
      if (result == null) return;
      final (name, extracted) = result;
      if (extracted.text.isEmpty && extracted.pdfBase64 == null) {
        throw FileReadException('No text could be found in that file.');
      }
      await _docs.saveResume(ResumeData(
        fileName: name,
        text: extracted.text,
        pdfBase64: extracted.pdfBase64,
        addedAt: DateTime.now(),
      ));
      if (mounted) {
        showSnack(
            context,
            extracted.pdfBase64 != null
                ? 'Scanned PDF saved. Claude will read it directly.'
                : 'Resume saved for future letters.');
      }
    } catch (e) {
      setState(() => _error = 'Could not read the resume. $e');
    } finally {
      if (mounted) setState(() => _readingResume = false);
    }
  }

  Future<void> _pasteResume() async {
    final text = await showDialog<String>(
      context: context,
      builder: (_) => const _PasteTextDialog(
        title: 'Paste your resume',
        hint: 'Paste the full text of your resume…',
      ),
    );
    if (text == null || text.trim().isEmpty) return;
    await _docs.saveResume(ResumeData(
      fileName: 'Pasted resume',
      text: text.trim(),
      addedAt: DateTime.now(),
    ));
  }

  Future<void> _previewResume() async {
    final resume = _docs.resume!;
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (context) => DraggableScrollableSheet(
        expand: false,
        initialChildSize: 0.75,
        maxChildSize: 0.95,
        builder: (context, controller) => ListView(
          controller: controller,
          padding: const EdgeInsets.fromLTRB(20, 0, 20, 32),
          children: [
            Text(resume.fileName, style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 12),
            if (resume.usesPdfDocument)
              const Padding(
                padding: EdgeInsets.only(bottom: 12),
                child: Notice(
                  kind: NoticeKind.warning,
                  message:
                      'This PDF has little selectable text (it may be scanned), '
                      'so the original file is sent to Claude, which reads it directly.',
                ),
              ),
            SelectableText(
              resume.text.isEmpty ? '(No extractable text)' : resume.text,
              style: Theme.of(context)
                  .textTheme
                  .bodyMedium
                  ?.copyWith(height: 1.45),
            ),
          ],
        ),
      ),
    );
  }

  // ------------------------------------------------------------------ job

  Future<void> _pickJobFile() async {
    setState(() {
      _error = null;
      _readingJob = true;
    });
    try {
      final result =
          await FileTextService.pickAndExtract(FileTextService.jobExtensions);
      if (result == null) return;
      final (_, extracted) = result;
      if (extracted.text.trim().isEmpty) {
        throw FileReadException(
            'No selectable text was found. Paste the job description instead.');
      }
      _job.text = extracted.text;
    } catch (e) {
      setState(() => _error = 'Could not read the job description. $e');
    } finally {
      if (mounted) setState(() => _readingJob = false);
    }
  }

  Future<void> _pasteJob() async {
    final data = await Clipboard.getData(Clipboard.kTextPlain);
    final text = data?.text?.trim() ?? '';
    if (text.isEmpty) {
      if (mounted) showSnack(context, 'Clipboard is empty.');
      return;
    }
    _job.text = text;
  }

  void _clearForm() {
    setState(() {
      for (final c in [_job, _company, _role, _manager, _highlights]) {
        c.clear();
      }
      _error = null;
    });
  }

  // -------------------------------------------------------------- generate

  Future<void> _generate() async {
    FocusManager.instance.primaryFocus?.unfocus();
    if (!_settings.hasApiKey) {
      setState(() => _error = null);
      homeTab.value = HomeShell.settingsTab;
      showSnack(context, 'Add your Anthropic API key first.');
      return;
    }
    final request = LetterRequest(
      resume: _docs.resume!,
      jobDescription: _job.text.trim(),
      companyName: _company.text.trim(),
      roleTitle: _role.text.trim(),
      hiringManager: _manager.text.trim(),
      highlights: _highlights.text.trim(),
      tone: _tone,
      length: _length,
      quality: _quality,
      candidateName: _settings.profile.fullName,
      language: _settings.language,
    );
    await Navigator.of(context).push(MaterialPageRoute(
      builder: (_) => ResultScreen.generate(request: request),
    ));
  }

  // ------------------------------------------------------------------- UI

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;
    return ListenableBuilder(
      listenable: Listenable.merge([_settings, _docs]),
      builder: (context, _) => Scaffold(
        body: SafeArea(
          bottom: false,
          child: CustomScrollView(
            slivers: [
              SliverToBoxAdapter(
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(20, 20, 12, 8),
                  child: Row(
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text('LetterCraft',
                                style: text.labelLarge?.copyWith(
                                    color: scheme.primary, letterSpacing: 1)),
                            const SizedBox(height: 4),
                            Text('New cover letter',
                                style: text.headlineSmall),
                            const SizedBox(height: 4),
                            Text(
                              'Tailored to the job, grounded in your resume.',
                              style: text.bodyMedium
                                  ?.copyWith(color: scheme.onSurfaceVariant),
                            ),
                          ],
                        ),
                      ),
                      IconButton(
                        tooltip: 'Clear job details',
                        onPressed: _clearForm,
                        icon: const Icon(Icons.restart_alt),
                      ),
                    ],
                  ),
                ),
              ),
              SliverPadding(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 120),
                sliver: SliverList.list(
                  children: [
                    if (!_settings.hasApiKey) ...[
                      Notice(
                        kind: NoticeKind.warning,
                        message:
                            'Add your Anthropic API key to start writing letters.',
                        action: 'Add key',
                        onAction: () => homeTab.value = HomeShell.settingsTab,
                      ),
                      const SizedBox(height: AppTheme.gap),
                    ],
                    _resumeCard(context),
                    const SizedBox(height: AppTheme.gap),
                    _jobCard(context),
                    const SizedBox(height: AppTheme.gap),
                    _styleCard(context),
                    if (_error != null) ...[
                      const SizedBox(height: AppTheme.gap),
                      Notice(
                        kind: NoticeKind.error,
                        message: _error!,
                        onClose: () => setState(() => _error = null),
                      ),
                    ],
                  ],
                ),
              ),
            ],
          ),
        ),
        bottomSheet: MediaQuery.of(context).viewInsets.bottom > 0
            ? null
            : _generateBar(context),
      ),
    );
  }

  Widget _generateBar(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final blocker = _blocker;
    return Material(
      color: scheme.surface,
      child: Container(
        decoration: BoxDecoration(
          border: Border(top: BorderSide(color: scheme.outlineVariant.withValues(alpha: 0.5))),
        ),
        padding: const EdgeInsets.fromLTRB(16, 10, 16, 12),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            if (blocker != null)
              Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: Text(blocker,
                    style: Theme.of(context)
                        .textTheme
                        .bodySmall
                        ?.copyWith(color: scheme.onSurfaceVariant)),
              ),
            FilledButton.icon(
              onPressed: _canGenerate ? _generate : null,
              icon: const Icon(Icons.auto_awesome),
              label: const Text('Write my cover letter'),
            ),
          ],
        ),
      ),
    );
  }

  Widget _resumeCard(BuildContext context) {
    final resume = _docs.resume;
    final scheme = Theme.of(context).colorScheme;
    final text = Theme.of(context).textTheme;

    if (_readingResume) {
      return const SectionCard(
        step: 1,
        title: 'Your resume',
        child: Padding(
          padding: EdgeInsets.symmetric(vertical: 12),
          child: Column(
            children: [
              LinearProgressIndicator(),
              SizedBox(height: 12),
              Text('Reading your resume…'),
            ],
          ),
        ),
      );
    }

    if (resume == null) {
      return SectionCard(
        step: 1,
        title: 'Your resume',
        subtitle: 'Saved on this device and reused for every letter.',
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            InkWell(
              borderRadius: BorderRadius.circular(14),
              onTap: _pickResume,
              child: Container(
                padding: const EdgeInsets.symmetric(vertical: 26),
                decoration: BoxDecoration(
                  color: scheme.primaryContainer.withValues(alpha: 0.35),
                  borderRadius: BorderRadius.circular(14),
                  border: Border.all(
                      color: scheme.primary.withValues(alpha: 0.4), width: 1.2),
                ),
                child: Column(
                  children: [
                    Icon(Icons.upload_file_rounded,
                        size: 36, color: scheme.primary),
                    const SizedBox(height: 8),
                    Text('Upload resume',
                        style: text.titleMedium
                            ?.copyWith(color: scheme.primary)),
                    const SizedBox(height: 2),
                    Text('PDF, DOCX or TXT',
                        style: text.bodySmall
                            ?.copyWith(color: scheme.onSurfaceVariant)),
                  ],
                ),
              ),
            ),
            const SizedBox(height: 8),
            TextButton.icon(
              onPressed: _pasteResume,
              icon: const Icon(Icons.content_paste, size: 18),
              label: const Text('Paste text instead'),
            ),
          ],
        ),
      );
    }

    return SectionCard(
      step: 1,
      title: 'Your resume',
      trailing: Icon(Icons.check_circle, color: scheme.primary),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              color: scheme.surfaceContainer,
              borderRadius: BorderRadius.circular(12),
            ),
            child: Row(
              children: [
                Container(
                  width: 44,
                  height: 44,
                  decoration: BoxDecoration(
                    color: scheme.primaryContainer,
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Icon(Icons.description_outlined,
                      color: scheme.onPrimaryContainer),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(resume.fileName,
                          style: text.titleSmall,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis),
                      const SizedBox(height: 4),
                      Wrap(
                        spacing: 6,
                        runSpacing: 4,
                        children: [
                          if (resume.usesPdfDocument)
                            const Tag('Scanned PDF',
                                icon: Icons.document_scanner_outlined)
                          else
                            Tag('${resume.wordCount} words'),
                          Tag('Added ${DateFormat('d MMM').format(resume.addedAt)}'),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 10),
          Row(
            children: [
              Expanded(
                child: OutlinedButton.icon(
                  onPressed: _previewResume,
                  icon: const Icon(Icons.visibility_outlined, size: 18),
                  label: const Text('Preview'),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: OutlinedButton.icon(
                  onPressed: _pickResume,
                  icon: const Icon(Icons.swap_horiz, size: 18),
                  label: const Text('Replace'),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }

  Widget _jobCard(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final chars = _job.text.trim().length;
    return SectionCard(
      step: 2,
      title: 'The job',
      subtitle: 'Paste the ad, or attach it as a file.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Expanded(
                child: TextField(
                  controller: _role,
                  textCapitalization: TextCapitalization.words,
                  textInputAction: TextInputAction.next,
                  decoration: const InputDecoration(
                    labelText: 'Job title',
                    hintText: 'e.g. Project Engineer',
                  ),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: TextField(
                  controller: _company,
                  textCapitalization: TextCapitalization.words,
                  textInputAction: TextInputAction.next,
                  decoration: const InputDecoration(
                    labelText: 'Company',
                    hintText: 'e.g. AGL',
                  ),
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          TextField(
            controller: _job,
            minLines: 6,
            maxLines: 12,
            textCapitalization: TextCapitalization.sentences,
            decoration: InputDecoration(
              labelText: 'Job description',
              alignLabelWithHint: true,
              hintText: 'Paste the full job description here…',
              suffixIcon: _job.text.isEmpty
                  ? null
                  : IconButton(
                      tooltip: 'Clear',
                      icon: const Icon(Icons.clear),
                      onPressed: _job.clear,
                    ),
            ),
          ),
          if (_readingJob)
            const Padding(
              padding: EdgeInsets.only(top: 8),
              child: LinearProgressIndicator(),
            ),
          const SizedBox(height: 8),
          Row(
            children: [
              TextButton.icon(
                onPressed: _pasteJob,
                icon: const Icon(Icons.content_paste, size: 18),
                label: const Text('Paste'),
              ),
              TextButton.icon(
                onPressed: _readingJob ? null : _pickJobFile,
                icon: const Icon(Icons.attach_file, size: 18),
                label: const Text('Attach file'),
              ),
              const Spacer(),
              if (chars > 0)
                Text('${NumberFormat.decimalPattern().format(chars)} chars',
                    style: Theme.of(context)
                        .textTheme
                        .labelSmall
                        ?.copyWith(color: scheme.onSurfaceVariant)),
            ],
          ),
        ],
      ),
    );
  }

  Widget _styleCard(BuildContext context) {
    final text = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    return SectionCard(
      step: 3,
      title: 'Style',
      subtitle: 'Set your usual choices in Settings.',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text('Tone', style: text.labelLarge),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final tone in LetterTone.values)
                ChoiceChip(
                  label: Text(tone.label),
                  selected: _tone == tone,
                  onSelected: (_) => setState(() => _tone = tone),
                ),
            ],
          ),
          Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Text(_tone.description,
                style: text.bodySmall?.copyWith(color: scheme.onSurfaceVariant)),
          ),
          const SizedBox(height: 16),
          Text('Length', style: text.labelLarge),
          const SizedBox(height: 8),
          SegmentedButton<LetterLength>(
            showSelectedIcon: false,
            segments: [
              for (final l in LetterLength.values)
                ButtonSegment(value: l, label: Text(l.label)),
            ],
            selected: {_length},
            onSelectionChanged: (s) => setState(() => _length = s.first),
          ),
          Padding(
            padding: const EdgeInsets.only(top: 6),
            child: Text(_length.hint,
                style: text.bodySmall?.copyWith(color: scheme.onSurfaceVariant)),
          ),
          const SizedBox(height: 8),
          Theme(
            data: Theme.of(context).copyWith(dividerColor: Colors.transparent),
            child: ExpansionTile(
              tilePadding: EdgeInsets.zero,
              childrenPadding: EdgeInsets.zero,
              initiallyExpanded: _showMore,
              onExpansionChanged: (v) => setState(() => _showMore = v),
              title: Text('More options', style: text.labelLarge),
              children: [
                TextField(
                  controller: _manager,
                  textCapitalization: TextCapitalization.words,
                  decoration: const InputDecoration(
                    labelText: 'Hiring manager (optional)',
                    hintText: 'e.g. Ms Sarah Chen',
                  ),
                ),
                const SizedBox(height: 12),
                TextField(
                  controller: _highlights,
                  minLines: 2,
                  maxLines: 5,
                  textCapitalization: TextCapitalization.sentences,
                  decoration: const InputDecoration(
                    labelText: 'Anything to emphasise? (optional)',
                    alignLabelWithHint: true,
                    hintText:
                        'e.g. I led the 2024 boiler overhaul; I\'m relocating to Newcastle; mention my HV ticket',
                  ),
                ),
                const SizedBox(height: 16),
                Align(
                  alignment: Alignment.centerLeft,
                  child: Text('Writing quality', style: text.labelLarge),
                ),
                const SizedBox(height: 8),
                SegmentedButton<WritingQuality>(
                  showSelectedIcon: false,
                  segments: [
                    for (final q in WritingQuality.values)
                      ButtonSegment(value: q, label: Text(q.label)),
                  ],
                  selected: {_quality},
                  onSelectionChanged: (s) => setState(() => _quality = s.first),
                ),
                Padding(
                  padding: const EdgeInsets.only(top: 6, bottom: 4),
                  child: Text(
                    'Higher quality takes a little longer. Model: ${_settings.modelOption.label}.',
                    style:
                        text.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class _PasteTextDialog extends StatefulWidget {
  const _PasteTextDialog({required this.title, required this.hint});
  final String title;
  final String hint;

  @override
  State<_PasteTextDialog> createState() => _PasteTextDialogState();
}

class _PasteTextDialogState extends State<_PasteTextDialog> {
  final _controller = TextEditingController();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: Text(widget.title),
      content: SizedBox(
        width: double.maxFinite,
        child: TextField(
          controller: _controller,
          autofocus: true,
          minLines: 8,
          maxLines: 14,
          decoration: InputDecoration(hintText: widget.hint),
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.pop(context),
          child: const Text('Cancel'),
        ),
        FilledButton(
          style: FilledButton.styleFrom(minimumSize: const Size(88, 44)),
          onPressed: () => Navigator.pop(context, _controller.text),
          child: const Text('Save'),
        ),
      ],
    );
  }
}
