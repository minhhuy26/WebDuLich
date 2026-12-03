package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Appointment;
import com.dulich.ticketmanagement.entity.ConsultantWorkingDay;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.AppointmentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.entity.enums.UserRole;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.repository.AppointmentRepository;
import com.dulich.ticketmanagement.repository.ConsultantWorkingDayRepository;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.UserRepository;
import com.dulich.ticketmanagement.service.impl.AppointmentServiceImpl;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Kiểm thử Nghiệp vụ đặt lịch hẹn tư vấn theo đơn vé (AppointmentService)")
class AppointmentServiceTest {

    @Mock
    private AppointmentRepository appointmentRepository;

    @Mock
    private ConsultantWorkingDayRepository workingDayRepository;

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private EmailService emailService;

    @Mock
    private jakarta.persistence.EntityManager entityManager;

    @Mock private SqlTransactionLocks locks;

    @InjectMocks
    private AppointmentServiceImpl appointmentService;

    @BeforeEach
    void setupDatabaseLock(){
       lenient().when(workingDayRepository.save(any())).thenAnswer(i->i.getArgument(0));
    }

    @Test
    void cannotScheduleConsultationOnCancelledReservation() {
        Reservation cancelled = new Reservation();
        cancelled.setStatus(ReservationStatus.CANCELLED);
        when(reservationRepository.findByBookingCode("CANCELLED")).thenReturn(Optional.of(cancelled));
        assertThrows(BusinessException.class, () -> appointmentService.scheduleConsultation("CANCELLED", workingSlot(), null));
        verify(reservationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Đăng ký hẹn tư vấn sau khi đặt vé: Lưu thông tin tư vấn vào DonDatCho và trạng thái PENDING")
    void testScheduleConsultation() {
        Reservation reservation = new Reservation();
        reservation.setId(1L);
        reservation.setBookingCode("RES-202611-0001");
        reservation.setCustomerName("Lê Hoàng Long");
        reservation.setCustomerPhone("0988776655");
        reservation.setCustomerEmail("long.le@gmail.com");
        reservation.setTransportType(TransportType.AIR);
        reservation.setStatus(ReservationStatus.CONFIRMED);

        LocalDateTime validDate = workingSlot();

        when(userRepository.findByRole(UserRole.ROLE_OPERATOR)).thenReturn(List.of(operator(3L)));
        when(reservationRepository.findByBookingCode("RES-202611-0001")).thenReturn(Optional.of(reservation));
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(i -> i.getArgument(0));

        Reservation result = appointmentService.scheduleConsultation("RES-202611-0001", validDate, "Tư vấn nâng hạng ghế");

        assertNotNull(result);
        assertTrue(result.getHasConsultation());
        assertEquals(AppointmentStatus.PENDING, result.getConsultationStatus());
        assertEquals("Tư vấn nâng hạng ghế", result.getConsultationNotes());
        verify(reservationRepository, times(1)).save(any(Reservation.class));
    }

    @Test
    void standaloneSkipsDayOffAndConsultantWithOverlappingLinkedAppointment() {
        LocalDateTime slot = workingSlot();
        LocalDateTime startOfDay = slot.toLocalDate().atStartOfDay();
        when(userRepository.findByRole(UserRole.ROLE_OPERATOR)).thenReturn(List.of(operator(3L), operator(2L), operator(1L)));
        ConsultantWorkingDay dayOff = new ConsultantWorkingDay(operator(1L), slot.toLocalDate());
        when(workingDayRepository.findByOperatorIdAndDate(1L, slot.toLocalDate())).thenReturn(Optional.of(dayOff));
        when(appointmentRepository.findActiveTimes(2L, 0L, 0L, startOfDay, startOfDay.plusDays(1)))
                .thenReturn(List.of(slot.minusMinutes(15)));
        when(appointmentRepository.save(any(Appointment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Appointment saved = appointmentService.scheduleStandalone(form(slot));

        assertNull(saved.getBookingCode());
        assertTrue(saved.getAppointmentCode().startsWith("APPT-"));
        assertEquals("0901234567", saved.getPhone());
        assertEquals(AppointmentStatus.PENDING, saved.getStatus());
        assertEquals(3L, saved.getAssignedOperator().getId());
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void standaloneEnforcesDailyLimitAcrossBothKindsOfAppointment() {
        LocalDateTime slot = workingSlot();
        LocalDateTime startOfDay = slot.toLocalDate().atStartOfDay();
        when(appointmentRepository.countByPreferredDateGreaterThanEqualAndPreferredDateLessThanAndStatusNot(
                startOfDay, startOfDay.plusDays(1), AppointmentStatus.CANCELLED)).thenReturn(20L);

        BusinessException failure = assertThrows(BusinessException.class, () -> appointmentService.scheduleStandalone(form(slot)));

        assertTrue(failure.getMessage().contains("20 lượt"));
        assertTrue(appointmentService.availableSlots(slot.toLocalDate(), null).times().isEmpty());
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void availabilityHonorsShiftEdgesDaysOffAndOverlappingAppointments() {
        LocalDateTime slot = workingSlot();
        var date = slot.toLocalDate();
        User off = operator(1L);
        User working = operator(2L);
        when(userRepository.findByRole(UserRole.ROLE_OPERATOR)).thenReturn(List.of(off, working));
        when(workingDayRepository.findByOperatorIdAndDate(1L, date)).thenReturn(Optional.of(new ConsultantWorkingDay(off, date)));
        var shift = new ConsultantWorkingDay(working, date);
        shift.setHours(LocalTime.of(9, 15), LocalTime.of(11, 30));
        when(workingDayRepository.findByOperatorIdAndDate(2L, date)).thenReturn(Optional.of(shift));
        when(appointmentRepository.findActiveTimes(2L, 0L, 0L, date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(slot.plusMinutes(15)));

        assertEquals(List.of("09:30", "11:00"), appointmentService.availableSlots(date, null).times());
        verify(appointmentRepository, never()).save(any());
    }

    @Test
    void staffCannotCompleteFutureLinkedConsultation() {
        Reservation reservation = linkedConsultation(AppointmentStatus.CONFIRMED);
        when(reservationRepository.findById(1L)).thenReturn(Optional.of(reservation));

        assertThrows(BusinessException.class, () -> appointmentService.updateStatus(1L, AppointmentStatus.COMPLETED, null));

        assertEquals(AppointmentStatus.CONFIRMED, reservation.getConsultationStatus());
        verify(reservationRepository, never()).save(any());
    }

    @Test
    void staffCannotReactivateTerminalLinkedConsultation() {
        Reservation reservation = linkedConsultation(AppointmentStatus.CANCELLED);
        when(reservationRepository.findById(1L)).thenReturn(Optional.of(reservation));

        assertThrows(BusinessException.class, () -> appointmentService.updateStatus(1L, AppointmentStatus.PENDING, null));

        assertEquals(AppointmentStatus.CANCELLED, reservation.getConsultationStatus());
        verify(reservationRepository, never()).save(any());
    }

    private Reservation linkedConsultation(AppointmentStatus status) {
        Reservation reservation = new Reservation();
        reservation.setId(1L);
        reservation.setStatus(ReservationStatus.CONFIRMED);
        reservation.setHasConsultation(true);
        reservation.setConsultationDate(workingSlot());
        reservation.setConsultationStatus(status);
        return reservation;
    }

    private Appointment form(LocalDateTime slot) {
        Appointment appointment = new Appointment();
        appointment.setCustomerName("Khách kiểm thử");
        appointment.setPhone("090 123 4567");
        appointment.setPreferredDate(slot);
        return appointment;
    }

    private User operator(long id) {
        User operator = new User();
        operator.setId(id);
        operator.setRole(UserRole.ROLE_OPERATOR);
        return operator;
    }

    private LocalDateTime workingSlot() {
        LocalDateTime slot = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalDate().plusDays(2).atTime(10, 0);
        return slot.getDayOfWeek() == DayOfWeek.SUNDAY ? slot.plusDays(1) : slot;
    }
}
