package com.example.livecamera;

import android.content.Context;
import android.util.Log;
import androidx.annotation.Nullable;
import com.google.net.cronet.okhttptransport.CronetInterceptor;
import org.chromium.net.CronetEngine;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;

/** One native engine per process; independent dispatchers keep cancellation client-scoped. */
final class SitesHttpClientFactory {
    private static CronetEngine engine;
    private SitesHttpClientFactory() { }
    private static synchronized CronetEngine engine(Context context) {
        if (engine == null) engine = new CronetEngine.Builder(context.getApplicationContext()).build();
        return engine;
    }
    static OkHttpClient create(@Nullable Context context, boolean vision) {
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(vision ? 75 : 15, TimeUnit.SECONDS)
                .writeTimeout(vision ? 30 : 15, TimeUnit.SECONDS)
                .callTimeout(vision ? 90 : 15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false);
        if (context != null) {
            try { builder.addInterceptor(CronetInterceptor.newBuilder(engine(context)).build()); }
            catch (Exception error) { Log.w("SitesTransport", "Cronet initialization failed: " + error.getClass().getSimpleName()); }
        }
        return builder.build();
    }
}
