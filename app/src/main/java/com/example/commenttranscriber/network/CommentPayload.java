package com.example.commenttranscriber.network;

import com.google.gson.annotations.SerializedName;

/**
 * JSON body sent to the REST endpoint.
 * Adjust field names to match your backend's expected schema.
 */
public class CommentPayload {

    @SerializedName("transcript")
    private final String transcript;

    @SerializedName("timestamp")
    private final long timestamp;

    @SerializedName("language")
    private final String language;

    public CommentPayload(String transcript, String language) {
        this.transcript = transcript;
        this.language = language;
        this.timestamp = System.currentTimeMillis();
    }

    public String getTranscript() {
        return transcript;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getLanguage() {
        return language;
    }
}
