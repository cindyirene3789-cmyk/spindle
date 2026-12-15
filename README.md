<div align="center">
  <img src="SpindleIcon.svg" alt="Spindle" width="120" />
  <h1>Spindle</h1>
  <p>An Android music player for YouTube Music, your own hi-res files and open audio add-ons.</p>
  <p>
    <a href="https://github.com/cindyirene3789-cmyk/spindle/releases">Download</a> ·
    <a href="https://github.com/cindyirene3789-cmyk/spindle/issues">Issues</a> ·
    <a href="LICENSE">GPL-3.0</a>
  </p>
</div>

Spindle is a fork of [ReChord](https://github.com/dabestakoh/ReChord), which is itself a fork of
[BitChord](https://github.com/kushagrasinghx/BitChord). It is based on ReChord v1.21.3.

Spindle is not affiliated with or endorsed by YouTube, Google, Spotify, Apple, Qobuz, ReChord,
BitChord or any other music service or project.

---

## What is different from ReChord

- **New name and logo.**
- **Updates come from this repository**, not from ReChord's.
- **Listen Together is off.** It needs a party server, and ReChord's belongs to BitChord. It can
  come back once Spindle runs its own (the server code is in `backend/`).
- **Google Drive backup is hidden.** Google only allows sign-in for an app registered in a Google
  Cloud project, and Spindle is not registered yet. Backups to a file still work.
- **No donation button.** The Credits page in the app links to ReChord and BitChord instead.

## What it does

- **Bit-perfect playback** to built-in hi-res outputs and USB DACs, with a live view of the
  audio path from source to output.
- **YouTube Music streaming** and a **local library** for music on the phone, SD card or USB
  drives, with a tag editor and playlist import from Apple Music, Spotify and YouTube Music links.
- **Three Now Playing skins:** Default, Vinyl and Poster.
- **Synced lyrics** with automatic romanization, saved timing offsets and share cards.
- **Scrobbling to ListenBrainz** with your own ListenBrainz token.
- **Downloads** to the folder you choose, with your own file and folder naming.
- **Music videos** that play in sync without lowering audio quality.
- **Cast, Android Auto**, car and music-player layouts, Discord status, and a Wear OS remote.

## Install

Download the APK from [Releases](https://github.com/cindyirene3789-cmyk/spindle/releases).
Spindle needs Android 8.0 or newer. It is not on Google Play.

## Build from source

1. Install JDK 17, the Android SDK and NDK 27.0.12077973.
2. For signed release builds, copy `keystore.properties.example` to `keystore.properties` and
   fill it in. Without it the release build is produced unsigned.
3. Build with Gradle:
   - `./gradlew :app:assembleProdRelease` for the release app
   - `./gradlew :app:assembleDevDebug` for a test build that installs next to it

The developer notes in `docs/` come from ReChord and still use its name.

## Credits and license

- [ReChord](https://github.com/dabestakoh/ReChord) by dabestakoh, the project Spindle is forked from.
- [BitChord](https://github.com/kushagrasinghx/BitChord) by kushagrasinghx, the project ReChord is
  forked from.
- ReChord credits [Auris](https://github.com/OreoMuncher45/Auris) and
  [Mochy Music](https://github.com/realidkroo/Mochy-Music) as inspiration.

Spindle is licensed under the **GNU GPL-3.0**, the same license as ReChord and BitChord. See
[LICENSE](LICENSE) and [NOTICE](NOTICE). Spindle's changes to ReChord were made in December 2026
and are listed in this repository's commit history. The full source of every release is in this
repository.
