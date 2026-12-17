# Lean Launcher for Samsung Tizen TVs (built for a 2020 75" Q80T)

A minimal home screen for Samsung Tizen TVs. It has no ads, no promoted rows and no "Samsung TV Plus" tiles.
It shows your favourite apps, then everything else you've installed, A–Z. The Samsung apps you never asked for
start out hidden. Apps you install from the Samsung store show up on their own, so **app installation keeps
working as normal**.

![layout](docs/screenshot.png)

## What it does

| | |
|---|---|
| **Favourites row** | Your apps, in your order. Netflix, YouTube, Prime Video, Disney+, Max, Plex, Jellyfin, Spotify and Apple TV are pinned on first run if installed. |
| **Apps row** | Every other launchable app, A–Z. New installs appear automatically. |
| **Hidden row** | Samsung extras (TV Plus, Health, Universal Guide, e-Manual, Gallery, Promotion, Art Store, PC on TV…) start here. Nothing is uninstalled, so you can bring any app back. If a firmware update reinstalls one of these apps, it's hidden again. |
| **Get apps** | Opens Samsung's app store, so you install apps the same way as before. |
| **Remote** | Arrows move · **OK** opens · **hold OK** for options (pin, reorder, hide, reset) · colour keys: 🔴 pin · 🟢 hide · 🟡/🔵 move left/right. **Back** never exits the launcher by accident. |

The code is plain HTML, CSS and JS with no frameworks: about 800 lines that load instantly on the TV's older
built-in browser engine.

## Be clear about what's possible on a Q80T

Samsung locks Tizen down harder than Android TV. Before you start:

* **The system home bar can't be replaced or deleted.** The **Home** button on the remote always opens Samsung's
  Smart Hub bar. The fix below is to make Lean Launcher the first thing you see at power-on, and to strip the
  Samsung bar down to almost nothing.
* **Preinstalled apps can't be uninstalled** without rooting the TV (see SamyGO below; not recommended on 2020
  models). Lean Launcher hides them instead.
* Sideloading needs **Developer Mode** and a free **Samsung certificate** tied to your TV. It's a one-time
  setup.

## Install (one-time, about 30 minutes)

### Option A: signed app via Tizen Studio (recommended, full features)

1. **Turn on Developer Mode on the TV.** Open *Apps* on the Smart Hub, press **1 2 3 4 5** on the remote
   (use the on-screen number pad), turn *Developer mode* **On**, and enter your PC's IP address. Restart the TV
   by holding the power button until it reboots.
