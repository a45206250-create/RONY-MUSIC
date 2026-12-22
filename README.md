# Rony Music Player — expanded starter

## Included in source
- Native Android app UI with a dark neon-inspired theme
- Add multiple local audio files
- Local playlist list and favourites
- Previous / next / play / pause
- Media3 session service for background playback and Android media controls
- Online song search through the public Apple iTunes Search API, playing preview clips where available (typically around 30 seconds)

## Important limits
- This is not a full-song subscription streaming service.
- Search results and preview availability depend on Apple catalog and region.
- YouTube audio extraction/background playback is not included; YouTube's official API does not grant a general audio-only background player.
- The project has not been compiled or tested on a device in this environment.

## Build APK
Open in Android Studio, allow Gradle sync, then choose Build > Build Bundle(s) / APK(s) > Build APK(s).
Expected debug output: app/build/outputs/apk/debug/app-debug.apk
