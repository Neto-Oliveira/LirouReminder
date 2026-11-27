package com.liroureminder.model;

public enum LogType {
    TAKEN("TAKEN"),
    SNOOZED("SNOOZED");

    private final String storageValue;

    LogType(String storageValue) {
        this.storageValue = storageValue;
    }

    public String getStorageValue() {
        return storageValue;
    }
}
