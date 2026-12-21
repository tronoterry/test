# LetterCraft — cover letter generator (Android)

A Flutter Android app that writes tailored, professional cover letters with
Claude, using your resume and a job description. Everything except the API
call stays on your phone.

## Features

- **Resume once, reuse forever** — upload a PDF, DOCX or TXT (or paste text).
  It's saved on-device for every future letter. Scanned PDFs with no
  selectable text are sent to Claude as the original PDF, which it reads directly.
- **Job details** — paste the ad, paste from clipboard in one tap, or attach a
  PDF/DOCX/TXT. Optional job title, company, hiring manager and "things to
  emphasise" notes.
- **Style controls** — tone (Professional, Warm, Enthusiastic, Direct,
  Executive), length (Short / Standard / Detailed), writing quality
  (Fast / Balanced / Best) and spelling (Australian, British, US, …).
- **Live writing** — the letter streams in as Claude writes it; stop any time.
- **Edit and refine** — edit by hand, or ask Claude for changes: one-tap
  "Shorter", "More formal", "Stronger opening", "Show results", "Fix flow",
  or your own instruction. Hand edits are kept. Undo the last change.
- **Export** — share a formatted PDF (Classic serif or Modern sans letterhead
  built from your details) or plain text to email, Drive, Files, print, etc.
- **Letters library** — every letter is saved automatically; search, reopen,
  refine, re-export, swipe to delete (with undo).
- **Settings** — API key (verified with Anthropic before saving, stored in
  Android Keystore-backed storage), model picker (Claude Opus 5.5 default,
  Sonnet 5.5, Haiku 5.5 or any model ID), your contact details, defaults,
  light/dark/system theme.

## Getting the APK

Every push to this branch runs `.github/workflows/build-apk.yml`, which
analyses, tests, builds a release APK and publishes it as a GitHub Release
named **"LetterCraft build N"** (and as an Actions artifact). On your phone,
open the release, download `LetterCraft.apk` and tap it to install (allow
"Install unknown apps" for your browser or file manager when asked).

### Signing (so updates install over each other)

By default the workflow signs with a debug key cached between runs. For a
permanent key, create one and add four repository secrets:

```bash
keytool -genkeypair -v -keystore lettercraft.jks -alias lettercraft \
  -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 lettercraft.jks   # -> CL_KEYSTORE_BASE64
```

Secrets: `CL_KEYSTORE_BASE64`, `CL_KEYSTORE_PASSWORD`, `CL_KEY_ALIAS`,
`CL_KEY_PASSWORD`. Locally you can use `android/key.properties`
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`; git-ignored).

### Building locally

Requires Flutter 3.50+ and the Android SDK.

```bash
flutter pub get
flutter test
flutter build apk --release
# -> build/app/outputs/flutter-apk/app-release.apk
```

## API key

Create a key at <https://console.anthropic.com> → API keys, then in the app
open **Settings → Anthropic API key → Add key**. Usage is billed to your
Anthropic account. The key is only ever sent to `api.anthropic.com`.

## Project layout

```
lib/
  main.dart                     app start-up + theme mode
  theme/app_theme.dart          design tokens (navy brand, Material 3)
  models/                       letter options, saved letters, profile
  services/
    anthropic_client.dart       Messages API over HTTP + SSE streaming
    prompt_builder.dart         system prompt + request content
    file_text_service.dart      PDF / DOCX / TXT -> text
    export_service.dart         PDF + text export via share sheet
    settings_store.dart         API key (secure), preferences
    document_store.dart         saved resume + letter history (JSON)
  screens/                      Write, Letters, Settings, Result
  widgets/common.dart           shared UI pieces
assets/fonts/                   Liberation Sans/Serif (SIL OFL) for PDFs
scripts/generate_icons.py       regenerates launcher icons (Pillow)
```
