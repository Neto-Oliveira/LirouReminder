package com.liroureminder.reminders;

public final class ModuleRequestCodes {
    private ModuleRequestCodes() {
    }

    public static int alarm(String key) {
        return key.hashCode() & 0x3fffffff;
    }

    public static int notification(String key) {
        return key.hashCode() & Integer.MAX_VALUE;
    }

    public static int action(String key, String action) {
        return (key.hashCode() * 31 + action.hashCode()) & Integer.MAX_VALUE;
    }
}
