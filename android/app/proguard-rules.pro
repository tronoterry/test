# PdfBox-Android (used by qnox_pdf_text for on-device PDF text extraction).
# JPEG 2000 decoding is an optional dependency it doesn't ship.
-dontwarn com.gemalto.jp2.**
# PdfBox loads fonts, encodings and filters reflectively; keep it whole.
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
