package com.liroureminder.reminders;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ReminderExecution {
    public static final Object LOCK = new Object();

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "lirou-reminder");
        thread.setDaemon(true);
        return thread;
    });

    private ReminderExecution() {
    }

    public static void execute(Runnable runnable) {
        EXECUTOR.execute(runnable);
    }
}
