package com.dulich.ticketmanagement.service;

public final class BookingDiscount {
    public static final int ROUND_TRIP_RATE = 5;
    public static final int GROUP_RATE = 10;
    public static final int GROUP_MINIMUM_SEATS = 4;

    private BookingDiscount() {}

    public static int rate(boolean roundTrip, int seatCount) {
        if (seatCount >= GROUP_MINIMUM_SEATS) return GROUP_RATE;
        return roundTrip ? ROUND_TRIP_RATE : 0;
    }
}
