import 'dart:convert';
import 'dart:io';

import 'package:archive/archive.dart';
import 'package:cover_letter_app/services/file_text_service.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  late Directory dir;
  setUp(() => dir = Directory.systemTemp.createTempSync('lc_test'));
  tearDown(() => dir.deleteSync(recursive: true));

  test('extracts paragraphs, list items and entities from a docx', () async {
    const xml = '<?xml version="1.0"?><w:document><w:body>'
        '<w:p><w:r><w:t>Jane Doe</w:t></w:r></w:p>'
        '<w:p><w:pPr><w:numPr/></w:pPr><w:r><w:t xml:space="preserve">Led </w:t></w:r><w:r><w:t>R&amp;D</w:t></w:r></w:p>'
        '<w:p><w:r><w:t>Line</w:t><w:br/><w:t>two</w:t></w:r></w:p>'
        '</w:body></w:document>';
    final archive = Archive()
      ..addFile(ArchiveFile.bytes('word/document.xml', utf8.encode(xml)));
    final file = File('${dir.path}/cv.docx')
      ..writeAsBytesSync(ZipEncoder().encode(archive));

    final result = await FileTextService.extract(file.path);
    expect(result.text, 'Jane Doe\n• Led R&D\nLine\ntwo');
    expect(result.pdfBase64, isNull);
  });

  test('reads txt and rejects .doc', () async {
    final txt = File('${dir.path}/job.txt')..writeAsStringSync('Hello\r\n\r\n\r\n\r\nWorld  ');
    expect((await FileTextService.extract(txt.path)).text, 'Hello\n\nWorld');

    final doc = File('${dir.path}/old.doc')..writeAsStringSync('x');
    expect(() => FileTextService.extract(doc.path),
        throwsA(isA<FileReadException>()));
  });
}
