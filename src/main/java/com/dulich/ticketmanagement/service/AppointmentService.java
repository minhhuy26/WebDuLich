package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Appointment;
import com.dulich.ticketmanagement.entity.ConsultantWorkingDay;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.enums.AppointmentStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public interface AppointmentService {

    Reservation scheduleConsultation(String bookingCode, LocalDateTime preferredDate, String notes);

    Reservation updateStatus(Long reservationId, AppointmentStatus status, Long operatorId);

    List<Reservation> findAll();

    List<Reservation> findByPhone(String phone);

    Reservation findByBookingCode(String bookingCode);

    Appointment scheduleStandalone(Appointment appointment);

    Availability availableSlots(LocalDate date, Reservation reservation);

    record Availability(List<String> times, String message) {}

    Appointment findStandaloneByCode(String code);

    List<Appointment> findStandalone(String phone);

    void updateStandaloneStatus(Long id, AppointmentStatus status, Long operatorId);

    void setWorkingDay(long operatorId, LocalDate date, boolean dayOff, LocalTime start, LocalTime end);

    List<ConsultantWorkingDay> findUpcomingWorkingDays();

    long count();

    long countPending();
}
