package com.liroureminder.model;

import com.liroureminder.R;

public enum DoseUnit {
    TABLET("TABLET", R.string.unit_tablet, R.string.unit_tablets),
    CAPSULE("CAPSULE", R.string.unit_capsule, R.string.unit_capsules),
    MILLILITER("MILLILITER", R.string.unit_milliliter, R.string.unit_milliliter),
    DROPS("DROPS", R.string.unit_drops, R.string.unit_drops);

    private final String storageValue;
    private final int singularLabelRes;
    private final int pluralLabelRes;

    DoseUnit(String storageValue, int singularLabelRes, int pluralLabelRes) {
        this.storageValue = storageValue;
        this.singularLabelRes = singularLabelRes;
        this.pluralLabelRes = pluralLabelRes;
    }

    public String getStorageValue() {
        return storageValue;
    }

    public int getLabelRes(double dose) {
        return dose == 1.0d ? singularLabelRes : pluralLabelRes;
    }

    public static DoseUnit fromStorageValue(String value) {
        for (DoseUnit unit : values()) {
            if (unit.storageValue.equals(value)) {
                return unit;
            }
        }
        throw new IllegalArgumentException("Unidade de dose desconhecida: " + value);
    }
}
