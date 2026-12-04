package com.dulich.ticketmanagement.entity.enums;

public enum PassengerType {
    ADULT("Người lớn"),
    CHILD("Trẻ em"),
    INFANT("Em bé"),
    SENIOR("Người cao tuổi (Giảm 15%)"),
    STUDENT("Học sinh / Sinh viên (Giảm 10%)");

    private final String displayName;

    PassengerType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String bookingLabel(TransportType transport) {
        boolean train = transport == TransportType.TRAIN;
        return switch (this) {
            case ADULT -> "Người lớn (từ " + (train ? "10" : "12") + " tuổi)";
            case CHILD -> train ? "Trẻ em (từ 6 đến dưới 10 tuổi)" : "Trẻ em (từ 2 đến dưới 12 tuổi)";
            case INFANT -> train ? "Trẻ nhỏ (dưới 6 tuổi)" : "Em bé (từ 7 ngày đến dưới 2 tuổi)";
            case SENIOR -> "Người cao tuổi (từ 60 tuổi, giảm 15%)";
            case STUDENT -> "Học sinh / Sinh viên (từ 10 tuổi, giảm 10%)";
        };
    }
}
