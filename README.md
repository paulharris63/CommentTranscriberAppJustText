# Comment Transcriber

A minimal Android app (Java, XML views) that:
1. Records the user's voice comment and transcribes it **on-device** using Android's built-in `SpeechRecognizer`.
2. Simultaneously records the raw audio to a local `.m4a` file via `MediaRecorder`.
3. Shows the live transcript on screen.
4. Uploads the transcript **and** the audio file together as `multipart/form-data` via Retrofit.

## How it works

- **Transcription**: `SpeechRecognizer` (in `MainActivity`) handles the speech-to-text conversion. It streams partial results to the screen as the user talks, then finalizes the transcript in `onResults()`.
- **Audio capture**: A `MediaRecorder` starts at the same moment as the recognizer and writes AAC audio (`.m4a`, 128kbps/44.1kHz) to the app's cache directory. It stops when the recognizer reports end-of-speech, an error, or final results, so both cover the same time window.
- **Permissions**: `RECORD_AUDIO` is requested at runtime via the Activity Result API (`micPermissionLauncher`). `INTERNET` is a normal manifest permission, since `SpeechRecognizer` on most devices calls out to Google's recognition service. No storage permission is needed — the audio file lives in the app's private cache dir.
- **Upload**: `RetrofitClient` builds a singleton `ApiService`. The endpoint URL is passed per-call via `@Url`. `uploadCommentWithAudio()` sends `transcript`, `timestamp`, `language`, and `audio` as multipart parts. If the audio file didn't get recorded for some reason, the app automatically falls back to `uploadComment()`, the original JSON-only request. On a successful upload, the local audio file is deleted to avoid piling up cache space.

### A note on recording audio and running SpeechRecognizer at the same time

Having `MediaRecorder` (your app) and the system speech recognition service both read from the microphone concurrently works on most modern devices, but it isn't universally guaranteed — a minority of OEM audio stacks give exclusive mic access to one consumer at a time, which can leave the other with silence. If you see empty/short audio files in testing on a particular device:
- Check `Log.e(TAG, ...)` output — `startAudioFileRecording()` logs and disables audio capture (falling back to transcript-only) if `MediaRecorder.prepare()`/`start()` throws.
- If capture "succeeds" but the file is silent, that's mic contention rather than a crash. The most reliable workaround is to drop on-device live transcription and instead just record the audio file, then send it to your backend and run transcription there (e.g. via a cloud STT API) — happy to wire that version up if you hit this.

## Before you build

1. Open the project in Android Studio (Hedgehog/Iguana or newer).
2. In `MainActivity.java`, replace:
   ```java
   private static final String UPLOAD_URL = "https://your-server.example.com/api/comments";
   ```
   with your real endpoint.
3. In `ApiService.java`, the multipart field names (`transcript`, `timestamp`, `language`, `audio`) and `CommentPayload.java`'s JSON field names should match whatever schema your backend expects — rename as needed on both sides.
4. **API key setup (required if using the paired `comment-backend` server, which now enforces one):**
   - Generate a key, e.g. `openssl rand -hex 32`.
   - Create (or edit) `local.properties` in the project root — Android Studio usually generates this file already with your `sdk.dir`; it's git-ignored, so it's the right place for secrets. Add:
     ```
     COMMENT_API_KEY=paste-your-generated-key-here
     ```
   - That's it — `build.gradle` reads it into `BuildConfig.API_KEY`, and `RetrofitClient` attaches it as an `X-API-Key` header on every request automatically. Use the *same* key when starting the backend (see its README).
   - Worth knowing: this only stops casual/unauthenticated traffic. A key compiled into the APK can be extracted by decompiling it — it's not protection against a motivated attacker impersonating your app. If you need a real guarantee that requests come from an unmodified copy of your app, look at Android's Play Integrity API (the backend README has a note on this).
5. If your endpoint uses plain HTTP (not HTTPS) for local testing, you'll need a network security config, since `usesCleartextTraffic="false"` blocks that by default.

## Notes and limitations

- `SpeechRecognizer` requires Google Play Services and, on most Android versions, an active internet connection — it's "on-device" in the sense that you don't call a cloud API yourself, but Android may still route audio through Google's recognition service. Fully offline recognition is possible on some devices via `RecognizerIntent.EXTRA_PREFER_OFFLINE`, but coverage and accuracy vary by device/language.
- Recognition sessions have a natural silence timeout (a few seconds); for longer comments, consider chaining sessions or switching to a cloud STT API with a continuous audio stream.
- The audio file is stored in the app's cache dir and deleted automatically after a successful upload. If you want to keep a local copy regardless of upload status, remove the `deleteLocalAudioFile()` call in `MainActivity`.

## Project structure

```
app/src/main/java/com/example/commenttranscriber/
├── MainActivity.java              # UI, mic permission, SpeechRecognizer, upload trigger
└── network/
    ├── ApiService.java            # Retrofit interface (POST to a dynamic @Url)
    ├── RetrofitClient.java        # Retrofit/OkHttp singleton
    └── CommentPayload.java        # JSON request body
app/src/main/res/layout/activity_main.xml   # Record button, transcript view, upload button
```
