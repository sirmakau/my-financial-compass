package com.financialcompass.sms;

import android.content.Context;

import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/**
 * Queues one message for delivery. Work is named after the M-Pesa transaction
 * code, so the same transaction captured twice (live broadcast plus catch-up
 * scan, or two scans) is only delivered once while it is still pending.
 */
public final class SmsQueue {

    private SmsQueue() {}

    public static void enqueue(Context context, String body, String sender) {
        if (body == null || body.trim().isEmpty()) {
            return;
        }

        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        Data input = new Data.Builder()
                .putString(MpesaSmsWorker.INPUT_BODY, body.trim())
                .putString(MpesaSmsWorker.INPUT_SENDER, sender)
                .build();

        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(MpesaSmsWorker.class)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .setInputData(input)
                .build();

        String code = MpesaSms.transactionCode(body);
        WorkManager.getInstance(context.getApplicationContext())
                .enqueueUniqueWork(MpesaSms.workName(code, body), ExistingWorkPolicy.KEEP, request);
    }
}
