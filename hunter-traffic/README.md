# Hunter Traffic Cams (Android)

Live traffic app for the **Hunter region of NSW** (Newcastle, Lake Macquarie, Maitland, Cessnock/Hunter Valley, Port Stephens, Singleton). Uses the public **Live Traffic NSW** camera and hazard feeds from Transport for NSW. No API key needed.

## Features
- **Cameras**: all 17 Live Traffic NSW cameras in the Hunter, including the Hunter Expressway, M1 Pacific Motorway, New England Hwy at Hexham and Singleton, Pacific Hwy at Tomago, Nelson Bay Rd, Griffiths Rd and Newcastle Link Rd. Images refresh every 60 s, and you can filter by area or by your favourites (★).
- **Camera detail**: full-screen view with a 30 s auto-refresh (Live Traffic cameras are still images that update about once a minute, not video), pinch to zoom, a manual refresh button, and *Maps* / *Open in browser* / *Live Traffic NSW* fallbacks.
- **Map**: an OpenStreetMap view (no Google key needed) showing camera markers (tap to open) and coloured alert markers.
- **Alerts**: current Hunter incidents, roadworks, floods, fires and major events, refreshed every 2 minutes while the app is open. Tap a card to see the full details.
- The camera list is downloaded live, and a bundled copy is used if the download fails.

## Data sources
| Data | URL |
|---|---|
| Camera list | `https://www.livetraffic.com/datajson/all-feeds-web.json` (`eventType == liveCams`, filtered to the Hunter bounding box) |
| Camera images | `https://webcams.transport.nsw.gov.au/livetraffic-webcams/cameras/*.jpeg` (loaded through the system WebView, because the server only returns the JPEG to real browsers) |
| Alerts | `https://www.livetraffic.com/traffic/hazards/{incident,roadwork,flood,fire,majorevent}.json` (road `region == "Hunter"` or inside the bounding box) |

Data © Transport for NSW. This is an unofficial app with no affiliation to TfNSW.

## Build
Stack: AGP 8.7.3 · Kotlin 2.0.21 · Gradle 8.14.3 · Compose BOM 2024.12.01 · compileSdk/targetSdk 35 · minSdk 26.

```bash
cd hunter-traffic
echo "sdk.dir=$ANDROID_HOME" > local.properties   # if not already set
./gradlew assembleRelease
# -> app/build/outputs/apk/release/app-release.apk  (signed with the release key if present, see Signing)
```

## Signing
Release APKs are signed with one fixed key, so new versions install as updates. The key is **not** in git.
- **GitHub Actions:** reads it from the repository secrets `HT_KEYSTORE_BASE64`, `HT_KEYSTORE_PASSWORD`, `HT_KEY_ALIAS` and `HT_KEY_PASSWORD`. Without them, the workflow builds a debug-signed APK and skips publishing a release.
- **Local builds:** put `hunter-traffic.jks` and `keystore.properties` in `hunter-traffic/signing/` (git-ignored).

Release certificate SHA-256: `1f0737508afcee462aae5673b7d830b9868452c7a4e88e525fd348badf659a6b`
