# LiQuiD: guide for AI agents

LiQuiD is an ad-free home screen for Amazon Fire TV (Fire OS 7 or newer) and Android TV boxes (Android 9 or newer; tested on a Mi Box S). On Android TV install.sh switches off Google's home screen (com.google.android.tvlauncher; Android always prefers it over a chosen home app) and --uninstall re-enables it; the helper also watches it as a fallback; the HDR button is Fire TV only.

## Installing it for a user

1. Ask for the TV's IP address if you do not have it. Ask the user to turn on ADB debugging:
   Settings > My Fire TV > About > press OK on the TV's name seven times, then Developer options > ADB debugging.
2. Download `install.sh` from this repository, read it, then run it on a computer in the same network:

   ```bash
   curl -fsSLO https://raw.githubusercontent.com/Tariq-Anjum/LiQuiD/main/install.sh
   bash install.sh <TV-IP>
   ```

3. Tell the user to tick "Always allow" and choose OK when the TV asks. The script waits about a minute.
   It also installs Projectivy Icon Pack (skip: `--no-icons`). Ask the user whether they want LocalSend, then add
   `--localsend` or `--no-localsend` before the address; without either, the script asks on the terminal.
4. Success is the line starting with `Done.` Then ask the user to press Home and say what they see.

Remove: `bash install.sh --uninstall <TV-IP>`. It puts the earlier accessibility helpers back.

What the script changes on the TV: it installs the app `local.foyer`, sets `enabled_accessibility_services` and
`accessibility_enabled`, and allows LiQuiD to install its own updates (app-op `REQUEST_INSTALL_PACKAGES`; the TV still asks each time). Other helpers stay on, except Projectivy's, which would fight for the Home button.

Do not change anything else on the TV, do not disable Amazon's launcher, and do not scan the network for the TV.
If the script stops, show the user its message. "did not start its Home button helper" means the app works but
this Fire TV blocked the Home button part.

## Changing the code

- `bash build.sh` runs all tests and builds `dist/LiQuiD.apk`. Needs JAVA_HOME and ANDROID_HOME.
- No libraries, no background work, no new permissions without a clear reason. Minimum is Android 9 (API 28).
- Keep the app id `local.foyer`. Never commit a keystore.
- `Walk` must never press Amazon's Confirm: the user decides if the new picture is good.
- Add-ons (`Update.AddOn`, `add_on` in install.sh) come from their makers' GitHub releases, verified by the release
  asset's `digest`; never ship their APKs in this repo (the icon pack has no licence).
- Self-update: the app checks `releases/latest` once per start, and offers only a release whose `LiQuiD.apk` matches
  `SHA256SUMS` and has a higher versionCode. Each release needs both files and a `vX.Y` tag. If `res/xml/guard.xml`
  changes, Fire OS keeps the helper's old abilities after an update: say in the release notes to update from the computer.
