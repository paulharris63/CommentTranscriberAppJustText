package com.example.commenttranscriber;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.commenttranscriber.network.ApiService;
import com.example.commenttranscriber.network.CommentPayload;
import com.example.commenttranscriber.network.RetrofitClient;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Locale;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "CommentTranscriber";

    // TODO: point this at your real REST endpoint.
    private static final String UPLOAD_URL = "https://your-server.example.com/api/comments";

    private TextView statusText;
    private TextView transcriptText;
    private Button recordButton;
    private Button uploadButton;
    private ProgressBar progressBar;

    private SpeechRecognizer speechRecognizer;
    private Intent recognizerIntent;
    private boolean isListening = false;

    private MediaRecorder mediaRecorder;
    private File audioFile;

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startListeningAndRecording();
                } else {
                    Toast.makeText(this, R.string.permission_denied, Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusText = findViewById(R.id.statusText);
        transcriptText = findViewById(R.id.transcriptText);
        recordButton = findViewById(R.id.recordButton);
        uploadButton = findViewById(R.id.uploadButton);
        progressBar = findViewById(R.id.progressBar);

        setUpSpeechRecognizer();

        recordButton.setOnClickListener(v -> {
            if (isListening) {
                speechRecognizer.stopListening();
            } else {
                ensureMicPermissionThenListen();
            }
        });

        uploadButton.setOnClickListener(v -> uploadTranscript());
    }

    private void ensureMicPermissionThenListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            startListeningAndRecording();
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
        }
    }

    private void setUpSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            statusText.setText("Speech recognition not available on this device");
            recordButton.setEnabled(false);
            return;
        }

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizerIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);

        speechRecognizer.setRecognitionListener(new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
                isListening = true;
                recordButton.setText(R.string.btn_record_listening);
                statusText.setText("Listening…");
            }

            @Override
            public void onResults(Bundle results) {
                ArrayList<String> matches = results.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    transcriptText.setText(matches.get(0));
                    uploadButton.setEnabled(true);
                }
                stopRecordingAndResetButton();
            }

            @Override
            public void onPartialResults(Bundle partialResults) {
                ArrayList<String> matches = partialResults.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION);
                if (matches != null && !matches.isEmpty()) {
                    transcriptText.setText(matches.get(0));
                }
            }

            @Override
            public void onError(int error) {
                statusText.setText(getString(R.string.status_error, "speech error code " + error));
                stopRecordingAndResetButton();
            }

            @Override
            public void onEndOfSpeech() {
                stopRecordingAndResetButton();
            }

            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEvent(int eventType, Bundle params) {}
        });
    }

    private void startListeningAndRecording() {
        transcriptText.setText("");
        uploadButton.setEnabled(false);
        startAudioFileRecording();
        speechRecognizer.startListening(recognizerIntent);
    }

    /**
     * Records the raw comment audio to a local file at the same time SpeechRecognizer
     * is transcribing it live. Note: on a minority of devices/OEMs, two simultaneous
     * microphone consumers (this MediaRecorder + the system recognition service) can
     * conflict and one side may get silence. If you hit that in testing, the reliable
     * fallback is to record only the audio file here, drop live on-device transcription,
     * and instead send the audio to a cloud speech-to-text API from your backend.
     */
    private void startAudioFileRecording() {
        audioFile = new File(getCacheDir(), "comment_" + System.currentTimeMillis() + ".m4a");
        mediaRecorder = new MediaRecorder();
        mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        mediaRecorder.setAudioEncodingBitRate(128000);
        mediaRecorder.setAudioSamplingRate(44100);
        mediaRecorder.setOutputFile(audioFile.getAbsolutePath());
        try {
            mediaRecorder.prepare();
            mediaRecorder.start();
        } catch (IOException | IllegalStateException e) {
            Log.e(TAG, "MediaRecorder failed to start; continuing with transcript-only upload", e);
            mediaRecorder = null;
            audioFile = null;
        }
    }

    private void stopAudioFileRecording() {
        if (mediaRecorder == null) {
            return;
        }
        try {
            mediaRecorder.stop();
        } catch (RuntimeException e) {
            // stop() throws if start() never actually captured data; discard the file.
            Log.e(TAG, "MediaRecorder stop() failed, discarding audio file", e);
            if (audioFile != null) {
                audioFile.delete();
                audioFile = null;
            }
        } finally {
            mediaRecorder.release();
            mediaRecorder = null;
        }
    }

    private void stopRecordingAndResetButton() {
        stopAudioFileRecording();
        isListening = false;
        recordButton.setText(R.string.btn_record_idle);
        if (statusText.getText().toString().equals("Listening…")) {
            statusText.setText(R.string.status_idle);
        }
    }

    private void uploadTranscript() {
        String transcript = transcriptText.getText().toString().trim();
        if (transcript.isEmpty()) {
            Toast.makeText(this, "Nothing to upload yet", Toast.LENGTH_SHORT).show();
            return;
        }

        setUploadingState(true);

        ApiService apiService = RetrofitClient.getApiService();
        String language = Locale.getDefault().toLanguageTag();
        long timestamp = System.currentTimeMillis();

        if (audioFile != null && audioFile.exists() && audioFile.length() > 0) {
            RequestBody transcriptBody = RequestBody.create(transcript, MediaType.parse("text/plain"));
            RequestBody timestampBody = RequestBody.create(String.valueOf(timestamp), MediaType.parse("text/plain"));
            RequestBody languageBody = RequestBody.create(language, MediaType.parse("text/plain"));
            RequestBody audioBody = RequestBody.create(audioFile, MediaType.parse("audio/mp4"));
            MultipartBody.Part audioPart = MultipartBody.Part.createFormData("audio", audioFile.getName(), audioBody);

            apiService.uploadCommentWithAudio(UPLOAD_URL, transcriptBody, timestampBody, languageBody, audioPart)
                    .enqueue(uploadCallback());
        } else {
            // No audio captured (e.g. MediaRecorder failed) — fall back to transcript-only JSON upload.
            CommentPayload payload = new CommentPayload(transcript, language);
            apiService.uploadComment(UPLOAD_URL, payload).enqueue(uploadCallback());
        }
    }

    private Callback<Void> uploadCallback() {
        return new Callback<Void>() {
            @Override
            public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                setUploadingState(false);
                if (response.isSuccessful()) {
                    statusText.setText(R.string.status_success);
                    deleteLocalAudioFile();
                } else {
                    statusText.setText(getString(R.string.status_error, "HTTP " + response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
                setUploadingState(false);
                statusText.setText(getString(R.string.status_error, t.getMessage()));
            }
        };
    }

    private void deleteLocalAudioFile() {
        if (audioFile != null) {
            audioFile.delete();
            audioFile = null;
        }
    }

    private void setUploadingState(boolean uploading) {
        progressBar.setVisibility(uploading ? View.VISIBLE : View.GONE);
        uploadButton.setEnabled(!uploading);
        recordButton.setEnabled(!uploading);
        if (uploading) {
            statusText.setText(R.string.status_uploading);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (speechRecognizer != null) {
            speechRecognizer.destroy();
        }
        stopAudioFileRecording();
    }
}
