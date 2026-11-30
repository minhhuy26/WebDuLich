package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.PaymentRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.enums.PaymentMethod;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.repository.TransDetailRepository;
import com.dulich.ticketmanagement.service.impl.PaymentServiceImpl;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final String BOOKING_CODE = "RES-202611-0001";
    private static final BigDecimal AMOUNT = new BigDecimal("1620000");
    @Mock private TransDetailRepository payments;
    @Mock private ReservationService reservations;
    @Mock private EntityManager entityManager;
    private PaymentService service;
    private Reservation reservation;

    @BeforeEach
    void setUp() {
        service = new PaymentServiceImpl(payments, reservations, entityManager);
        reservation = new Reservation();
        reservation.setId(100L);
        reservation.setBookingCode(BOOKING_CODE);
        reservation.setStatus(ReservationStatus.CREATED);
        reservation.setTotalAmount(AMOUNT);
    }

    @Test
    void simulationUsesSelectedMethodAndTheAmountFromTheReservation() {
        when(reservations.getByBookingCode(BOOKING_CODE)).thenReturn(reservation);
        when(payments.save(any(TransDetail.class))).thenAnswer(call -> call.getArgument(0));

        TransDetail payment = service.processPayment(new PaymentRequestDto(BOOKING_CODE, PaymentMethod.BANK_TRANSFER, BigDecimal.ONE));
        assertEquals(PaymentMethod.BANK_TRANSFER, payment.getPaymentMethod());
        assertEquals(AMOUNT, payment.getAmount());
        assertEquals(PaymentStatus.SUCCESS, payment.getPaymentStatus());
        assertTrue(payment.getTransactionReference().startsWith("SIM-"));
        verify(entityManager).refresh(reservation, LockModeType.PESSIMISTIC_WRITE);
        verify(reservations).issueTickets(reservation, payment);
    }

    @Test
    void retryReturnsExistingSimulationWithoutIssuingTicketsAgain() {
        reservation.setStatus(ReservationStatus.CONFIRMED);
        TransDetail previous = new TransDetail(reservation, "PAY-TEST", AMOUNT, PaymentMethod.CASH,
                PaymentStatus.SUCCESS, "SIM-TEST", "Giao dịch mô phỏng");
        reservation.getTransDetails().add(previous);
        when(reservations.getByBookingCode(BOOKING_CODE)).thenReturn(reservation);

        assertSame(previous, service.processPayment(new PaymentRequestDto(BOOKING_CODE, PaymentMethod.CASH, AMOUNT)));
        verify(reservations, never()).issueTickets(any(), any());
        verifyNoInteractions(payments);
    }

    @Test
    void simulationDoesNotReplaceAnOldPendingGatewayAttempt() {
        reservation.getTransDetails().add(new TransDetail(reservation, "VNP100", AMOUNT, PaymentMethod.VNPAY,
                PaymentStatus.PENDING, null, null));
        when(reservations.getByBookingCode(BOOKING_CODE)).thenReturn(reservation);

        assertThrows(BusinessException.class,
                () -> service.processPayment(new PaymentRequestDto(BOOKING_CODE, PaymentMethod.VNPAY, AMOUNT)));
        verify(reservations, never()).issueTickets(any(), any());
        verifyNoInteractions(payments);
    }

    @Test
    void lookupStillReadsValidTransactionsAndRejectsUnknownCode() {
        TransDetail payment = new TransDetail(reservation, "PAY-TEST", AMOUNT, PaymentMethod.CASH,
                PaymentStatus.SUCCESS, "SIM-TEST", null);
        when(payments.findByPaymentCode("PAY-TEST")).thenReturn(Optional.of(payment));
        assertSame(payment, service.getByPaymentCode("PAY-TEST"));
        assertThrows(ResourceNotFoundException.class, () -> service.getByPaymentCode("UNKNOWN"));
    }
}
