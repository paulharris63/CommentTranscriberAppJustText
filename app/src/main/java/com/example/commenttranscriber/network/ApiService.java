package com.example.commenttranscriber.network;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.Headers;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.Part;
import retrofit2.http.Url;

public interface ApiService {

    /**
     * Preferred: posts the transcript plus the raw audio file as multipart/form-data.
     * Field names ("transcript", "timestamp", "language", "audio") should match what
     * your backend expects — adjust freely.
     */
    @Multipart
    @POST
    Call<Void> uploadCommentWithAudio(
            @Url String url,
            @Part("transcript") RequestBody transcript,
            @Part("timestamp") RequestBody timestamp,
            @Part("language") RequestBody language,
            @Part MultipartBody.Part audio
    );

    /**
     * Fallback: JSON-only upload, used if audio recording failed or was skipped.
     */
    @Headers("Content-Type: application/json")
    @POST
    Call<Void> uploadComment(@Url String url, @Body CommentPayload payload);
}
