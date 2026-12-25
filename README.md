# Smart TV — IPTV Android TV app + Mobile Controller

Two Android apps that share one MySQL database:

| App | Module | Package | What it does |
|---|---|---|---|
| **Smart TV** (Android TV / Google TV) | `:tv` | `com.iptvsuite.tv` | Home screen with **Movies & Videos** row + **Favourite Channels** grid, search, full-screen player (OK = play/pause, BACK = home) |
| **TV Server** (phone/tablet) | `:mobile` | `com.iptvsuite.mobile` | Add/remove IPTV links · star favourite channels · add/edit/delete movie links · change every TV setting |
| shared | `:core` | `com.iptvsuite.core` | MySQL (JDBC) layer, M3U parser, models, icons |

Tables are created automatically on first launch (see `schema.sql`), and the default playlist
`https://iptv-org.github.io/iptv/index.m3u` is added for you.

The TV app re-syncs with the database every time it is shown and every 60 seconds, so changes made on the phone appear on the TV by themselves.

## Build the APKs on GitHub (no Android Studio needed)

1. Create a **private** GitHub repository and upload everything in this folder (keep `.github/` and the `gradle/` folder).
2. Open the **Actions** tab → **Build APKs** → *Run workflow* (it also runs on every push).
3. When it finishes, download the **smart-tv-apks** artifact: `tv-debug.apk` and `mobile-debug.apk`.

`db.properties` holds your database login and is compiled into the apps. It is in `.gitignore`; if you push with git instead of the web uploader, add repository **Secrets** `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASS` and the workflow will create the file for you.

## Build locally (Android Studio)

Open this folder in Android Studio (Koala or newer, JDK 17) → *Build ▸ Build APK(s)* for `tv` and `mobile`,
or run `./gradlew :tv:assembleDebug :mobile:assembleDebug`.

## Install on the TV

- Enable *Developer options ▸ USB/ADB debugging* on the TV, then `adb connect <tv-ip>:5555` and `adb install tv-debug.apk`; or
- copy the APK to a USB stick / use the *Downloader* app and open it on the TV.

## How the two apps work together

**TV Server (phone) = admin.** Only you use it, to add and manage content: IPTV links, favourite channel lists, movies, web series (seasons + episodes), and the look/limits/language settings of the TV app. It can also play any channel, movie or episode to test that the link works.

**Smart TV (TV) = viewer app.** Any number of people can install it on their own TV. Each TV only *reads* the shared MySQL database, checks one tiny revision number every 30 seconds to notice admin changes, and keeps its own watch history ("Continue watching", resume positions) on the TV itself — so viewers never affect each other.

## Features

**TV:** left menu bar (Home · Live TV · Movies · Web Series · Multi-View) · header with logo, channel-category tabs (All · Sports · News …), search and clock · hero banner with Watch Live / Multi-View buttons · Live TV guide (numbered channel list with info panel) · Multi-View (2–4 channels side by side, sound follows focus, OK = full screen) · live player overlay (quality / audio / subtitle chips, channel switcher, control panel) · Continue watching · recent channels · movie / web-series page with seasons and episodes · player options (▲): audio language, subtitles, aspect ratio, speed, sleep timer.
**Phone (admin) and web admin:** Xtream Codes login or M3U links · custom channel lists · test player for channels/movies/episodes (gear button = audio & subtitles) · web series with seasons, episodes and *bulk add* (paste many links) · TMDB auto-fill for posters/ratings/descriptions (your own free key, stored on the phone) · limits · default audio/subtitle language · colours, titles, rows.

## Desktop admin page (`web/admin.php`)

A single PHP file for managing movies, videos and web series (with seasons and episodes) from any desktop or laptop, using the same database as the apps — TVs refresh by themselves.
1. Open `web/admin.php`, check the database settings at the top and **change `ADMIN_PASSWORD`**.
2. Upload it to any PHP 7.4+ host (PDO MySQL + cURL) and open it over HTTPS.
3. Auto-fill reads IMDb directly — **no API key needed**: type a title (or paste an `imdb.com/title/tt…` link) and it fills poster, IMDb rating, length, year, certificate, genres, cast and description. The trailer is found automatically on YouTube (please check it).
4. Optional free keys add a fallback when IMDb blocks the request, plus backdrops: `OMDB_KEY` (omdbapi.com) and `TMDB_KEY` (themoviedb.org).

IMDb's terms don't allow automated access and it uses bot protection, so this can stop working or be blocked at any time (especially from web hosts; a phone on mobile data is usually fine). Use it for the occasional title, not for bulk imports. The phone app has the same auto-fill.

## Smart video links

In **Video URL** (movies and episodes) you can paste almost any kind of link and the apps work out how to play it:
- a direct file or stream (`.mp4`, `.mkv`, `.m3u8`, `.mpd` …) — plays as it is;
- a YouTube link — YouTube's own player;
- a Facebook, Vimeo or Dailymotion link — the site's embedded player (public videos only);
- **any web page that has a video** — the app opens the page, finds the video (video tags, `og:video`, scripts, players inside iframes) and plays it. If the page builds its player with JavaScript, a hidden browser opens the page, taps play and catches the stream.

The web admin's **Check link** button shows what will happen. Not supported: DRM-protected video and videos behind a login. Only use links to content you have the right to watch.

## YouTube links

Paste any YouTube link (watch, youtu.be, shorts, live) as a movie, an episode or a channel URL. The apps play it with YouTube's official embedded player; the phone fills in the title and thumbnail for you. Videos whose owner disabled embedding show a message instead.

## TV remote keys

Home: D-pad to browse, **OK** to open/play, up for the search box. Player: **OK / Play-Pause**, **BACK** returns (closes the options panel first).
Movies/episodes: **◀ ▶** = 10 s (double-tap 5 min), **CH+/CH−** = next/previous episode, position remembered. Live: **◀ ▶** or CH+/CH− = previous/next favourite. **▲ / MENU** opens options.

## Notes

- Movie links must be direct streams (MP4, MKV, HLS `.m3u8`, DASH). YouTube/Netflix page links are not playable.
- Live channels from public playlists go offline often — the player shows "This stream isn't available" and OK retries.
- **Security:** the database password is inside the APKs, so anyone with the APK can extract it. Fine for personal use; for anything you distribute, put a small PHP/REST API in front of MySQL and replace `core/.../Repo.kt` with HTTP calls.
- Free MySQL hosts allow few simultaneous connections, so the apps open one short connection per operation.
- Existing databases are upgraded automatically (new columns and tables are added on first launch).
- No programme guide (EPG) timeline: that needs an XMLTV guide source, which the playlists here don't include.
- Audio tracks the TV cannot decode (some AC3/DTS files) are listed as "not supported on this TV"; supporting them needs an extra FFmpeg decoder build.
- Not included (compared with big IPTV players): profiles/PIN, TV guide/catch-up, skip-intro, IMDb/Rotten Tomatoes, Xtream movie/series browsing.
