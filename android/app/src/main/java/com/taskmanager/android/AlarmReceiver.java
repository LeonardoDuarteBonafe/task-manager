package com.taskmanager.android;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class AlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        PendingResult pending = goAsync();
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                String action = intent.getAction();
                if (ReminderEngine.DUE.equals(action) || ReminderEngine.PREVIEW.equals(action)) ReminderEngine.refresh(app);
                else if (intent.getData() != null) {
                    long id = Long.parseLong(intent.getData().getLastPathSegment());
                    if (ReminderEngine.REMIND.equals(action)) ReminderEngine.remind(app, id);
                    else if (ReminderEngine.COMPLETE.equals(action)) ReminderEngine.treat(app, id, "COMPLETED");
                    else if (ReminderEngine.IGNORE.equals(action)) ReminderEngine.treat(app, id, "IGNORED");
                }
            } finally { pending.finish(); }
        }).start();
    }
}
