package com.taskmanager.android;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class SystemReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        PendingResult pending = goAsync();
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                if (Intent.ACTION_TIMEZONE_CHANGED.equals(intent.getAction())) ReminderEngine.timezoneChanged(app);
                else ReminderEngine.refresh(app);
            }
            finally { pending.finish(); }
        }).start();
    }
}
