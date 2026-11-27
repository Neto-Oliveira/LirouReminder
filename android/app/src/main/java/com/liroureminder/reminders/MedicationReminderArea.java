package com.liroureminder.reminders;

import com.liroureminder.R;

public final class MedicationReminderArea implements ReminderArea {
    public static final MedicationReminderArea INSTANCE = new MedicationReminderArea();

    private MedicationReminderArea() {
    }

    @Override
    public String getId() {
        return "MEDICATION";
    }

    @Override
    public String getChannelId() {
        return "medication_reminders";
    }

    @Override
    public int getChannelNameRes() {
        return R.string.medication_channel_name;
    }

    @Override
    public int getChannelDescriptionRes() {
        return R.string.medication_channel_description;
    }

    @Override
    public int getSmallIconRes() {
        return R.drawable.ic_notification_medication;
    }

    @Override
    public int getAccentColorRes() {
        return R.color.cornflower;
    }

    @Override
    public int getSoundRes() {
        return R.raw.lirou_chime;
    }
}
