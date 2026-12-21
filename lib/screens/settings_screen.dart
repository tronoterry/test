import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';

import '../models/letter_options.dart';
import '../models/user_profile.dart';
import '../services/anthropic_client.dart';
import '../services/document_store.dart';
import '../services/settings_store.dart';
import '../theme/app_theme.dart';
import '../widgets/common.dart';

/// The "Settings" tab: API key, model, profile, defaults, appearance, data.
class SettingsScreen extends StatefulWidget {
  const SettingsScreen({super.key});

  @override
  State<SettingsScreen> createState() => _SettingsScreenState();
}

class _SettingsScreenState extends State<SettingsScreen> {
  final _settings = SettingsStore.instance;
  final _docs = DocumentStore.instance;

  static const languages = [
    'Australian English',
    'British English',
    'American English',
    'Canadian English',
    'New Zealand English',
  ];

  Future<void> _editApiKey() async {
    final saved = await showDialog<bool>(
      context: context,
      builder: (_) => _ApiKeyDialog(initial: _settings.apiKey ?? ''),
    );
    if (saved == true && mounted) showSnack(context, 'API key saved');
  }

  Future<void> _removeApiKey() async {
    final ok = await _confirm('Remove API key?',
        'You will need to enter it again to write letters.', 'Remove');
    if (ok) await _settings.setApiKey('');
  }

