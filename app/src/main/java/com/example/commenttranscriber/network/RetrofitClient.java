package com.example.commenttranscriber.network;

import com.example.commenttranscriber.BuildConfig;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class RetrofitClient {

    // Base URL is required by Retrofit even though @Url overrides it per-call.
    // Keep it as a placeholder; the real destination comes from ApiService.uploadComment(url, ...).
    private static final String PLACEHOLDER_BASE_URL = "https://example.com/";

    private static volatile ApiService apiService;

    private RetrofitClient() {}

    public static ApiService getApiService() {
        if (apiService == null) {
            synchronized (RetrofitClient.class) {
                if (apiService == null) {
                    HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
                    logging.setLevel(HttpLoggingInterceptor.Level.BASIC);

                    OkHttpClient client = new OkHttpClient.Builder()
                            .connectTimeout(15, TimeUnit.SECONDS)
                            .readTimeout(15, TimeUnit.SECONDS)
                            .writeTimeout(15, TimeUnit.SECONDS)
                            .addInterceptor(chain -> {
                                Request original = chain.request();
                                Request withApiKey = original.newBuilder()
                                        .header("X-API-Key", BuildConfig.API_KEY)
                                        .build();
                                return chain.proceed(withApiKey);
                            })
                            .addInterceptor(logging)
                            .build();

                    Retrofit retrofit = new Retrofit.Builder()
                            .baseUrl(PLACEHOLDER_BASE_URL)
                            .client(client)
                            .addConverterFactory(GsonConverterFactory.create())
                            .build();

                    apiService = retrofit.create(ApiService.class);
                }
            }
        }
        return apiService;
    }
}
