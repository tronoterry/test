import 'package:material_ui/material_ui.dart';
import 'package:intl/intl.dart';

import '../models/saved_letter.dart';
import '../services/document_store.dart';
import '../widgets/common.dart';
import 'home_shell.dart';
import 'result_screen.dart';

/// The "Letters" tab: every generated letter, searchable, newest first.
class HistoryScreen extends StatefulWidget {
  const HistoryScreen({super.key});

  @override
  State<HistoryScreen> createState() => _HistoryScreenState();
}

class _HistoryScreenState extends State<HistoryScreen> {
  final _docs = DocumentStore.instance;
  final _search = TextEditingController();
  String _query = '';

  @override
  void dispose() {
    _search.dispose();
    super.dispose();
  }

  List<SavedLetter> get _filtered {
    final q = _query.trim().toLowerCase();
    if (q.isEmpty) return _docs.letters;
    return _docs.letters
        .where((l) =>
            l.title.toLowerCase().contains(q) ||
            l.company.toLowerCase().contains(q) ||
            l.role.toLowerCase().contains(q) ||
            l.body.toLowerCase().contains(q))
        .toList();
  }

  Future<void> _delete(SavedLetter letter) async {
    await _docs.deleteLetter(letter.id);
    if (!mounted) return;
    ScaffoldMessenger.of(context)
      ..hideCurrentSnackBar()
      ..showSnackBar(SnackBar(
        content: const Text('Letter deleted'),
        action: SnackBarAction(
          label: 'Undo',
          onPressed: () => _docs.upsertLetter(letter),
        ),
      ));
  }

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    return ListenableBuilder(
      listenable: _docs,
      builder: (context, _) {
        final letters = _filtered;
        return Scaffold(
          body: SafeArea(
            bottom: false,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Padding(
                  padding: const EdgeInsets.fromLTRB(20, 20, 20, 4),
                  child: Text('Your letters', style: text.headlineSmall),
                ),
                Padding(
                  padding: const EdgeInsets.fromLTRB(20, 0, 20, 12),
                  child: Text(
                    _docs.letters.isEmpty
                        ? 'Letters you write are saved here automatically.'
                        : '${_docs.letters.length} saved on this device',
                    style: text.bodyMedium
                        ?.copyWith(color: scheme.onSurfaceVariant),
                  ),
                ),
                if (_docs.letters.isNotEmpty)
                  Padding(
                    padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
                    child: TextField(
                      controller: _search,
                      onChanged: (v) => setState(() => _query = v),
                      decoration: InputDecoration(
                        hintText: 'Search by job, company or text',
                        prefixIcon: const Icon(Icons.search),
                        suffixIcon: _query.isEmpty
                            ? null
                            : IconButton(
                                icon: const Icon(Icons.clear),
                                onPressed: () {
                                  _search.clear();
                                  setState(() => _query = '');
                                },
                              ),
                      ),
                    ),
                  ),
                Expanded(
                  child: _docs.letters.isEmpty
                      ? EmptyState(
                          icon: Icons.mail_outline,
                          title: 'No letters yet',
                          message:
                              'Write your first cover letter and it will appear here, ready to edit, export or reuse.',
                          action: FilledButton.icon(
                            style: FilledButton.styleFrom(
                                minimumSize: const Size(200, 48)),
                            onPressed: () =>
                                homeTab.value = HomeShell.writeTab,
                            icon: const Icon(Icons.edit_note),
                            label: const Text('Write a letter'),
                          ),
                        )
                      : letters.isEmpty
                          ? const EmptyState(
                              icon: Icons.search_off,
                              title: 'No matches',
                              message: 'Try a different search.',
                            )
                          : ListView.separated(
                              padding:
                                  const EdgeInsets.fromLTRB(16, 4, 16, 24),
                              itemCount: letters.length,
                              separatorBuilder: (_, _) =>
                                  const SizedBox(height: 10),
                              itemBuilder: (context, i) {
                                final letter = letters[i];
                                return Dismissible(
                                  key: ValueKey(letter.id),
                                  direction: DismissDirection.endToStart,
                                  background: Container(
                                    alignment: Alignment.centerRight,
                                    padding: const EdgeInsets.only(right: 24),
                                    decoration: BoxDecoration(
                                      color: scheme.errorContainer,
                                      borderRadius: BorderRadius.circular(16),
                                    ),
                                    child: Icon(Icons.delete_outline,
                                        color: scheme.onErrorContainer),
                                  ),
                                  onDismissed: (_) => _delete(letter),
                                  child: _LetterTile(letter: letter),
                                );
                              },
                            ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}

class _LetterTile extends StatelessWidget {
  const _LetterTile({required this.letter});
  final SavedLetter letter;

  @override
  Widget build(BuildContext context) {
    final text = Theme.of(context).textTheme;
    final scheme = Theme.of(context).colorScheme;
    final preview = letter.body
        .split('\n')
        .map((l) => l.trim())
        .where((l) => l.isNotEmpty && !l.toLowerCase().startsWith('dear'))
        .join(' ');
    final initial = (letter.company.isNotEmpty ? letter.company : letter.title)
        .trim()
        .characters
        .firstOrNull
        ?.toUpperCase() ??
        'L';

    return Card(
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: () => Navigator.of(context).push(MaterialPageRoute(
          builder: (_) => ResultScreen.open(letter: letter),
        )),
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              CircleAvatar(
                radius: 22,
                backgroundColor: scheme.primaryContainer,
                foregroundColor: scheme.onPrimaryContainer,
                child: Text(initial, style: text.titleMedium),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(letter.title,
                        style: text.titleSmall,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis),
                    const SizedBox(height: 4),
                    Text(preview,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: text.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant, height: 1.35)),
                    const SizedBox(height: 8),
                    Wrap(
                      spacing: 6,
                      children: [
                        Tag(DateFormat('d MMM y').format(letter.updatedAt),
                            icon: Icons.schedule),
                        Tag('${letter.wordCount} words'),
                      ],
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
