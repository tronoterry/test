import 'dart:convert';
import 'dart:io';

import 'package:archive/archive.dart';
import 'package:file_picker/file_picker.dart';
import 'package:path_provider/path_provider.dart';
import 'package:qnox_pdf_text/qnox_pdf_text.dart';

/// Thrown for a file the app can't read, with a message fit for the UI.
class FileReadException implements Exception {
  FileReadException(this.message);
  final String message;

  @override
  String toString() => message;
}

/// The text pulled out of a picked file. For PDFs with little or no
/// extractable text (scanned documents), [pdfBase64] carries the original
/// file so Claude can read it directly.
class ExtractedFile {
  const ExtractedFile({required this.text, this.pdfBase64});
  final String text;
  final String? pdfBase64;
}

/// Extracts plain text from PDF, DOCX, TXT and Markdown files on-device.
class FileTextService {
  FileTextService._();

  static final QnoxPdfText _pdf = QnoxPdfText();

  /// PDFs below this many characters of text are treated as scanned images.
  static const int _minUsefulPdfChars = 200;

  /// Matches the API's PDF request limit with headroom for the prompt.
  static const int _maxPdfBytes = 24 * 1024 * 1024;

  static const List<String> resumeExtensions = ['pdf', 'docx', 'txt', 'md'];
  static const List<String> jobExtensions = ['pdf', 'docx', 'txt', 'md'];

  /// Opens the system picker and extracts the chosen file, or returns null
  /// if the user cancelled. Returns the file name alongside the text.
  static Future<(String, ExtractedFile)?> pickAndExtract(
      List<String> extensions) async {
    final picked = await FilePicker.pickFile(
      type: FileType.custom,
      allowedExtensions: extensions,
    );
    if (picked == null) return null;
    final path = await _localPath(picked);
    return (picked.name, await extract(path));
  }

  /// The picker may hand back a content:// URI rather than a file path, so
  /// copy those into the cache folder first (the PDF reader needs a path).
  static Future<String> _localPath(PlatformFile picked) async {
    final direct = picked.path;
    if (direct != null && await File(direct).exists()) return direct;
    final bytes = await picked.readAsBytes();
    final dir = await getTemporaryDirectory();
    final safeName = picked.name.replaceAll(RegExp(r'[\\/:*?"<>|]'), '_');
    final file = File('${dir.path}/picked_$safeName');
    await file.writeAsBytes(bytes, flush: true);
    return file.path;
  }

  static Future<ExtractedFile> extract(String filePath) async {
    final file = File(filePath);
    if (!await file.exists()) {
      throw FileReadException('The selected file could not be opened.');
    }
    final extension = filePath.toLowerCase().split('.').last;
    switch (extension) {
      case 'pdf':
        return _extractPdf(file);
      case 'docx':
        return ExtractedFile(text: _clean(await _extractDocx(file)));
      case 'txt':
      case 'md':
        final bytes = await file.readAsBytes();
        return ExtractedFile(
            text: _clean(utf8.decode(bytes, allowMalformed: true)));
      case 'doc':
        throw FileReadException(
            'Old .doc files are not supported. Save it as .docx or PDF and try again.');
      default:
        throw FileReadException(
            'Unsupported file type ".$extension". Use a PDF, DOCX or TXT file.');
    }
  }

  static Future<ExtractedFile> _extractPdf(File file) async {
    String text = '';
    try {
      text = _clean(await _pdf.extractText(file.path));
    } catch (_) {
      // Fall through to sending the PDF itself.
    }
    if (text.length >= _minUsefulPdfChars) return ExtractedFile(text: text);

    final bytes = await file.readAsBytes();
    if (bytes.length > _maxPdfBytes) {
      throw FileReadException(
          'This PDF has no selectable text and is too large to send '
          '(max 24 MB). Try exporting it again as a text-based PDF.');
    }
    return ExtractedFile(text: text, pdfBase64: base64Encode(bytes));
  }

  static Future<String> _extractDocx(File file) async {
    final Archive archive;
    try {
      archive = ZipDecoder().decodeBytes(await file.readAsBytes());
    } catch (_) {
      throw FileReadException('This does not look like a valid .docx file.');
    }
    final document = archive.findFile('word/document.xml');
    if (document == null) {
      throw FileReadException('This does not look like a valid .docx file.');
    }
    return _plainTextFromDocumentXml(
        utf8.decode(document.content, allowMalformed: true));
  }

  /// Pulls visible text from Word's document.xml: paragraphs are `<w:p>`,
  /// runs of text are `<w:t>`, with tabs, breaks and table cells preserved.
  static String _plainTextFromDocumentXml(String xml) {
    final paragraph = RegExp(r'<w:p[ >].*?</w:p>|<w:p/>', dotAll: true);
    final run = RegExp(r'<w:t(?:\s[^>]*)?>(.*?)</w:t>', dotAll: true);
    final buffer = StringBuffer();
    for (final p in paragraph.allMatches(xml)) {
      final body = p
          .group(0)!
          .replaceAll(RegExp(r'<w:tab\s*/>'), '<w:t>\t</w:t>')
          .replaceAll(RegExp(r'<w:(?:br|cr)(?:\s[^>]*)?/>'), '<w:t>\n</w:t>');
      final isListItem = body.contains('<w:numPr');
      final line =
          run.allMatches(body).map((m) => _unescape(m.group(1) ?? '')).join();
      if (line.trim().isEmpty) {
        buffer.writeln();
      } else {
        buffer.writeln(isListItem ? '• ${line.trim()}' : line);
      }
    }
    return buffer.toString();
  }

  static String _unescape(String input) => input
      .replaceAll('&lt;', '<')
      .replaceAll('&gt;', '>')
      .replaceAll('&quot;', '"')
      .replaceAll('&apos;', "'")
      .replaceAllMapped(RegExp(r'&#(x?[0-9a-fA-F]+);'), (m) {
        final code = m.group(1)!;
        final value = code.startsWith('x')
            ? int.tryParse(code.substring(1), radix: 16)
            : int.tryParse(code);
        return value == null ? m.group(0)! : String.fromCharCode(value);
      })
      .replaceAll('&amp;', '&');

  /// Normalises whitespace: no trailing spaces, at most one blank line.
  static String _clean(String text) => text
      .replaceAll('\r\n', '\n')
      .replaceAll('\u00A0', ' ')
      .split('\n')
      .map((l) => l.trimRight())
      .join('\n')
      .replaceAll(RegExp(r'\n{3,}'), '\n\n')
      .trim();
}
