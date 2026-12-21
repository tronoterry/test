import 'package:intl/intl.dart';

import '../models/letter_options.dart';

/// Builds the system prompt and user content blocks sent to Claude.
class PromptBuilder {
  PromptBuilder._();

  static const String systemPrompt = '''
You are an experienced career coach and professional writer. You write cover letters that hiring managers actually finish reading: specific, confident, human, and free of clichés.

Ground rules:
- Use only facts found in the candidate's resume and the notes they provide. Never invent employers, titles, dates, metrics, qualifications or skills. If the job asks for something the resume doesn't show, don't claim it; lean on adjacent, real experience instead.
- Tailor the letter to the specific role: connect two or three of the candidate's most relevant achievements to the job's key requirements, and say why this company or role appeals, using details from the job description.
- Open with a strong, specific first sentence. Avoid stock phrases such as "I am writing to express my interest", "I believe I would be a great fit", "team player", or "passionate about".
- Close with a short, confident call to action.

Format:
- Plain text only. No markdown, no bullet symbols, no headings, no bold.
- Start with the salutation line and end with the sign-off and the candidate's name. Do not include a date, addresses, a subject line or contact details; the app adds the letterhead.
- Separate paragraphs with a single blank line.
- Never leave placeholder brackets such as [Company]. If a detail is unknown, write around it.
- Output the letter only, with no preamble or commentary.''';

  static String _context(LetterRequest r) {
    final facts = <String>[
      if (r.candidateName.trim().isNotEmpty)
        'Candidate name (use in the sign-off): ${r.candidateName.trim()}',
      if (r.companyName.trim().isNotEmpty) 'Company: ${r.companyName.trim()}',
      if (r.roleTitle.trim().isNotEmpty) 'Role: ${r.roleTitle.trim()}',
      if (r.hiringManager.trim().isNotEmpty)
        'Address the letter to: ${r.hiringManager.trim()}'
      else
        'Hiring manager name unknown: use "Dear Hiring Manager," unless the job description names a person.',
      'Tone: ${r.tone.label}. ${r.tone.description}',
      'Length: about ${r.length.targetWords} words in 3 to 5 paragraphs.',
      'Language and spelling: ${r.language}.',
      "Today's date: ${DateFormat('d MMMM y').format(DateTime.now())}.",
    ];
    return facts.map((f) => '- $f').join('\n');
  }

  static String _resumeSection(ResumeData resume) => resume.usesPdfDocument
      ? 'The candidate\'s resume is the attached PDF document.'
          '${resume.text.isNotEmpty ? '\n\nPartial text extracted from it:\n<resume>\n${resume.text}\n</resume>' : ''}'
      : '<resume>\n${resume.text}\n</resume>';

  static String _highlights(LetterRequest r) => r.highlights.trim().isEmpty
      ? ''
      : '\n\nThings the candidate especially wants to emphasise (treat as true, first-hand information):\n<notes>\n${r.highlights.trim()}\n</notes>';

  static List<Map<String, dynamic>> _withResumeDocument(
      ResumeData resume, String text) {
    return [
      if (resume.usesPdfDocument)
        {
          'type': 'document',
          'source': {
            'type': 'base64',
            'media_type': 'application/pdf',
            'data': resume.pdfBase64,
          },
          'title': resume.fileName,
        },
      {'type': 'text', 'text': text},
    ];
  }

  /// Content blocks for a brand-new letter.
  static List<Map<String, dynamic>> newLetter(LetterRequest r) {
    final text = '''
Write a cover letter for this application.

${_resumeSection(r.resume)}

<job_description>
${r.jobDescription.trim()}
</job_description>

Details:
${_context(r)}${_highlights(r)}''';
    return _withResumeDocument(r.resume, text);
  }

  /// Content blocks for revising an existing (possibly user-edited) letter.
  static List<Map<String, dynamic>> revision(
      LetterRequest r, String currentLetter, String instruction) {
    final text = '''
Here is a cover letter draft for this application. Revise it as instructed and return the complete revised letter only. Keep everything the instruction doesn't ask you to change, including any edits the candidate made by hand, and keep to the ground rules. Where the instruction conflicts with the details below (for example on length or tone), follow the instruction.

${_resumeSection(r.resume)}

<job_description>
${r.jobDescription.trim()}
</job_description>

Details:
${_context(r)}${_highlights(r)}

<current_letter>
${currentLetter.trim()}
</current_letter>

Revision instruction: ${instruction.trim()}''';
    return _withResumeDocument(r.resume, text);
  }
}
