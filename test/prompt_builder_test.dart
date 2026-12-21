import 'package:cover_letter_app/models/letter_options.dart';
import 'package:cover_letter_app/services/prompt_builder.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  final resume = ResumeData(
    fileName: 'cv.pdf',
    text: 'Jane Doe. Mechanical technician, 8 years at Eraring.',
    addedAt: DateTime(2026),
  );

  test('new letter includes resume, job and details as one text block', () {
    final blocks = PromptBuilder.newLetter(LetterRequest(
      resume: resume,
      jobDescription: 'Maintenance planner wanted in Newcastle.',
      companyName: 'Acme Power',
      roleTitle: 'Maintenance Planner',
      candidateName: 'Jane Doe',
    ));
    expect(blocks, hasLength(1));
    final text = blocks.single['text'] as String;
    expect(text, contains('<resume>'));
    expect(text, contains('Eraring'));
    expect(text, contains('Maintenance planner wanted'));
    expect(text, contains('Company: Acme Power'));
    expect(text, contains('Candidate name (use in the sign-off): Jane Doe'));
    expect(text, contains('Dear Hiring Manager'));
  });

  test('scanned resume is sent as a PDF document block first', () {
    final scanned = ResumeData(
      fileName: 'scan.pdf',
      text: '',
      pdfBase64: 'JVBERi0x',
      addedAt: DateTime(2026),
    );
    final blocks = PromptBuilder.newLetter(
        LetterRequest(resume: scanned, jobDescription: 'Job'));
    expect(blocks.first['type'], 'document');
    expect((blocks.first['source'] as Map)['media_type'], 'application/pdf');
    expect(blocks.last['type'], 'text');
    expect(blocks.last['text'], isNot(contains('<resume>')));
  });

  test('revision carries the current letter and instruction', () {
    final blocks = PromptBuilder.revision(
      LetterRequest(resume: resume, jobDescription: 'Job'),
      'Dear Hiring Manager,\n\nHello.',
      'Make it shorter',
    );
    final text = blocks.single['text'] as String;
    expect(text, contains('<current_letter>'));
    expect(text, contains('Revision instruction: Make it shorter'));
  });
}