  Future<void> _editProfile() async {
    final profile = await showModalBottomSheet<UserProfile>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (_) => _ProfileSheet(initial: _settings.profile),
    );
    if (profile != null) await _settings.setProfile(profile);
  }

  Future<void> _pickModel() async {
    final custom = TextEditingController(
        text: SettingsStore.models.any((m) => m.id == _settings.model)
            ? ''
            : _settings.model);
    final chosen = await showModalBottomSheet<String>(
      context: context,
      isScrollControlled: true,
      showDragHandle: true,
      builder: (context) => Padding(
        padding: EdgeInsets.only(
            bottom: MediaQuery.of(context).viewInsets.bottom + 16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const ListTile(title: Text('Claude model')),
            RadioGroup<String>(
              groupValue: _settings.model,
              onChanged: (v) => Navigator.pop(context, v),
              child: Column(
                children: [
                  for (final m in SettingsStore.models)
                    RadioListTile<String>(
                      value: m.id,
                      title: Text(m.label),
                      subtitle: Text(m.description),
                    ),
                ],
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
              child: TextField(
                controller: custom,
                decoration: InputDecoration(
                  labelText: 'Or enter a model ID',
                  hintText: 'e.g. claude-fable-5-2',
                  suffixIcon: IconButton(
                    icon: const Icon(Icons.check),
                    onPressed: () => Navigator.pop(context, custom.text),
                  ),
                ),
                onSubmitted: (v) => Navigator.pop(context, v),
              ),
            ),
          ],
        ),
      ),
    );
    custom.dispose();
    if (chosen != null && chosen.trim().isNotEmpty) {
      await _settings.setModel(chosen);
    }
  }

  Future<bool> _confirm(String title, String message, String action) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (context) => AlertDialog(
        title: Text(title),
        content: Text(message),
        actions: [
          TextButton(
              onPressed: () => Navigator.pop(context, false),
              child: const Text('Cancel')),
          TextButton(
              onPressed: () => Navigator.pop(context, true),
              child: Text(action)),
        ],
      ),
    );
    return ok == true;
  }

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    return ListenableBuilder(
      listenable: Listenable.merge([_settings, _docs]),
      builder: (context, _) {
        final profile = _settings.profile;
        return Scaffold(
          body: SafeArea(
            bottom: false,
            child: ListView(
              padding: const EdgeInsets.fromLTRB(16, 20, 16, 32),
              children: [
                Padding(
                  padding: const EdgeInsets.fromLTRB(4, 0, 4, 16),
                  child: Text('Settings', style: text.headlineSmall),
                ),

                // API key
                SectionCard(
                  icon: Icons.key_outlined,
                  title: 'Anthropic API key',
                  subtitle: 'Stored encrypted on this device and sent only to Anthropic.',
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      Row(
                        children: [
                          Icon(
                            _settings.hasApiKey
                                ? Icons.verified_outlined
                                : Icons.error_outline,
                            color: _settings.hasApiKey
                                ? scheme.primary
                                : scheme.error,
                            size: 20,
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: Text(
                              _settings.hasApiKey
                                  ? 'Key saved  ·  ${_mask(_settings.apiKey!)}'
                                  : 'No key yet',
                              style: text.bodyMedium,
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 12),
                      Row(
                        children: [
                          Expanded(
                            child: FilledButton.tonalIcon(
                              style: FilledButton.styleFrom(
                                  minimumSize: const Size(0, 46)),
                              onPressed: _editApiKey,
                              icon: const Icon(Icons.edit_outlined, size: 18),
                              label: Text(
                                  _settings.hasApiKey ? 'Change' : 'Add key'),
                            ),
                          ),
                          if (_settings.hasApiKey) ...[
                            const SizedBox(width: 10),
                            OutlinedButton(
                              onPressed: _removeApiKey,
                              child: const Text('Remove'),
                            ),
                          ],
                        ],
                      ),
                      const SizedBox(height: 8),
                      Text(
                        'Get a key at console.anthropic.com under API keys. Usage is billed to your Anthropic account.',
                        style: text.bodySmall
                            ?.copyWith(color: scheme.onSurfaceVariant),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: AppTheme.gap),

                // Model
                Card(
                  child: ListTile(
                    contentPadding:
                        const EdgeInsets.symmetric(horizontal: 18, vertical: 6),
                    leading: Icon(Icons.memory_outlined, color: scheme.primary),
                    title: const Text('Model'),
                    subtitle: Text(
                        '${_settings.modelOption.label}  ·  ${_settings.modelOption.description}'),
                    trailing: const Icon(Icons.chevron_right),
                    onTap: _pickModel,
                  ),
                ),
                const SizedBox(height: AppTheme.gap),

                // Profile
                SectionCard(
                  icon: Icons.badge_outlined,
                  title: 'Your details',
                  subtitle: 'Used for the sign-off and the PDF letterhead.',
                  trailing: TextButton(
                    onPressed: _editProfile,
                    child: Text(profile.isEmpty ? 'Add' : 'Edit'),
                  ),
                  child: profile.isEmpty
                      ? Text('Not set yet.',
                          style: text.bodyMedium
                              ?.copyWith(color: scheme.onSurfaceVariant))
                      : Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            if (profile.fullName.isNotEmpty)
                              Text(profile.fullName, style: text.titleSmall),
                            if (profile.contactLine.isNotEmpty)
                              Padding(
                                padding: const EdgeInsets.only(top: 4),
                                child: Text(profile.contactLine,
                                    style: text.bodySmall?.copyWith(
                                        color: scheme.onSurfaceVariant)),
                              ),
                          ],
                        ),
                ),
                const SizedBox(height: AppTheme.gap),

                // Defaults
                SectionCard(
                  icon: Icons.tune,
                  title: 'Defaults for new letters',
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      DropdownButtonFormField<LetterTone>(
                        initialValue: _settings.defaultTone,
                        decoration: const InputDecoration(labelText: 'Tone'),
                        items: [
                          for (final t in LetterTone.values)
                            DropdownMenuItem(value: t, child: Text(t.label)),
                        ],
                        onChanged: (v) => _settings.setDefaults(tone: v),
                      ),
                      const SizedBox(height: 12),
                      DropdownButtonFormField<LetterLength>(
                        initialValue: _settings.defaultLength,
                        decoration: const InputDecoration(labelText: 'Length'),
                        items: [
                          for (final l in LetterLength.values)
                            DropdownMenuItem(
                                value: l, child: Text('${l.label} (${l.hint})')),
                        ],
                        onChanged: (v) => _settings.setDefaults(length: v),
                      ),
                      const SizedBox(height: 12),
                      DropdownButtonFormField<WritingQuality>(
                        initialValue: _settings.defaultQuality,
                        decoration:
                            const InputDecoration(labelText: 'Writing quality'),
                        items: [
                          for (final q in WritingQuality.values)
                            DropdownMenuItem(value: q, child: Text(q.label)),
                        ],
                        onChanged: (v) => _settings.setDefaults(quality: v),
                      ),
                      const SizedBox(height: 12),
                      DropdownButtonFormField<String>(
                        initialValue: languages.contains(_settings.language)
                            ? _settings.language
                            : languages.first,
                        decoration: const InputDecoration(
                            labelText: 'Spelling and language'),
                        items: [
                          for (final l in languages)
                            DropdownMenuItem(value: l, child: Text(l)),
                        ],
                        onChanged: (v) => _settings.setDefaults(language: v),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: AppTheme.gap),

                // Appearance
                SectionCard(
                  icon: Icons.palette_outlined,
                  title: 'Appearance',
                  child: SegmentedButton<ThemeMode>(
                    showSelectedIcon: false,
                    segments: const [
                      ButtonSegment(
                          value: ThemeMode.system,
                          label: Text('System'),
                          icon: Icon(Icons.brightness_auto_outlined)),
                      ButtonSegment(
                          value: ThemeMode.light,
                          label: Text('Light'),
                          icon: Icon(Icons.light_mode_outlined)),
                      ButtonSegment(
                          value: ThemeMode.dark,
                          label: Text('Dark'),
                          icon: Icon(Icons.dark_mode_outlined)),
                    ],
                    selected: {_settings.themeMode},
                    onSelectionChanged: (s) => _settings.setThemeMode(s.first),
                  ),
                ),
                const SizedBox(height: AppTheme.gap),

                // Data
                Card(
                  child: Column(
                    children: [
                      ListTile(
                        leading: const Icon(Icons.description_outlined),
                        title: const Text('Remove saved resume'),
                        subtitle: Text(_docs.resume?.fileName ?? 'None saved'),
                        enabled: _docs.resume != null,
                        onTap: () async {
                          if (await _confirm('Remove saved resume?',
                              'You can upload it again any time.', 'Remove')) {
                            await _docs.saveResume(null);
                          }
                        },
                      ),
                      const Divider(indent: 16, endIndent: 16),
                      ListTile(
                        leading: const Icon(Icons.delete_sweep_outlined),
                        title: const Text('Delete all letters'),
                        subtitle: Text('${_docs.letters.length} saved'),
                        enabled: _docs.letters.isNotEmpty,
                        onTap: () async {
                          if (await _confirm('Delete all letters?',
                              'This cannot be undone.', 'Delete all')) {
                            await _docs.clearHistory();
                          }
                        },
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 24),
                Center(
                  child: Text(
                    'LetterCraft 2.0  ·  Your resume and letters stay on this device.',
                    textAlign: TextAlign.center,
                    style:
                        text.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }

  static String _mask(String key) =>
      key.length <= 12 ? '••••' : '${key.substring(0, 7)}…${key.substring(key.length - 4)}';
}

class _ApiKeyDialog extends StatefulWidget {
  const _ApiKeyDialog({required this.initial});
  final String initial;

  @override
  State<_ApiKeyDialog> createState() => _ApiKeyDialogState();
}

class _ApiKeyDialogState extends State<_ApiKeyDialog> {
  late final _controller = TextEditingController(text: widget.initial);
  bool _obscure = true;
  bool _checking = false;
  String? _error;

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  Future<void> _paste() async {
    final data = await Clipboard.getData(Clipboard.kTextPlain);
    if (data?.text != null) _controller.text = data!.text!.trim();
  }

  Future<void> _save() async {
    final key = _controller.text.trim();
    if (key.isEmpty) {
      setState(() => _error = 'Enter your API key.');
      return;
    }
    setState(() {
      _checking = true;
      _error = null;
    });
    try {
      await AnthropicClient.verifyKey(key);
      await SettingsStore.instance.setApiKey(key);
      if (mounted) Navigator.pop(context, true);
    } catch (e) {
      setState(() => _error = e.toString());
    } finally {
      if (mounted) setState(() => _checking = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text('Anthropic API key'),
      content: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          TextField(
            controller: _controller,
            obscureText: _obscure,
            autocorrect: false,
            enableSuggestions: false,
            decoration: InputDecoration(
              labelText: 'sk-ant-…',
              suffixIcon: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  IconButton(
                    tooltip: 'Paste',
                    icon: const Icon(Icons.content_paste),
                    onPressed: _paste,
                  ),
                  IconButton(
                    tooltip: _obscure ? 'Show' : 'Hide',
                    icon: Icon(_obscure
                        ? Icons.visibility_outlined
                        : Icons.visibility_off_outlined),
                    onPressed: () => setState(() => _obscure = !_obscure),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 10),
          Text(
            'The key is checked with Anthropic before it is saved.',
            style: Theme.of(context).textTheme.bodySmall,
          ),
          if (_error != null) ...[
            const SizedBox(height: 12),
            Notice(kind: NoticeKind.error, message: _error!),
          ],
        ],
      ),
      actions: [
        TextButton(
          onPressed: _checking ? null : () => Navigator.pop(context, false),
          child: const Text('Cancel'),
        ),
        FilledButton(
          style: FilledButton.styleFrom(minimumSize: const Size(110, 44)),
          onPressed: _checking ? null : _save,
          child: _checking
              ? const SizedBox(
                  width: 18,
                  height: 18,
                  child: CircularProgressIndicator(strokeWidth: 2))
              : const Text('Verify & save'),
        ),
      ],
    );
  }
}

class _ProfileSheet extends StatefulWidget {
  const _ProfileSheet({required this.initial});
  final UserProfile initial;

  @override
  State<_ProfileSheet> createState() => _ProfileSheetState();
}

class _ProfileSheetState extends State<_ProfileSheet> {
  late final _name = TextEditingController(text: widget.initial.fullName);
  late final _email = TextEditingController(text: widget.initial.email);
  late final _phone = TextEditingController(text: widget.initial.phone);
  late final _location = TextEditingController(text: widget.initial.location);
  late final _website = TextEditingController(text: widget.initial.website);

  @override
  void dispose() {
    for (final c in [_name, _email, _phone, _location, _website]) {
      c.dispose();
    }
    super.dispose();
  }

  Widget _field(TextEditingController c, String label, IconData icon,
          {TextInputType? type, TextCapitalization cap = TextCapitalization.none}) =>
      Padding(
        padding: const EdgeInsets.only(bottom: 12),
        child: TextField(
          controller: c,
          keyboardType: type,
          textCapitalization: cap,
          textInputAction: TextInputAction.next,
          decoration: InputDecoration(labelText: label, prefixIcon: Icon(icon)),
        ),
      );

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: EdgeInsets.only(
          left: 20,
          right: 20,
          bottom: MediaQuery.of(context).viewInsets.bottom + 20),
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text('Your details', style: Theme.of(context).textTheme.titleLarge),
            const SizedBox(height: 16),
            _field(_name, 'Full name', Icons.person_outline,
                cap: TextCapitalization.words),
            _field(_email, 'Email', Icons.alternate_email,
                type: TextInputType.emailAddress),
            _field(_phone, 'Phone', Icons.phone_outlined,
                type: TextInputType.phone),
            _field(_location, 'Location (e.g. Newcastle NSW)',
                Icons.place_outlined,
                cap: TextCapitalization.words),
            _field(_website, 'LinkedIn or website (optional)', Icons.link,
                type: TextInputType.url),
            const SizedBox(height: 4),
            FilledButton(
              onPressed: () => Navigator.pop(
                context,
                UserProfile(
                  fullName: _name.text.trim(),
                  email: _email.text.trim(),
                  phone: _phone.text.trim(),
                  location: _location.text.trim(),
                  website: _website.text.trim(),
                ),
              ),
              child: const Text('Save'),
            ),
          ],
        ),
      ),
    );
  }
}
