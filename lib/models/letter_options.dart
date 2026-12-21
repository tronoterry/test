/// User-selectable knobs that shape how the cover letter is written.
enum LetterTone {
  professional('Professional', 'Polished, confident and businesslike.'),
  warm('Warm', 'Friendly and personable while staying professional.'),
  enthusiastic('Enthusiastic', 'Energetic, showing genuine excitement for the role.'),
  direct('Direct', 'Crisp and to the point, results first.'),
  executive('Executive', 'Strategic and authoritative, suited to senior roles.');

  const LetterTone(this.label, this.description);
  final String label;
  final String description;
}

enum LetterLength {
  short('Short', 180, '~180 words'),
  standard('Standard', 300, '~300 words'),
  detailed('Detailed', 420, '~420 words');

  const LetterLength(this.label, this.targetWords, this.hint);
  final String label;
  final int targetWords;
  final String hint;
}

/// Maps to the API's `output_config.effort`. Lower effort is faster and cheaper.
enum WritingQuality {
  fast('Fast', 'low'),
  balanced('Balanced', 'medium'),
  best('Best', 'high');

  const WritingQuality(this.label, this.effort);
  final String label;
  final String effort;
}

/// Everything the prompt needs for one letter.
class LetterRequest {
  const LetterRequest({
    required this.resume,
    required this.jobDescription,
    this.companyName = '',
    this.roleTitle = '',
    this.hiringManager = '',
    this.highlights = '',
    this.tone = LetterTone.professional,
    this.length = LetterLength.standard,
    this.quality = WritingQuality.balanced,
    this.candidateName = '',
    this.language = 'Australian English',
  });

  final ResumeData resume;
  final String jobDescription;
  final String companyName;
  final String roleTitle;
  final String hiringManager;
  final String highlights;
  final LetterTone tone;
  final LetterLength length;
  final WritingQuality quality;
  final String candidateName;
  final String language;
}

/// A resume as the app holds it: extracted text, plus the original PDF bytes
/// when text extraction failed (e.g. a scanned resume) so Claude can read the
/// PDF directly instead.
class ResumeData {
  const ResumeData({
    required this.fileName,
    required this.text,
    this.pdfBase64,
    required this.addedAt,
  });

  final String fileName;
  final String text;
  final String? pdfBase64;
  final DateTime addedAt;

  bool get usesPdfDocument => pdfBase64 != null && pdfBase64!.isNotEmpty;

  int get wordCount =>
      text.trim().isEmpty ? 0 : text.trim().split(RegExp(r'\s+')).length;

  Map<String, dynamic> toJson() => {
        'fileName': fileName,
        'text': text,
        if (pdfBase64 != null) 'pdfBase64': pdfBase64,
        'addedAt': addedAt.toIso8601String(),
      };

  factory ResumeData.fromJson(Map<String, dynamic> json) => ResumeData(
        fileName: json['fileName'] as String? ?? 'resume',
        text: json['text'] as String? ?? '',
        pdfBase64: json['pdfBase64'] as String?,
        addedAt: DateTime.tryParse(json['addedAt'] as String? ?? '') ??
            DateTime.now(),
      );
}
