<p align="center"><b>English</b> &nbsp;|&nbsp; <a href="README.ru.md">Русский</a></p>

<img src="docs/en/film.webp" alt="A short film: files, photos, copying, containers and waking the NAS in Polka" width="100%">

<h1 align="center">Polka</h1>

<p align="center"><b>One app instead of several from Synology.</b> 1.7 MB, no ads, no tracking, open source.<br>
Polka has no server of its own, and the developer receives nothing about you.</p>

<p align="center">Files, photos, notes and NAS management for Synology and XPEnology.<br>
Also Proxmox VE, and files, containers and disks on any other NAS over SSH.<br>
Android 10 or newer, no Google services needed. Available in English and Russian.</p>

<p align="center"><a href="../../releases/latest"><b>Download APK</b></a> &nbsp;|&nbsp; <a href="PRIVACY.en.md">Privacy</a> &nbsp;|&nbsp; <a href="../../issues">Report a problem</a></p>

> Unofficial app, not affiliated with Synology Inc. The data in the film and the pictures is made up.

> **Do you use the Arx loader?** In versions 8.5–8.8 the ARC section mistook it for Arc and suggested the wrong image. Do not follow that advice, update to 8.8.1 or newer.

## Files

Videos, music, photos and PDFs open next to the list, without downloading. A full film continues from the same place in the player of your choice: the built-in one, VLC, mpv or MX Player. There are archives, the recycle bin, share links, editing files with saving back to the NAS, offline folders and sync.

<img src="docs/en/2-files.jpg" alt="File list with a video preview next to it" width="100%">

## Photos

Pictures go to the NAS right after you take them. Timeline, albums, people, memories, a map and a duplicate finder. The photos can live in Synology Photos, in Immich (version 2 or later) or in both, and the automatic upload can go to either.

<img src="docs/en/3-photos.jpg" alt="Photo timeline and a map of trips" width="100%">

## Any screen

Phone, tablet, foldable, landscape. A wide screen has the list on the left and the preview on the right. Drag the buttons of the bottom bar and the NAS tab wherever you like: press and hold any of them.

<img src="docs/en/4-screens.jpg" alt="Phone, foldable and a phone in landscape" width="100%">

## Widgets

From 1×1 to large: space, disks, backups and upload progress. The bigger the widget, the more it shows.

<img src="docs/en/5-widgets.jpg" alt="Widgets of different sizes" width="100%">

## Themes

Five themes, each light and dark.

<img src="docs/en/6-themes.jpg" alt="Themes" width="100%">

## NAS management

Disks, virtual machines, processes, backups, an SSH terminal (password or key) with your own commands, and DSM settings without a browser. Package Center: update, install and remove. Task Scheduler: create, edit and run scripts. Downloads through Download Station or qBittorrent, whichever you use.

The settings of Polka itself (look, bar, favourites, service addresses) can be saved to a file without passwords or keys and restored on another phone.

<img src="docs/en/7-control.jpg" alt="Disks, containers and backups" width="100%">

## Containers

Containers of one compose file are one card, whoever made them: Container Manager, Dockhand, Portainer or Dockge. Inside are start, stop and restart in the right order and one log for all. A new container from a search, an image name, a `docker run` command or a compose file. Settings: ports, folders, memory, variables and the compose file. A new image can be downloaded now and the container recreated later, when nobody is using it. Uptime, load, a console inside without SSH, a log you can copy and share. Every stage of the work is shown, on the live chip of the phone too when Polka is minimised.

<img src="docs/en/11-containers.jpg" alt="List of containers, a container page, the choice of update and its progress" width="100%">

## Security check

40 checks at once: accounts, access from outside, services, updates, containers, backups and sign-ins. The ring shows how much is fine, the list below tells what to fix and how. The check only reads the settings, the result stays on the phone. Port forwarding set on the router itself cannot be seen this way, so there is “The view from outside”: the phone knocks at your home address through mobile data. Most findings can be fixed right in Polka, up to closing the ports that DSM has opened on the router and choosing who may use the reverse proxy.

“What has changed” shows new administrators, tasks, SSH keys and protection turned off since last time. “Known threats” compares the versions of DSM and packages with Synology's advisories. The list of threats lives in this repository and, if you agree, is refreshed without a new version of Polka. Polka can then also tell you that an important fix is out for your DSM or a package.

Separately you can look for traces of the C3RB3R ransomware, which has been encrypting files on NAS since October 2026: open holes in DSM, break-in attempts, `.L0CK3D` files and foreign programs in the system.

<img src="docs/en/13-security.jpg" alt="The ring with the result of the check and advice on one of the findings" width="100%">

## Proxmox VE

A system of its own in the list, next to your NAS. Nodes, load, storages, disks and backups with warnings about what went wrong. Create containers and virtual machines: the template is downloaded by itself, an ISO image by link. Start and stop, snapshots, backup and restore, cores, memory, network and disk, the console of a container and the screen of a machine. Sign in with a password or an API token, only over https.

## Any other NAS

TrueNAS, Unraid, OpenMediaVault, TerraMaster or plain Linux: sign in over SSH, nothing to install on the server. Files with previews, the recycle bin and archives, containers, disks and the terminal. This part is new and has hardly been tried on real systems yet, so please tell how it works on yours. What exists only in DSM (Photos, Package Center, the security check) is not there.

## The loader on XPEnology

Arc and RR: version, model, updates, add-ons. For RR its settings are changed through RR Manager.

## Immich and media services

Photos and Immich are switched at the top of the Photos section: timeline, people, albums, search, map, bin and backup from the phone. Sign in with a password, or with an API key if your server uses Google or another service.

