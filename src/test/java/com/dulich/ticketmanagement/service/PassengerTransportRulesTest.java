package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.exception.BusinessException;
import java.time.LocalDate;
import java.util.ArrayList;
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
    @ParameterizedTest
    @CsvSource({"AIR,13,14", "TRAIN,9,10"})
    void soloAgeUsesTheDepartureDate(TransportType transport, int excludedAge, int eligibleAge) {
        LocalDate day = LocalDate.of(2027, 3, 15);
        var passenger = new PassengerDto();
        passenger.setBirthDate(day.minusYears(excludedAge));
        var error = assertThrows(BusinessException.class, () -> PassengerParty.validate(List.of(passenger), transport, day));
        assertTrue(error.getMessage().contains("từ đủ " + eligibleAge + " tuổi"));
        passenger.setBirthDate(day.minusYears(eligibleAge));
        assertDoesNotThrow(() -> PassengerParty.validate(List.of(passenger), transport, day));
    }
    @ParameterizedTest
    @CsvSource({"AIR,CHILD,8,3", "TRAIN,CHILD,8,3", "AIR,INFANT,1,2", "TRAIN,INFANT,1,2"})
    void eachChildMustSelectAnEligibleAdultAndSharedInfantsDoNotNeedASeat(
            TransportType transport, PassengerType type, int age, int seatCount) {
        LocalDate day = LocalDate.of(2027, 3, 15);
        var adult = new PassengerDto();
        adult.setBirthDate(day.minusYears(18));
        var teen = new PassengerDto();
        teen.setBirthDate(day.minusYears(17));
        var child = new PassengerDto();
        child.setFullName("KHACH KIEM THU");
        child.setPassengerType(type);
        child.setBirthDate(day.minusYears(age));
        var party = List.of(adult, teen, child);
        assertThrows(BusinessException.class, () -> PassengerParty.validate(party, transport, day));
        for (int index : new int[]{1, 2, 3}) {
            child.setAccompanyingPassengerIndex(index);
            assertThrows(BusinessException.class, () -> PassengerParty.validate(party, transport, day));
        }
        child.setAccompanyingPassengerIndex(0);
        assertDoesNotThrow(() -> PassengerParty.validate(party, transport, day));
        assertEquals(seatCount, PassengerParty.seatCount(party, transport));
    }
    @Test void trainBaggagePackagesAreRejectedOnServer() {
        var seat=new com.dulich.ticketmanagement.entity.TripSeat();seat.setTransportType(TransportType.TRAIN);
        assertThrows(BusinessException.class,()->BookingFare.quote(seat,PassengerType.ADULT,false,20,new com.dulich.ticketmanagement.service.strategy.TrainTicketStrategy()));
    }

    @ParameterizedTest
    @CsvSource({"1,0,true", "9,9,true", "10,0,false", "10,8,false", "8,10,false", "0,9,false", "0,0,false"})
    void appliesSeparateLimitsToPassengersAndInfants(int passengers, int infants, boolean accepted) {
        var people = new ArrayList<PassengerDto>();
        for (int index = 0; index < passengers; index++) {
            var adult = new PassengerDto();
            adult.setPassengerType(PassengerType.ADULT);
            people.add(adult);
        }
        for (int index = 0; index < infants; index++) {
            var infant = new PassengerDto();
            infant.setPassengerType(PassengerType.INFANT);
            infant.setSeparateSeat(true);
            people.add(infant);
        }
        if (accepted) {
            assertDoesNotThrow(() -> PassengerParty.validateSize(people));
        } else {
            assertThrows(BusinessException.class, () -> PassengerParty.validateSize(people));
        }
    }

    @ParameterizedTest
    @CsvSource({"STUDENT,20", "SENIOR,65"})
    void rejectsDiscontinuedTrainFaresForNewPassengersAndRecognizesLegacyAge(PassengerType type, int age) {
        LocalDate departure = LocalDate.of(2027, 3, 15);
        var passenger = new PassengerDto("TRAVELLER TEST", "012345678901", type, "01");
        passenger.setTitle(PassengerTitle.MALE);
        passenger.setBirthDate(departure.minusYears(age));
        assertTrue(PassengerDetails.matchesAge(type, passenger.getBirthDate(), departure, TransportType.TRAIN));
        assertThrows(BusinessException.class,
                () -> PassengerDetails.validate(passenger, departure, departure.minusDays(1), TransportType.TRAIN));
        passenger.setPassengerType(PassengerType.ADULT);
        assertDoesNotThrow(() -> PassengerDetails.validate(passenger, departure, departure.minusDays(1), TransportType.TRAIN));
    }
}
