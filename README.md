# YouTalk

A local-only Android English speaking companion powered by the Gemini Live API (`gemini-4-live`, free tier).

- Kotlin, Jetpack Compose (Material 3), single activity, edge-to-edge.
- IBM Plex Sans bundled offline across the whole app, tabular numerals on every timer.
- Two surface themes (Dark, Warm Paper) × four accents (Solar Yellow, Teal, Cobalt Blue, Warm Coral), 450 ms colour glide.
- 60 fps Canvas orb reacting to mic and playback RMS, Android 10-safe (no RenderEffect blur).
- API key encrypted with Android Keystore AES/GCM. No accounts, no backend, no analytics.
- Room for local debrief history, DataStore for settings.

## Screens

`API Setup` → `Placement` → `Home` → `Live Room` → `Debrief`, plus a `Settings` bottom sheet.

## Build

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
# app/build/outputs/apk/release/app-release.apk
```

The release build is minified (R8) with resource shrinking and signed with the debug key so it
installs directly for personal testing. To sign with a real key, set `RELEASE_KEYSTORE_PATH`,
`RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`.

CI (`.github/workflows/build.yml`) runs the unit tests, builds `YouTalk-release.apk`, uploads it as
an artifact and publishes it on the `v1.0.0` GitHub release.

## Verified API facts

Everything protocol-related lives in `core/config/GeminiConfig.kt` and `network/GeminiLiveProtocol.kt`:

- WebSocket: `wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=…`
- Client messages: `setup`, `clientContent`, `realtimeInput`, `toolResponse`. Server: `setupComplete`, `serverContent`, `goAway`, `sessionResumptionUpdate`, `usageMetadata`, `voiceActivity`.
- Setup: `generationConfig.responseModalities`, `speechConfig.voiceConfig.prebuiltVoiceConfig.voiceName`, `speechConfig.languageCode`, `thinkingConfig.thinkingLevel`, `systemInstruction`, `sessionResumption`, `contextWindowCompression`, `inputAudioTranscription`, `outputAudioTranscription`.
- Audio: input 16 kHz mono PCM16 base64 (`audio/pcm;rate=16000`), output 24 kHz (`audio/pcm;rate=24000`).
- `thinkingLevel`: omit/`MINIMAL` for fast turn-taking, `MEDIUM` for Deep Topic. `thinkingBudget` is rejected on `gemini-4-live`.
- Session limits: ~60 min per connection with `goAway` around 57 min; 120 s client inactivity closes with 1008/409 and no `goAway`; resumption handles last 2 hours on `gemini-4-live`.
- Placement and Debrief use one `generateContent` call on `gemini-3.8-flash` with the compressed M4A recording (or the transcript as a fallback).
