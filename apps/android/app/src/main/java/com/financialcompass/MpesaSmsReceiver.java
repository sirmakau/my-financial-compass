package com.financialcompass;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

import com.financialcompass.sms.MpesaSms;
import com.financialcompass.sms.SmsQueue;

/**
 * Live M-Pesa capture. Receives SMS_RECEIVED, accepts only the MPESA sender,
 * joins multipart messages back into one body and hands the result to
 * WorkManager — which performs the network call, so the broadcast is never
 * delayed by a request.
 */
public class MpesaSmsReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) {
            return;
        }

        SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (parts == null || parts.length == 0) {
            return;
        }

        StringBuilder body = new StringBuilder();
        String sender = null;
        for (SmsMessage part : parts) {
            if (part == null) continue;
            if (sender == null && part.getOriginatingAddress() != null) {
                sender = part.getOriginatingAddress();
            }
            String text = part.getMessageBody();
            if (text != null) {
                body.append(text);
            }
        }

        String fullBody = body.toString().trim();
        if (fullBody.isEmpty() || !MpesaSms.isMpesaSender(sender)) {
            return;
        }

        SmsQueue.enqueue(context.getApplicationContext(), fullBody, sender);
    }
}
