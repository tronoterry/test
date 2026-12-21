import 'dart:io';

import 'package:flutter/services.dart';
import 'package:intl/intl.dart';
import 'package:path_provider/path_provider.dart';
import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;
import 'package:share_plus/share_plus.dart';

import '../models/user_profile.dart';

/// Visual style of the exported PDF.
enum PdfStyle {
  classic('Classic', 'Serif type, centred letterhead'),
  modern('Modern', 'Clean sans-serif with an accent rule');

  const PdfStyle(this.label, this.description);
  final String label;
  final String description;
}

/// Creates formatted PDF / text files of a letter and hands them to the
/// Android share sheet (email, Drive, Files, print, etc.).
class ExportService {
  ExportService._();

  static Future<pw.ThemeData> _theme(PdfStyle style) async {
    final family = style == PdfStyle.classic ? 'Serif' : 'Sans';
    final regular = await rootBundle.load('assets/fonts/Liberation$family-Regular.ttf');
    final bold = await rootBundle.load('assets/fonts/Liberation$family-Bold.ttf');
    return pw.ThemeData.withFont(
      base: pw.Font.ttf(regular),
      bold: pw.Font.ttf(bold),
    );
  }

  static Future<Uint8List> buildPdf({
    required String body,
    required UserProfile profile,
    String company = '',
    String role = '',
    PdfStyle style = PdfStyle.classic,
  }) async {
    final theme = await _theme(style);
    const navy = PdfColor.fromInt(0xFF1F3A68);
    final isClassic = style == PdfStyle.classic;
    final date = DateFormat('d MMMM y').format(DateTime.now());
    final paragraphs = body
        .trim()
        .split(RegExp(r'\n\s*\n'))
        .map((p) => p.trim())
        .where((p) => p.isNotEmpty)
        .toList();

    final doc = pw.Document(
      title: role.isNotEmpty ? 'Cover letter - $role' : 'Cover letter',
      author: profile.fullName,
      creator: 'LetterCraft',
    );

    pw.Widget letterhead() {
      if (profile.isEmpty) return pw.SizedBox();
      final align =
          isClassic ? pw.CrossAxisAlignment.center : pw.CrossAxisAlignment.start;
      return pw.Column(
        crossAxisAlignment: align,
        children: [
          if (profile.fullName.isNotEmpty)
            pw.Text(
              isClassic ? profile.fullName.toUpperCase() : profile.fullName,
              style: pw.TextStyle(
                fontSize: isClassic ? 20 : 24,
                fontWeight: pw.FontWeight.bold,
                letterSpacing: isClassic ? 2 : 0,
                color: isClassic ? PdfColors.black : navy,
              ),
            ),
          if (profile.contactLine.isNotEmpty) ...[
            pw.SizedBox(height: 4),
            pw.Text(profile.contactLine,
                style: const pw.TextStyle(fontSize: 9.5, color: PdfColors.grey700)),
          ],
          pw.SizedBox(height: 10),
          pw.Container(
            height: isClassic ? 0.8 : 2.5,
            width: isClassic ? double.infinity : 56,
            color: isClassic ? PdfColors.grey600 : navy,
          ),
          pw.SizedBox(height: 22),
        ],
      );
    }

    doc.addPage(
      pw.MultiPage(
        theme: theme,
        pageFormat: PdfPageFormat.a4.copyWith(
          marginLeft: 64,
          marginRight: 64,
          marginTop: 56,
          marginBottom: 56,
        ),
        build: (context) => [
          letterhead(),
          pw.Text(date, style: const pw.TextStyle(fontSize: 11)),
          pw.SizedBox(height: 14),
          if (company.isNotEmpty || role.isNotEmpty) ...[
            if (company.isNotEmpty)
              pw.Text(company, style: const pw.TextStyle(fontSize: 11)),
            if (role.isNotEmpty)
              pw.Text('Re: $role',
                  style: pw.TextStyle(fontSize: 11, fontWeight: pw.FontWeight.bold)),
            pw.SizedBox(height: 18),
          ],
          for (final p in paragraphs)
            pw.Padding(
              padding: const pw.EdgeInsets.only(bottom: 11),
              child: pw.Text(
                p,
                style: const pw.TextStyle(fontSize: 11, lineSpacing: 3.2),
                textAlign: pw.TextAlign.left,
              ),
            ),
        ],
      ),
    );
    return doc.save();
  }

  static String fileStem(String company, String role) {
    final parts = ['Cover Letter', if (company.isNotEmpty) company, if (role.isNotEmpty) role];
    return parts
        .join(' - ')
        .replaceAll(RegExp(r'[\\/:*?"<>|]'), '')
        .replaceAll(RegExp(r'\s+'), ' ')
        .trim();
  }

  static Future<File> _writeTemp(String name, List<int> bytes) async {
    final dir = await getTemporaryDirectory();
    final file = File('${dir.path}/$name');
    await file.writeAsBytes(bytes, flush: true);
    return file;
  }

  static Future<void> sharePdf({
    required String body,
    required UserProfile profile,
    String company = '',
    String role = '',
    PdfStyle style = PdfStyle.classic,
  }) async {
    final bytes = await buildPdf(
        body: body, profile: profile, company: company, role: role, style: style);
    final file = await _writeTemp('${fileStem(company, role)}.pdf', bytes);
    await SharePlus.instance.share(ShareParams(
      files: [XFile(file.path, mimeType: 'application/pdf')],
      subject: fileStem(company, role),
    ));
  }

  static Future<void> shareText({
    required String body,
    String company = '',
    String role = '',
  }) async {
    await SharePlus.instance.share(ShareParams(
      text: body,
      subject: fileStem(company, role),
    ));
  }
}
