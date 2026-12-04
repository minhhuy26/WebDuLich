package com.dulich.ticketmanagement.service.impl;

import com.dulich.ticketmanagement.dto.PaymentRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.repository.TransDetailRepository;
import com.dulich.ticketmanagement.service.PaymentService;
import com.dulich.ticketmanagement.service.ReservationService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@Transactional(rollbackFor = Exception.class)
public class PaymentServiceImpl implements PaymentService {

    private final TransDetailRepository transDetailRepository;
    private final ReservationService reservationService;
    private final EntityManager entityManager;

    public PaymentServiceImpl(TransDetailRepository transDetailRepository,
                              ReservationService reservationService, EntityManager entityManager) {
        this.transDetailRepository = transDetailRepository;
        this.reservationService = reservationService;
        this.entityManager = entityManager;
    }

    @Override
    public TransDetail processPayment(PaymentRequestDto request) {
        Reservation reservation = reservationService.getByBookingCode(request.getBookingCode());
        // Refresh active ticket assignments after taking the lock shared with held-seat changes.
        entityManager.refresh(reservation, LockModeType.PESSIMISTIC_WRITE);

        boolean simulateFailure = request.isSimulateFailure();
        PaymentStatus outcome = simulateFailure ? PaymentStatus.FAILED : PaymentStatus.SUCCESS;
        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            return reservation.getTransDetails().stream()
                    .filter(payment -> payment.getPaymentStatus() == PaymentStatus.FAILED && payment.isSimulatedCheckout())
                    .findFirst().orElseThrow(() -> new BusinessException("Đơn này không còn chờ thanh toán."));
        }
        ReservationStatus finalStatus = simulateFailure ? ReservationStatus.CANCELLED : ReservationStatus.CONFIRMED;
        if (reservation.getStatus() == finalStatus) {
            return reservation.getTransDetails().stream()
                    .filter(payment -> payment.getPaymentStatus() == outcome && payment.isSimulatedCheckout())
                    .findFirst()
                    .orElseThrow(() -> new BusinessException("Đơn này không còn chờ thanh toán."));
        }
        if (reservation.getStatus() != ReservationStatus.CREATED) {
            throw new BusinessException("Đơn này không còn chờ thanh toán.");
        }
        if (request.getReviewedAmount() != null && request.getReviewedAmount().compareTo(reservation.getTotalAmount()) != 0) {
            throw new BusinessException("Tổng tiền đã thay đổi. Vui lòng kiểm tra lại trước khi thanh toán.");
        }
        if (reservation.getTransDetails().stream().anyMatch(payment ->
                payment.getPaymentStatus() == PaymentStatus.PENDING && payment.getPaymentCode().matches("VNP[0-9]+"))) {
            throw new BusinessException("Đơn có giao dịch VNPAY đang chờ đối soát. Vui lòng đặt đơn mới để mô phỏng.");
        }

        UUID reference = UUID.randomUUID();
        String date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyMMdd"));
        String paymentCode = "PAY-" + date + "-" + reference.toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String note = request.getNote() != null && !request.getNote().isBlank()
                ? request.getNote() : "Giao dịch mô phỏng";
        TransDetail payment = new TransDetail(reservation, paymentCode, reservation.getTotalAmount(),
                request.getPaymentMethod(), PaymentStatus.PENDING, "SIM-" + reference,
                simulateFailure ? "Thanh toán mô phỏng thất bại. Số tiền thu 0 đ." : note);
        if (simulateFailure) {
            reservationService.rejectPayment(reservation, payment);
        } else {
            reservationService.issueTickets(reservation, payment);
        }
        if (payment.getPaymentStatus() == PaymentStatus.PENDING) payment.setPaymentStatus(outcome);
        TransDetail saved = transDetailRepository.save(payment);
        reservation.getTransDetails().add(saved);
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public TransDetail getByPaymentCode(String paymentCode) {
        return transDetailRepository.findByPaymentCode(paymentCode)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy giao dịch thanh toán: " + paymentCode));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransDetail> getPaymentsByReservation(Long reservationId) {
        return transDetailRepository.findByReservationIdOrderByTransactionTimeDesc(reservationId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TransDetail> getAllPayments() {
        return transDetailRepository.findAllWithReservation();
    }
}
