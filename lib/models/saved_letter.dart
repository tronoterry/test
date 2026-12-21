/// A generated cover letter kept in the on-device history.
class SavedLetter {
  SavedLetter({
    required this.id,
    required this.title,
    required this.company,
    required this.role,
    required this.body,
    required this.createdAt,
    required this.updatedAt,
    this.tone = '',
    this.model = '',
    this.jobDescription = '',
  });

  final String id;
  String title;
  String company;
  String role;
  String body;
  final DateTime createdAt;
  DateTime updatedAt;
  final String tone;
  final String model;
  final String jobDescription;

  int get wordCount =>
      body.trim().isEmpty ? 0 : body.trim().split(RegExp(r'\s+')).length;

  Map<String, dynamic> toJson() => {
        'id': id,
        'title': title,
        'company': company,
        'role': role,
        'body': body,
        'createdAt': createdAt.toIso8601String(),
        'updatedAt': updatedAt.toIso8601String(),
        'tone': tone,
        'model': model,
        'jobDescription': jobDescription,
      };

  factory SavedLetter.fromJson(Map<String, dynamic> json) {
    final created =
        DateTime.tryParse(json['createdAt'] as String? ?? '') ?? DateTime.now();
    return SavedLetter(
      id: json['id'] as String? ?? created.microsecondsSinceEpoch.toString(),
      title: json['title'] as String? ?? 'Cover letter',
      company: json['company'] as String? ?? '',
      role: json['role'] as String? ?? '',
      body: json['body'] as String? ?? '',
      createdAt: created,
      updatedAt:
          DateTime.tryParse(json['updatedAt'] as String? ?? '') ?? created,
      tone: json['tone'] as String? ?? '',
      model: json['model'] as String? ?? '',
      jobDescription: json['jobDescription'] as String? ?? '',
    );
  }
}
