package com.liroureminder.model;

public enum ScheduleType {
    INTERVAL("INTERVAL"),
    FIXED_TIMES("FIXED_TIMES"),
    SPECIFIC_DAYS("SPECIFIC_DAYS"),
    BIWEEKLY("BIWEEKLY"),
    MONTHLY("MONTHLY");

    private final String storageValue;

    ScheduleType(String storageValue) {
        this.storageValue = storageValue;
    }

    public String getStorageValue() {
        return storageValue;
    }

    public static ScheduleType fromStorageValue(String value) {
        if (value == null || value.isEmpty()) {
            return INTERVAL;
        }
        for (ScheduleType type : values()) {
            if (type.storageValue.equals(value)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Tipo de frequência desconhecido: " + value);
    }
}
