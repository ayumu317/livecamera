package com.example.livecamera;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

public final class BangumiCatalogWorker extends Worker {
    private static final String WORK_NAME = "bangumi-catalog-monthly";
    private static final String TAG = "BangumiCatalogWorker";
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .followSslRedirects(false)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.MINUTES)
            .build();

    public BangumiCatalogWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    static void schedule(Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true)
                .build();
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(BangumiCatalogWorker.class, 30, TimeUnit.DAYS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.HOURS)
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }

    @NonNull
    @Override
    public Result doWork() {
        BangumiCatalog catalog = new BangumiCatalog(getApplicationContext());
        try {
            if (new BangumiCatalogUpdater(catalog, HTTP).update()) {
                Log.i(TAG, "Installed Bangumi Archive snapshot " + catalog.installedVersion());
            }
            return Result.success();
        } catch (IOException e) {
            Log.w(TAG, "Bangumi catalog update failed", e);
            return getRunAttemptCount() < 2 ? Result.retry() : Result.failure();
        }
    }
}
