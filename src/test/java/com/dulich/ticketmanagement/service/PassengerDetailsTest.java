package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.entity.enums.PassengerTitle;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.exception.BusinessException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PassengerDetailsTest {
    @ParameterizedTest
    @CsvSource({"INFANT,1,true", "INFANT,2,false", "CHILD,2,true", "CHILD,12,false", "CHILD,13,false",
            "ADULT,12,true", "ADULT,13,true", "SENIOR,59,false", "SENIOR,60,false"})
    void usesAgeAtDepartureRatherThanAtBooking(PassengerType type, int tripAge, boolean valid) {
        LocalDate departure = LocalDate.of(2027, 2, 12);
        PassengerDto passenger = new PassengerDto("Đặng Văn An", "AB123456", type, "12A");
        passenger.setTitle(PassengerTitle.MALE);
        passenger.setBirthDate(departure.minusYears(tripAge));
        Runnable check = () -> PassengerDetails.validate(passenger, departure, departure.minusDays(1));
        if (valid) {
            assertDoesNotThrow(check::run);
            assertEquals("DANG VAN AN", passenger.getFullName());
        } else {
            assertThrows(BusinessException.class, check::run);
        }
    }
}
