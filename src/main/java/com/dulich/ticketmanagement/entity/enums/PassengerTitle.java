package com.dulich.ticketmanagement.entity.enums;

public enum PassengerTitle {
    MALE("Nam"), FEMALE("Nữ");

    private final String displayName;

    PassengerTitle(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
