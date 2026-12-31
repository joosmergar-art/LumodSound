# LumodSound

LumodSound is an Android music player built with Kotlin, Jetpack Compose, Material 3, and NewPipeExtractor. It lets you search for music, stream audio, manage a local library, view lyrics, download tracks, and customize the listening experience from one mobile app.

## Getting started
1. Open the repository root in Android Studio.
2. Let Android Studio sync the Gradle project.
3. Run the app on an Android 8.0+ device or emulator (minimum SDK 26).

## Features
- Search and stream music through YouTube Music using NewPipeExtractor.
- Local playback, queues, favorites, history, cache, and downloads.
- Lyrics from multiple providers, including synchronized lyrics and syllable highlighting.
- A glass-style interface built with Jetpack Compose and Material 3.
- Animated controls, artwork transitions, and a floating mini-player.
- Spanish and English interface options.

## Project status
LumodSound is actively evolving. Some integrations use unofficial or internal services and may need updates when those services change. Spotify endpoints and YouTube extraction behavior can change without notice.

## Notes
- The NewPipeExtractor version is defined in `app/build.gradle.kts`.
- If YouTube changes and playback stops working, update NewPipeExtractor from its latest release.

## Spotify and player customization
- Spotify sign-in, synchronized lyrics, and Canvas videos are available in the player.
- The settings screen includes account, Spotify, autoplay, storage, cache management, and app version controls.
- Spotify uses internal endpoints that may change without notice.
- The player supports full-cover and classic artwork layouts, animated controls, glass-style sheets, and syllable-level lyric highlighting.

## Building with GitHub Actions
The workflow in `.github/workflows/build.yml` builds the debug APK with Java 17, Android SDK 35, and Gradle 8.9. Open the **Actions** tab and run the workflow, or push a change to `main`. Download the APK from the workflow's **Artifacts** section.

## Cache and downloads
- Cached tracks can be managed from the Library. Cache size can be set in Settings.
- Data Saver reduces audio quality and disables preloading and Canvas.
- Downloaded tracks are stored permanently and are not removed when the cache is cleared.

## License

LumodSound is free software licensed under the [GNU General Public License v3.0 or later](LICENSE).

Third-party libraries, fonts, services, and content remain subject to their own licenses and terms.

## Acknowledgments

LumodSound is built with and grateful to the following open-source projects and services:

- [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), used to search YouTube Music and resolve audio streams without an API key. NewPipeExtractor is licensed under the [GPL-3.0](https://github.com/TeamNewPipe/NewPipeExtractor/blob/dev/LICENSE).
- [Jetpack Compose](https://developer.android.com/jetpack/compose) and [Material 3](https://m3.material.io/), used to build the user interface.
- [AndroidX Media3](https://github.com/androidx/media), used for audio playback, media sessions, and data sources.
- [OkHttp](https://github.com/square/okhttp), used for HTTP networking.
- [Coil](https://github.com/coil-kt/coil), used to load and display artwork.
- [Kotlin Coroutines](https://github.com/Kotlin/kotlinx.coroutines), used for asynchronous work.
- [Google ML Kit](https://developers.google.com/ml-kit), used for language identification and on-device lyric translation.
- The [Inter font](https://github.com/rsms/inter), used in the interface and distributed under the [SIL Open Font License](https://github.com/rsms/inter/blob/master/LICENSE.txt).
- https://lrclib.net/ & https://betterlyrics.org/
- Open source font providers

Please see each project's repository and license for complete attribution and terms.