2. **Install [Tizen Studio](https://developer.tizen.org/development/tizen-studio/download)** on your PC. In its
   Package Manager, add *Extension SDK → TV Extensions* and *Samsung Certificate Extension*.
3. **Create a certificate.** Open *Tools → Certificate Manager* and choose *+ → Samsung → TV*. Sign in with
   your Samsung account and add your TV's DUID (connect to the TV first in *Device Manager*). Name the
   profile `lean`.
4. **Build and install:**
   ```bash
   TV_IP=192.168.1.50 ./scripts/build-wgt.sh
   ```
   (Find the TV's IP in *Settings → General → Network → Network Status*.)
5. **Make it your home screen** (next section).

### Option B: as a TizenBrew module

[TizenBrew](https://github.com/reisxd/TizenBrew) is a community homebrew launcher. You install it once, then
add modules from GitHub or npm with no PC per app. This folder contains a `package.json` with
`"packageType": "app"`, so TizenBrew can load it. **Caveat:** TizenBrew app modules run as web pages, so
listing and launching *other* apps (`tizen.application.*`) may be restricted there. Option A gives the
launcher the privileges it needs (`application.info`, `application.launch`).

### Try it on a PC first

Open `index.html` in Chrome at 1920×1080. It runs with sample apps. Keyboard keys stand in for the remote:
arrows, Enter (hold for the menu), Esc for Back, and **R / H / , / .** for the red, green, yellow and blue
keys.

## Make it the first thing you see, and strip the bloat

These are TV settings on a Q80T (Tizen 5.5). The exact names vary a little with firmware.

**Boot into Lean Launcher**
* *Settings → General → Smart Features → **Autorun Smart Hub**: Off.* The ad-filled home bar stops popping up
  at power-on.
* *Settings → General → Smart Features → **Autorun Last App**: On.* The TV reopens the last app you used. Go
  back to Lean Launcher before you switch off and it becomes your boot screen.

**Shrink Samsung's home bar** (for when you press Home)
* On the Home bar, highlight each unwanted tile, press **Down**, then *Remove*. Keep just *Lean Launcher*,
  *Source* and *Settings*. Move Lean Launcher to the first slot.

**Turn off ads and tracking**
* *Settings → Support → Terms & Privacy*: turn off **Interest-Based Advertisements** and **Viewing Information
  Services**, and turn off the **Privacy Notice / marketing** options you didn't agree to.
* *Settings → General → Smart Features*: turn off **Run Channel/Content Recommendation** options and Samsung
  TV Plus autorun, if present.
* *Settings → Broadcasting → …*: on some regions, turn off **Samsung TV Plus** channels in the channel list.

**Try removing preinstalled apps (may not work)**
* With Developer Mode on, *Apps → Settings (gear)* sometimes lets you **Delete** apps that are normally
  greyed out. Samsung has blocked this in many firmware updates, so if it's greyed out, hide the app instead.

**Block ads at the network level (optional, strongest)**
* Point the TV's DNS at a **Pi-hole**, **AdGuard Home** or **NextDNS** profile with a Samsung Smart TV
  blocklist, such as [Perflyst/PiHoleBlocklist](https://github.com/Perflyst/PiHoleBlocklist)'s
  `SmartTV.txt`. This removes the banners inside Samsung's own UI that no launcher can touch. Leave the store
  and update domains unblocked so app installs keep working. If the Samsung store breaks, allowlist the
  blocked domain.

## Other projects reviewed, and what was borrowed

| Project | Platform | Idea taken |
|---|---|---|
| [TizenBrew](https://github.com/reisxd/TizenBrew) | Tizen 3+ (2017–2023) | One sideload, then modules from GitHub or npm. Packaged here as a module (`package.json`). Its docs note Tizen 8 (2024+) needs a rebuild, so a 2020 Q80T is fine. |
| [Projectivy Launcher](https://play.google.com/store/apps/details?id=com.spocky.projengmenu) | Android TV / Google TV | The current gold standard for ad-free launchers. Ideas taken: favourites first, hide any app, "autostart on boot" behaviour. |
| [FLauncher](https://gitlab.com/flauncher/flauncher) | Android TV (open source) | Its rows-of-tiles layout, with no recommendations and no network calls. |
| [jellyfin-tizen](https://github.com/jellyfin/jellyfin-tizen) | Tizen | The proven build-and-sign-with-Tizen-CLI process the build script follows. |
| [samsungtvws](https://github.com/xchwarze/samsung-tv-ws-api) | Python, LAN | `scripts/tv_apps.py` lists every app and its ID from your PC, handy for deciding what to hide. |
| [PiHoleBlocklist (SmartTV)](https://github.com/Perflyst/PiHoleBlocklist) | DNS | Network-level ad blocking for what a launcher can't reach. |
| [SamyGO](https://forum.samygo.tv/) | Rooted Samsung TVs | **Not used.** Rooting gives real uninstall, but support for 2020+ models is limited and it risks bricking a 75" TV. |

## Recommended way forward

1. **Now:** Install Lean Launcher (Option A) and apply the settings above. Most of the bloat disappears from
   day-to-day use, and the Samsung store still works for installs.
2. **Add DNS blocking** (Pi-hole or NextDNS) to remove the ads inside Samsung's own UI.
3. **If you want zero Samsung UI at all:** plug in a Google TV Streamer, Chromecast with Google TV or Nvidia
   Shield. Set it as the TV's input at power-on and run Projectivy Launcher on it. Use the Q80T purely as a
   panel, with *Anynet+ (HDMI-CEC)* on so one remote still works. This is the only route that fully replaces
   the system UI without rooting.

## Files

```
index.html, css/, js/     the launcher (js/platform.js wraps Tizen APIs and the desktop test mode)
config.xml                Tizen app manifest and privileges
package.json              TizenBrew module manifest
scripts/build-wgt.sh      build, sign and install with the Tizen Studio CLI
scripts/tv_apps.py        list or launch apps on the TV over the LAN
```

To change which apps start hidden or pinned, edit `DEFAULT_HIDDEN` and `DEFAULT_PINNED` at the top of
`js/app.js`. *Hold OK → Reset layout* re-applies them.
