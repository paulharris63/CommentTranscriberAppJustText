package com.example.commenttranscriber;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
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

import java.util.ArrayList;
import java.util.Locale;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class MainActivity extends AppCompatActivity {

    // TODO: point this at your real REST endpoint.
    private static final String UPLOAD_URL = "https://192.168.1.183/api/comments";

    private TextView statusText;
    private TextView transcriptText;
    private Button recordButton;
    private Button uploadButton;
    private ProgressBar progressBar;

    private SpeechRecognizer speechRecognizer;
    private Intent recognizerIntent;
    private boolean isListening = false;

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    startListening();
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
            startListening();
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
                resetRecordButton();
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
                resetRecordButton();
            }

            @Override
            public void onEndOfSpeech() {
                resetRecordButton();
            }

            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float rmsdB) {}
            @Override public void onBufferReceived(byte[] buffer) {}
            @Override public void onEvent(int eventType, Bundle params) {}
        });
    }

    private void startListening() {
        transcriptText.setText("");
        uploadButton.setEnabled(false);
        speechRecognizer.startListening(recognizerIntent);
    }

    private void resetRecordButton() {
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

        CommentPayload payload = new CommentPayload(transcript, Locale.getDefault().toLanguageTag());
        ApiService apiService = RetrofitClient.getApiService();

        apiService.uploadComment(UPLOAD_URL, payload).enqueue(new Callback<Void>() {
            @Override
            public void onResponse(@NonNull Call<Void> call, @NonNull Response<Void> response) {
                setUploadingState(false);
                if (response.isSuccessful()) {
                    statusText.setText(R.string.status_success);
                } else {
                    statusText.setText(getString(R.string.status_error, "HTTP " + response.code()));
                }
            }

            @Override
            public void onFailure(@NonNull Call<Void> call, @NonNull Throwable t) {
                setUploadingState(false);
                statusText.setText(getString(R.string.status_error, t.getMessage()));
            }
        });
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
    }
}
