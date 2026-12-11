<div align="center">

<img src="docs/images/logo.svg" alt="LiQuiD" width="560">

### A calm, beautiful home screen for Fire TV and Android TV. Because it flows.

![Free](https://img.shields.io/badge/price-free-06B6D4?style=for-the-badge)
![No ads](https://img.shields.io/badge/ads-none-6366F1?style=for-the-badge)
![Fire OS 7](https://img.shields.io/badge/Fire%20OS-7-D946EF?style=for-the-badge)
![MIT License](https://img.shields.io/badge/license-MIT-FB7185?style=for-the-badge)

[**⬇️ Download the app**](https://github.com/Tariq-Anjum/LiQuiD/releases/latest/download/LiQuiD.apk) · [**🚀 Install**](#-install) · [**🤖 Let an AI do it**](#-let-an-ai-agent-do-it)

<img src="docs/images/home.jpg" alt="LiQuiD home screen: the time, quick buttons and a glass bar with six favourite apps" width="860">

</div>

## 💧 What is this?

LiQuiD is a home screen (a "launcher") for Amazon Fire TV and Android TV boxes. Press **Home** and you see the time, a nice picture and **your** apps. No ads, no rows of things to buy, no account.

## 👋 Who is it for?

For anyone who wants their TV to open their apps and stay out of the way.

## ✨ What can it do?

| | |
| --- | --- |
| 🏠 **Your Home button** | Home opens LiQuiD instead of Amazon's or Google's screen. |
| ⭐ **Six favourites** | Your best apps in one glass bar. Move, rename or hide any app. |
| 🌈 **HDR in one press** | Switches between automatic HDR and always HDR. You only press Confirm. |
| 🖼️ **Changing wallpapers** | Nature, space and cities in 4K quality, or two built-in looks. |
| 📱 **My photo, My video** | A slideshow of the photos on your TV (Download, Pictures, camera), or its videos (Download, Movies, camera). Send them from your phone with LocalSend, for example from Google Photos. |
| 🧸 **Kids wallpapers** | Bright cartoon scenes drawn by LiQuiD itself, including the planets with their names. Nothing comes from the internet. |
| 🎬 **Moving wallpapers** | Apple TV's slow aerial videos, or your own videos. Silent, and only while the home screen shows. |
| 💎 **Glass icons** | App icons sit on clear glass. Install a free icon pack (made for Projectivy, Nova and others) and LiQuiD uses its logos; for other apps it cuts a see-through logo from the app's own banner. Hold OK on an app and choose **Change icon** to pick any logo from any installed pack, or your own picture. |
| 🎨 **Looks** | Frosted, see-through clear glass, OLED black, or tinted with the wallpaper's own colour. Automatic picks frosted over pictures and clear over video. The thin border around the chosen app can be white, the app's colour or the wallpaper's. |
| ⛅ **Weather** | Today's weather under the clock. You type your city once; no account. |
| 🧩 **Add-ons** | The install line also brings the free [Projectivy Icon Pack](https://github.com/SicMundus86/ProjectivyIconPack) for matching logos, and offers [LocalSend](https://localsend.org) for sending photos and videos from your phone. Both come straight from their makers' GitHub pages and are checked first. Later: **More → Add-ons**. |
| 🙈 **Tidy from the start** | On a new TV, helper apps (Amazon's Appstore, Silk, Files, Downloads, screen saver, Google's Play Store and similar) start hidden. Bring any back with **More → Hidden apps**. |
| 🔄 **Updates itself** | Each time it starts, LiQuiD looks for a newer version here on GitHub. If there is one, it downloads and checks it, then asks you. Nothing installs unless you choose **Install now**, and the TV asks once more. |
| 🪶 **Tiny and quick** | The whole app is about 0.25 MB, with no libraries. Long menus scroll, and the remote always knows where it is. |
| 🔒 **Private** | No tracking. It uses the internet only for wallpapers, the update check and, if you turn it on, the weather. Your photos and videos never leave the TV. |

<div align="center">
<img src="docs/images/apps.jpg" alt="All apps: every app on clear glass with its logo, Netflix chosen" width="860">
</div>

<div align="center">
<img src="docs/images/look.jpg" alt="The Look menu: Automatic, Frosted, Clear, Black, Wallpaper colour and the border colours" width="425"> <img src="docs/images/hdr.jpg" alt="The HDR quick button" width="425"> </div>

<div align="center">
<img src="docs/images/wallpaper.jpg" alt="The wallpaper menu" width="425">
</div>

<div align="center">
<img src="docs/images/live.webp" alt="A moving Apple aerial video of a lake behind the LiQuiD home screen, filmed on a real TV" width="860">
<br><sub>Moving wallpaper, filmed with a phone (screenshots on Fire TV can't capture video).</sub>
</div>

## 🚀 Install

You need a computer on the same Wi-Fi as your TV. It takes about five minutes.

### 1. Get the TV ready

1. On the TV, open **Settings → My Fire TV → About**.
2. Press OK on your TV's name **seven times**. This unlocks **Developer options**.
3. Go back one page, open **Developer options** and turn on **ADB debugging**. This lets your computer install the app.
4. Open **About → Network** and write down the **IP address**, for example `192.168.1.50`.

On an **Android TV** box: **Settings → Device Preferences → About**, press OK on **Build** seven times, then turn on **USB debugging** (and **Network debugging** if the box has it) in **Developer options**. The address is in **Settings → Network & Internet**.

### 2. Run one line

On Linux or Mac, open Terminal. On Windows, use [WSL](https://learn.microsoft.com/windows/wsl/install). Put your TV's address at the end:

```bash
curl -fsSL https://raw.githubusercontent.com/Tariq-Anjum/LiQuiD/main/install.sh | bash -s -- 192.168.1.50
```

The TV asks if it may trust your computer. Tick **Always allow** and choose **OK**. The line also installs the free Projectivy Icon Pack and asks if you want LocalSend. When it says *Done*, press **Home**.

Options go before the address: `--no-icons` skips the icon pack, `--localsend` adds LocalSend without asking, for example `bash -s -- --localsend 192.168.1.50`.

> [!TIP]
> You can turn **ADB debugging** off again when you are finished. Turn it on again to update.

### 🤖 Let an AI agent do it

Do step 1, then paste this into an AI agent that can run commands on your computer, such as Claude Code or Codex:

```text
Install the LiQuiD launcher on my Fire TV. Its IP address is 192.168.1.50.
Follow https://raw.githubusercontent.com/Tariq-Anjum/LiQuiD/main/AGENTS.md
```

### 📦 Only the app

You can also install [LiQuiD.apk](https://github.com/Tariq-Anjum/LiQuiD/releases/latest/download/LiQuiD.apk) with any sideloading app, such as Downloader. Then you open LiQuiD like a normal app: the **Home button** and the **HDR button** need the install line above, because Fire TV hides that permission.

## 🎮 The remote

| Press | What happens |
| --- | --- |
| **Down** | All your apps |
| **Up** | Quick buttons: HDR, wallpaper, Wi-Fi, settings, more |
| **Hold OK** or **Menu** | Move, rename, hide, change its icon or add an app to favourites |
| **Back** | Back to your first favourite |

## 🎨 Make it yours

Everything is in the quick buttons at the top (press **Up**):

- **🖼️ Wallpaper:** Nature, Space, Cities, Kids, Aurora, Black, Aerial videos, My photo or My video. **Next picture** skips to the next one now, and **Change** sets how often it changes (every 20 minutes, hour or day, or after a restart).
- **🎨 More → Look:** the glass of the bars, tiles and menus (Automatic, Frosted, Clear, Black or Wallpaper colour) and the colour of the border around the chosen app (white, the app's colour or the wallpaper's).
- **💎 More → App icons:** glass icons or the apps' own banners, and which icon pack to use first.
- **⛅ More → Weather:** type your city once, or turn the weather off.
- **🙈 More → Hidden apps** and **💾 Backup:** bring back hidden apps; save your layout to a file and restore it.

### 📱 Your photos and videos on the TV

1. Install the free app [LocalSend](https://localsend.org) on your phone, and on the TV with **More → Add-ons → Get LocalSend** (or answer yes during the install line).
2. Open LocalSend on the TV and leave it on screen.
3. On the phone, select photos or videos (for example in Google Photos), tap **Share → LocalSend** and pick the TV. Press **Accept** on the TV if it asks.
4. Choose **My photo** or **My video** in the wallpaper menu. The first time, LiQuiD asks to see the TV's files: choose **Allow**.

Photos of any shape fit: upright and square photos are shown whole over a soft, blurred copy of themselves, never stretched.

### 💎 Icon packs

The install line brings the free [Projectivy Icon Pack](https://github.com/SicMundus86/ProjectivyIconPack); without it, use **More → Add-ons**. Any other icon pack made for Projectivy, Nova or ADW launchers works too. LiQuiD finds it by itself. To pick a logo by hand, hold **OK** on an app, choose **Change icon**, then **Find in …** and type part of the name. You can also use a picture of your own, or go back to the app's own icon.

## 🔄 Update or remove

LiQuiD looks for updates by itself after every restart. To look now, press **Up**, then **More → Updates**. Your layout stays. Running the install line again also updates it. To remove LiQuiD and get your old home screen back:

```bash
curl -fsSL https://raw.githubusercontent.com/Tariq-Anjum/LiQuiD/main/install.sh | bash -s -- --uninstall 192.168.1.50
```

## 🧭 Good to know

- **Tested on:** Fire TV Cube (2nd generation, 2019) and Fire TV Stick 4K Max (1st generation, 2021), both with Fire OS 7, and Xiaomi Mi Box S with Android TV 9. Other Fire TVs with Fire OS 7 or 8, and other Android TV boxes with Android 9 or newer, may work but are not tested yet. Boxes with the newer Google TV home screen are not tested. Please [tell us](https://github.com/Tariq-Anjum/LiQuiD/issues) how it goes.
- **Will not work on:** Fire TVs with Vega OS, which cannot run Android apps, and Fire OS 6 or older.
- **On Android TV**, the installer switches off Google's own home screen, because Android always prefers it to any other home app. Then Home opens LiQuiD directly and Google's screen uses no memory. `--uninstall` switches it back on.
- **The HDR button** is on Fire TVs only, and needs the TV's language set to English. On the Fire TV Stick 4K Max, Amazon keeps *Always HDR* even when you don't press Confirm, so press the button again if you want automatic HDR back.
- **Without internet,** Home takes about five seconds.
- **Aerial videos** are about 170 MB each. LiQuiD keeps the one playing and the next one, so about 350 MB of storage. It downloads only while the home screen shows.
- **My photo and My video** need permission to read the TV's storage. LiQuiD reads only the Download, Pictures, Movies and camera folders, and skips Amazon's hidden advert pictures.
- **The helper:** LiQuiD uses Android's accessibility service to notice the Home button and to press the HDR menu for you. It reads the screen only in Amazon's Settings, and only after you press one of its buttons.
- A Fire OS update from Amazon can break any launcher. Amazon's own home screen is never removed, so you can always go back.

<details>
<summary><b>🛠️ For developers</b></summary>

Plain Java and Android Views, no libraries. You need a JDK (17 or newer) and an Android SDK with platform 36 and build-tools 36.0.0.

```bash
export JAVA_HOME=/path/to/jdk ANDROID_HOME=/path/to/sdk
bash build.sh   # runs the tests, then writes dist/LiQuiD.apk
```

The first build makes your own signing key. Android only updates an app signed with the same key, so remove the official app before you install your own build.

| File | Job |
| --- | --- |
| `Home`, `Panel`, `Tile` | Screens, menus, one app card |
| `Guard`, `Switch` | See Amazon's home screen open and switch to ours |
| `Walk` | Presses the rows in Amazon's Settings for HDR; never Confirm |
| `Glass`, `Wallpaper`, `Feed` | The glass looks, background, changing pictures |
| `Aerial`, `AerialList`, `Video`, `Live` | Moving wallpapers: Apple's aerials, My video, the player |
| `Kids` | The cartoon wallpapers |
| `IconPack`, `IconMap`, `Logo` | Logos from installed icon packs, or cut from the app's banner |
| `Album` | My photo: the photo slideshow from the TV's folders |
| `Weather`, `WeatherText` | The weather line |
| `Layout`, `LayoutStore` | Favourites, order and names, saved safely |
| `Health`, `CrashWindow` | Health check and safe mode |
| `Update`, `UpdateDone` | Updates and add-ons: fetch from GitHub releases, verify the SHA-256, ask Android to install |

The app id is `local.foyer`, from the project's first name. It stays, so that updates keep everyone's layout.

</details>

## 📄 License

[MIT](LICENSE): free to use, change and share. Thanks to the projects in [NOTICE](NOTICE.md). Wallpapers come from [Wallhaven](https://wallhaven.cc) and belong to their makers. Aerial videos come from Apple's server and belong to Apple. [Weather data by Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0).

LiQuiD is an independent project. It is not made or approved by Amazon. Fire TV is a trademark of Amazon; app names and logos in the pictures belong to their owners.
