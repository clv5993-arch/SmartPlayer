# Smart Player (Android Offline Video Player)

**Smart Player** is a 100% offline Android local video player built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Android Media3 ExoPlayer**, **Room Database**, and **Storage Access Framework (SAF)**.

## Key Features
- **Zero Internet Permissions**: Completely offline, no login, no ads, no subscriptions.
- **Home, Videos, Folders & Settings**: Bottom navigation, Recently Played carousel with resume bars, All Videos with real local thumbnails, Sort (Name, Date, Size, Duration), Grid/List views, filename search, SAF file/folder opening, and Private Hidden Folders.
- **Full-Screen Media3 Player**: Play/Pause, ±10s seek, Next/Previous, 0.25x–3.0x speed, orientation lock & rotate, Fit/Zoom/Stretch/Crop modes, Picture-in-Picture (PiP), Background Audio (`MediaSessionService`), Sleep Timer, Hardware/Software decoder switching, and unsupported format error recovery.
- **MX-Style Gestures**: Horizontal swipe to seek, left-side vertical swipe for brightness, right-side vertical swipe for volume, double-tap left/right/center, long-press for temporary 2.0x speed, and pinch-to-zoom.
- **Subtitles & Audio Sync**: Embedded tracks + external `.srt`, `.ssa`, `.ass`, `.vtt` loader via SAF, live millisecond subtitle sync offset, multi-audio track selection, real-time PCM `AudioDelayProcessor`, and Loudness Enhancer boost.

## Building the APK

### Option 1: GitHub Actions Cloud APK Build (No Android Studio Required)
1. Create a new GitHub repository and upload all extracted files from this project.
2. If uploading via the GitHub web UI skips dot-folders, click **Add file → Create new file**, name it `.github/workflows/build-apk.yml`, and paste the contents of `github_workflow_build-apk.yml`.
3. Open the **Actions** tab → **Build Smart Player APK** → download `SmartPlayer-debug-apk` from **Artifacts**.

### Option 2: Android Studio
1. Open the extracted `SmartPlayer` folder in Android Studio (JDK 17, Gradle 8.7).
2. Let Gradle sync and click **Run** or **Build → Build APK(s)**.
