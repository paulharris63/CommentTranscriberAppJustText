package com.example.commenttranscriber.network;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.Headers;
import retrofit2.http.POST;
import retrofit2.http.Url;

public interface ApiService {

    /**
     * Posts the transcribed comment to a full URL supplied at call time.
     * Using @Url lets you point this at any endpoint without rebuilding Retrofit.
     */
    @Headers("Content-Type: application/json")
    @POST
    Call<Void> uploadComment(@Url String url, @Body CommentPayload payload);
}
