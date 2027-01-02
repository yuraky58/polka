[Русский](PRIVACY.md) | **English**

# Privacy

Polka collects no statistics, shows no ads and has no server of its own. The developer receives nothing about you.

## What the app connects to

| Where | When | What is sent |
|---|---|---|
| Your NAS | always | user name, password, your files and requests to DSM |
| Your Proxmox VE and any other NAS or Linux server | only if you added them | the user name and the password, key or token, and your commands. Over https or SSH only, after you confirmed the certificate or the key of the server |
| `global.quickconnect.to` and Synology servers | only if you sign in through QuickConnect | your QuickConnect ID, and the traffic itself when it goes through the relay |
| Your qBittorrent | only if you connected it | its user name, password and your commands |
| Your Sonarr, Radarr, Lidarr, Seerr and TorrServer | only if you connected them | the API key or the login and password, and your commands |
| `image.tmdb.org`, `imagetmdb.com`, `artworks.thetvdb.com`, `assets.fanart.tv`, `images.lidarr.audio`, `imagecache.lidarr.audio` | only if the service itself did not give the cover | the address of the picture. There is no key and nothing about you in the request |
| `github.com`, `api.github.com`, `raw.githubusercontent.com` | when you open the loader section (Arc, Arx, RR), and when checking for its updates is on | an ordinary page request, with no data about the NAS |
| `api.github.com` | once a day, only if you agreed to hear about new versions of Polka, and when you tap Check | an ordinary request for the latest version, with no data about you or the NAS |
| `raw.githubusercontent.com` | at most twice a day, only if you turned on “Keep the list updated” or “Tell me about important ones” | an ordinary request for the list, with no data about you or the NAS |
| Your home address on the internet | only when you tap Check in “The view from outside” | a request for the first page through mobile data, without a login or password |
| `tile.openstreetmap.org` | only if you agreed to the detailed map | the numbers of the map tiles you look at |

Like any website, these addresses can see your IP.

## What is stored on the phone

- The numbers of cameras you asked not to report motion for. Camera pictures are not kept on the phone until you tap Snapshot or Download yourself.
- The NAS address, the user name and, if you chose Remember, the password. The password is encrypted with a key from the Android Keystore, and so are the qBittorrent password and the keys and passwords of media services. Covers are kept in the thumbnail cache.
- The SSH key, if you created one. Its private part stays in the Android Keystore and never leaves the phone, only the public part is written to the NAS. When you sign out of the NAS, the key is deleted from the phone.
- A cache of thumbnails, lists and notes, and the folders marked as available offline.
- The last 200 notifications about the NAS, including the addresses of sign-ins. You can clear them on the Notifications page.
- Names of administrators, users, tasks and packages of the NAS and fingerprints of SSH keys, which “What has changed” compares with, and the result of the last “view from outside”.
- The load history of the NAS processor, network and disks.

This data does not get into Android backups. It is erased when you uninstall the app.

## Permissions

Photos and videos are needed for backup and the timeline, contacts for copying them to the NAS, notifications for transfer progress. Each one is requested when you turn on the feature, and everything else works without it. Changing the network is needed by “The view from outside”, to use mobile data while Wi-Fi is on. Polka does not change the phone's settings.

## Without encryption

Over an `http://` address the password and files are sent as plain text. The app warns about this before you sign in.

## Diagnostics report

It is made only when you tap the button and is never sent anywhere by itself. It has no file names, addresses or serial numbers.
