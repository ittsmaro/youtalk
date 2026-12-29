# YouTalk (Android — v1.0.0)

Calm, ultra-lightweight, local-only English speaking companion built with **Kotlin + Jetpack Compose + Material 3**, matching `youtalk_prototype_v2_single_morphing_thread.html`.

**Created by Maro** · **Typography: Inter (SIL OFL 1.1)**

## Configured Model IDs (Literal Strings)

- `LIVE_MODEL_ID`: **`gemini-4-live`**
- `PRIMARY_EVAL_MODEL_ID`: **`gemini-3.8-flash`** (editable in Settings → Evaluation Models via `Fetch available models` / `Test model`)
- `FALLBACK_EVAL_MODEL_ID`: **`""`** (empty by default; set any verified model from `Fetch available models` in Settings)

## Key Architecture Highlights

- **Single Morphing Thread (`MorphingThreadVisualizer.kt`)**: Pure Compose `Canvas` (`drawLine`, `drawRoundRect`, `drawCircle`) with zero circular orbs and zero fake animation loops. `Listening` (5 bars) and `Speaking` (7 bars) are driven strictly by real dBFS-mapped RMS from PCM16 audio buffers.
- **Android 8–10/11 + 12+ Audio Engine (`AudioEngine.kt`, `AudioRouter.kt`)**: Priority routing `Wired/USB > Bluetooth > Speaker`, `ACTION_SCO_AUDIO_STATE_UPDATED` with 4s fallback to `Media / A2DP`, dedicated `Process.THREAD_PRIORITY_AUDIO` playback thread with ~400ms jitter buffer, `AEC = ON`, `NS = ON`, `AGC = OFF`, software output gain `1.0x–2.5x` (default `1.25x`).
- **Bulletproof Evaluation Pipeline (`EvaluationPipeline.kt`)**: Strict HTTP-before-JSON stage ordering, immutable per-attempt diagnostic log, exponential backoff + fallback model on `503`/`429`, immediate fail on `400`/`401`/`403`/`404`, JSON markdown-fence sanitizer, transcript-only default.
- **Locked Dark `API Setup`**: Intentionally locked to Dark (`#0D0D10`) + Solar Yellow (`#FFD60A`) regardless of global theme preference.

## Building with GitHub Actions

1. Push this project to a GitHub repository.
2. Add persistent release signing secrets (optional for debug, required for updatable signed releases):
   - `YOUTALK_KEYSTORE_BASE64`
   - `YOUTALK_KEYSTORE_PASSWORD`
   - `YOUTALK_KEY_ALIAS`
   - `YOUTALK_KEY_PASSWORD`
3. `.github/workflows/android-build-audit.yml` will automatically:
   - Download static **Inter 4.0** TTFs (400–800) into `app/src/main/res/font/` if not already bundled.
   - Run all 6 JUnit4 unit tests (`testDebugUnitTest`).
   - Build `assembleDebug` and R8-minified `assembleRelease` APKs.
   - Upload APKs and test reports as artifacts.

## Verification Status

- **(a) Unit tests included** (`YouTalkUnitTests.kt`): HTTP 503 stage ordering, separate attempt logs, backoff/fallback vs 404 immediate fail, JSON sanitizer, RMS-to-dBFS mapping, audio routing priority. *(To be executed by Gradle on GitHub Actions / local Android Studio.)*
- **(b) Emulator screenshots**: Pending GitHub Actions / local Android Emulator run.
- **(c) Requires real-device testing**: Microphone capture, Android 10 Bluetooth SCO/A2DP switching, AudioTrack jitter buffer smoothness, live `gemini-4-live` WebSocket session, and live `generateContent` evaluation with a real Gemini API key.
