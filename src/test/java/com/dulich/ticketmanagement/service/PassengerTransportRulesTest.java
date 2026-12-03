package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.exception.BusinessException;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PassengerTransportRulesTest {
    @ParameterizedTest
    @CsvSource({"AIR,CHILD,11,true","AIR,CHILD,12,false","AIR,ADULT,12,true","AIR,STUDENT,20,false",
            "TRAIN,INFANT,5,true","TRAIN,INFANT,6,false","TRAIN,CHILD,6,true","TRAIN,CHILD,9,true",
            "TRAIN,CHILD,10,false","TRAIN,ADULT,10,true","TRAIN,SENIOR,59,false","TRAIN,SENIOR,60,true"})
    void ageBoundariesDependOnTransport(TransportType transport,PassengerType type,int age,boolean valid) {
        LocalDate day=LocalDate.of(2027,3,15);
        assertEquals(valid,PassengerDetails.matchesAge(type,day.minusYears(age),day,transport));
    }
    @Test void airInfantsMustBeAtLeastSevenDaysOld() {
        LocalDate day=LocalDate.of(2027,3,15);
        assertFalse(PassengerDetails.matchesAge(PassengerType.INFANT,day.minusDays(6),day,TransportType.AIR));
        assertTrue(PassengerDetails.matchesAge(PassengerType.INFANT,day.minusDays(7),day,TransportType.AIR));
    }
    @Test void sameBirthdayOnDepartureUsesNewAge() {
        LocalDate birth=LocalDate.of(2015,3,15);
        assertTrue(PassengerDetails.matchesAge(PassengerType.CHILD,birth,LocalDate.of(2027,3,14),TransportType.AIR));
        assertTrue(PassengerDetails.matchesAge(PassengerType.ADULT,birth,LocalDate.of(2027,3,15),TransportType.AIR));
    }
    @Test void twelveYearOldAdultFareCannotActAsAnAdultCompanion() {
        LocalDate day=LocalDate.of(2027,3,15);
        PassengerDto adult=new PassengerDto();adult.setBirthDate(day.minusYears(12));
        PassengerDto baby=new PassengerDto();baby.setBirthDate(day.minusYears(1));baby.setPassengerType(PassengerType.INFANT);baby.setAccompanyingPassengerIndex(0);
        assertThrows(BusinessException.class,()->PassengerParty.validate(List.of(adult,baby),TransportType.AIR,day));
    }
    @Test void trainBaggagePackagesAreRejectedOnServer() {
        var seat=new com.dulich.ticketmanagement.entity.TripSeat();seat.setTransportType(TransportType.TRAIN);
        assertThrows(BusinessException.class,()->BookingFare.quote(seat,PassengerType.ADULT,false,20,new com.dulich.ticketmanagement.service.strategy.TrainTicketStrategy()));
    }
}
