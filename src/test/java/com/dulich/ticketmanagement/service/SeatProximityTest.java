package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class SeatProximityTest {
    @Test
    void airNeighborsFollowRowsAndAisleIncludingBusinessWithTwoSeatsPerSide() {
        var layout = layout(TransportType.AIR, "BUSINESS", "2A", "2C", "2D", "2F", "3A", "3B", "3C", "UNKNOWN");
        assertTrue(layout.get("2A").nextTo(layout.get("2C")));
        assertTrue(layout.get("2D").nextTo(layout.get("2F")));
        assertFalse(layout.get("2C").nextTo(layout.get("2D")));
        assertFalse(layout.get("2A").nextTo(layout.get("3A")));
        assertFalse(layout.get("3A").nextTo(layout.get("3C")));
        assertNull(layout.get("UNKNOWN"));
    }

    @Test
    void trainNeighborsStayOnTheSameSideOfACoachRow() {
        var layout = layout(TransportType.TRAIN, "SOFT_SEAT", "Toa 2 - Ghế 1", "Toa 2 - Ghế 2",
                "Toa 2 - Ghế 3", "Toa 2 - Ghế 4", "Toa 2 - Ghế 5", "Toa 3 - Ghế 1");
        assertTrue(layout.get("Toa 2 - Ghế 1").nextTo(layout.get("Toa 2 - Ghế 2")));
        assertTrue(layout.get("Toa 2 - Ghế 3").nextTo(layout.get("Toa 2 - Ghế 4")));
        assertFalse(layout.get("Toa 2 - Ghế 2").nextTo(layout.get("Toa 2 - Ghế 3")));
        assertFalse(layout.get("Toa 2 - Ghế 4").nextTo(layout.get("Toa 2 - Ghế 5")));
        assertFalse(layout.get("Toa 2 - Ghế 2").nextTo(layout.get("Toa 3 - Ghế 1")));
    }

    @Test
    void berthsInTheSameCompartmentCountAsNearbyAcrossTiers() {
        var layout = layout(TransportType.TRAIN, "SLEEPER_6", "Toa 3 - Giường 1", "Toa 3 - Giường 6",
                "Toa 3 - Giường 7", "Toa 5 - Giường 1");
        assertTrue(layout.get("Toa 3 - Giường 1").nextTo(layout.get("Toa 3 - Giường 6")));
        assertFalse(layout.get("Toa 3 - Giường 6").nextTo(layout.get("Toa 3 - Giường 7")));
        assertFalse(layout.get("Toa 3 - Giường 1").nextTo(layout.get("Toa 5 - Giường 1")));
    }

    private static java.util.Map<String, SeatProximity.Position> layout(TransportType type, String fare, String... numbers) {
        return SeatProximity.layout(Arrays.stream(numbers).map(number -> {
            TripSeat seat = new TripSeat();
            seat.setTransportType(type);
            seat.setSeatClass(fare);
            seat.setSeatNumber(number);
            return seat;
        }).toList());
    }
}