Sonarr, Radarr, Lidarr, Seerr and TorrServer in one section. Polka finds their containers on the NAS by itself, and an address with any port can be entered by hand. Library, search and adding, choosing a release, queue, calendar, missing items, history, manual import, indexers, download clients and quality profiles. Seerr has the catalog and requests, TorrServer has torrent playback and its settings. The services search and download by your own rules, Polka only controls them.

<img src="docs/en/12-media.jpg" alt="Immich timeline, media services, a Radarr library and the calendar of Sonarr" width="100%">

## Cameras

The card appears by itself if Surveillance Station runs on the NAS. Live view, snapshots, recordings by day, camera control and motion notifications. You can change the order of cameras, and those that do not work move to the bottom by themselves. Timeline: drag along the day, and the recording plays from the chosen moment. Live quality can be changed on the go, and the size, frame rate and speed are shown under the picture. Over https, sound and video are encrypted away from home too. Polka does not learn about motion instantly, it checks every 15 minutes or every minute.

<img src="docs/en/10-cameras.jpg" alt="Live view of a camera, the recordings timeline and the list of cameras" width="100%">

## Arc, Arx and RR loaders

Polka finds out by itself which loader the NAS runs, Arc or Arx, and keeps them apart: each has its own version, updates and supported DSM builds. With the ARC Control package it can also update and rebuild the loader, manage add-ons, settings snapshots and fans, and show system health.

RR: its version, what is new, the DSM builds for your model, and a warning when a new DSM does not suit the processor. With the RR Manager package also updates, add-ons and drivers.

<img src="docs/en/8-arc.jpg" alt="Arc and Arx loaders, add-ons and fans" width="100%">

## Several NAS

All your NAS in one list, the lights show which ones are online. At home the connection is direct, away from home it goes through your domain, and if that does not answer, through QuickConnect. All three addresses are set in one place.

<img src="docs/en/9-login.jpg" alt="NAS list and the sign-in form" width="100%">

## Installation

Download the APK from [Releases](../../releases/latest) and open it on the phone. You need a recent Android System WebView, about version 111 or newer. The app follows the phone language, and you can change it with the globe button on the sign-in screen or in Settings. Polka can tell you about new versions if you allow it: Settings, the line with the version number at the bottom.

<details>
<summary>Verify the signature</summary>

SHA-256 fingerprint of the official build’s signing certificate:

```
EB:10:03:19:7C:2D:7A:FD:65:4C:EF:E5:78:D1:3C:52:52:67:BA:EF:28:09:A0:A6:21:C3:F3:A8:D5:B3:D6:D4
```

To check: `apksigner verify --print-certs Polka-8.42.5.apk`

</details>

## Good to know beforehand

- Tested by a few people on their own NAS and phones, so not every model and DSM version has been seen.
- Media services were tested on simulations built from their official API descriptions, not on live servers yet. Feedback is very welcome.
- Cameras: video and sound were tested on a real H.265 camera. Camera control and motion notifications were tested only on a simulation so far. Feedback is very welcome.
- Management through ARC Control was not fully tested on a live system. Update the loader at your own risk and take a settings snapshot first.
- Photos and the system part of DSM have no official description of their requests. Something may stop working after a major DSM update.
- The English translation is new. If a phrase sounds odd, please open an issue.

If something breaks, open an issue and attach the report: Settings, Diagnostics, Copy report. It has no file names, addresses or serial numbers. The report itself is partly in Russian, that is fine.

What data goes where: [PRIVACY.en.md](PRIVACY.en.md).

<details>
<summary>Building from source and how it works</summary>

### Building

Android Studio is not needed. The list of Ubuntu 24.04 packages is at the top of `build.sh`.

```
./build.sh
```

Without your own key the build is signed with a temporary one and will not install over the official one. Set your own key with the `POLKA_KEY` and `POLKA_KEY_PASS` variables.

### How it works

- `src/` the native part in Java: network, file picking, the transfer queue, password storage
- `assets/` the interface in HTML, CSS and JS inside a WebView, it never goes to the network itself
- `assets/lang/` dictionaries of other languages, the rules are in `docs/LANGUAGES.md` (in Russian)
- `stubs/` stubs of newer Android calls for the build
- `.github/workflows/threats.yml` looks once a day for new holes in Synology's advisories, the CVE list and the CISA catalogue, and opens an issue with a draft entry. The list itself is changed by people
- `.github/workflows/check.yml` build and tests for every change, without the signing key
- `test/` tests against a simulated DSM: `python3 test/run_net.py`, then `sh test/all.sh`. The first one starts a local sshd and a temporary user, so run it in a disposable environment

</details>

## Thanks

For testing, reports and ideas: malahov, marunevich87 and AdvocateKH from Telegram, [sergeapollonov](https://github.com/sergeapollonov) on GitHub.

## License

Polka is free software under the [GPL 3.0](LICENSE). You may use, change and distribute it, also for money, but a changed version that you distribute has to stay under the same license, with its source code. There is no warranty. Versions up to 8.27 were released under MIT and stay under it, see [NOTICE](NOTICE.md).

Third-party parts: xterm.js (MIT), qrcode-generator (MIT), Highlight.js (BSD-3), JSch in the mwiede build (BSD), the Onest, Manrope, Montserrat, Golos Text and JetBrains Mono fonts (SIL OFL). Their license texts are in `assets/`. Country outlines come from Natural Earth, public domain. Detailed map: data by OpenStreetMap contributors.

Synology, DSM and QuickConnect belong to Synology Inc., other names belong to their owners.
