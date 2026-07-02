# Comment Transcriber

A minimal Android app (Java, XML views) that:
1. Records the user's voice comment and transcribes it **on-device** using Android's built-in `SpeechRecognizer`.
2. Shows the live transcript on screen.
3. Uploads the final transcript as JSON to a REST endpoint via Retrofit.

## How it works

- **Recording/transcription**: `SpeechRecognizer` (in `MainActivity`) handles both the microphone capture and the speech-to-text conversion in one step — there's no separate audio file. It streams partial results to the screen as the user talks, then finalizes the transcript in `onResults()`.
- **Permissions**: `RECORD_AUDIO` is requested at runtime via the Activity Result API (`micPermissionLauncher`). `INTERNET` is a normal manifest permission, since `SpeechRecognizer` on most devices calls out to Google's recognition service.
- **Upload**: `RetrofitClient` builds a singleton `ApiService`. The endpoint URL is passed per-call via `@Url`, so you don't need to hardcode a Retrofit base URL — just set `UPLOAD_URL` in `MainActivity`.

## Before you build

1. Open the project in Android Studio (Hedgehog/Iguana or newer).
2. In `MainActivity.java`, replace:
   ```java
   private static final String UPLOAD_URL = "https://your-server.example.com/api/comments";
   ```
   with your real endpoint.
3. Adjust `CommentPayload.java` field names (`transcript`, `timestamp`, `language`) to match whatever JSON schema your backend expects.
4. If your endpoint requires auth (API key, bearer token, etc.), add a header in `RetrofitClient.java`, e.g.:
   ```java
   .addInterceptor(chain -> {
       Request req = chain.request().newBuilder()
               .addHeader("Authorization", "Bearer YOUR_TOKEN")
               .build();
       return chain.proceed(req);
   })
   ```
   In production, don't hardcode secrets in the app — fetch a short-lived token from your own auth flow instead.
5. If your endpoint uses plain HTTP (not HTTPS) for local testing, you'll need a network security config, since `usesCleartextTraffic="false"` blocks that by default.

## Notes and limitations

- `SpeechRecognizer` requires Google Play Services and, on most Android versions, an active internet connection — it's "on-device" in the sense that you don't call a cloud API yourself, but Android may still route audio through Google's recognition service. Fully offline recognition is possible on some devices via `RecognizerIntent.EXTRA_PREFER_OFFLINE`, but coverage and accuracy vary by device/language.
- Recognition sessions have a natural silence timeout (a few seconds); for longer comments, consider chaining sessions or switching to a cloud STT API with a continuous audio stream.
- No raw audio is saved or uploaded in this version — only the transcribed text. Let me know if you'd rather upload the audio file itself (e.g., as multipart/form-data) instead of, or in addition to, the text.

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
