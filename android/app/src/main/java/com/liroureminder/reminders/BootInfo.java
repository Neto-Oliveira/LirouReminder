package com.liroureminder.reminders;

import android.content.Context;
import android.provider.Settings;

public final class BootInfo {
    private BootInfo() {
    }

    public static int currentBootCount(Context context) {
        try {
            return Settings.Global.getInt(
                    context.getContentResolver(), Settings.Global.BOOT_COUNT, -1
            );
        } catch (RuntimeException exception) {
            return -1;
        }
    }
}
