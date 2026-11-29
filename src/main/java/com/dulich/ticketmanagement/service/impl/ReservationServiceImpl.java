package com.dulich.ticketmanagement.service.impl;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.AppointmentStatus;
import com.dulich.ticketmanagement.entity.enums.PaymentMethod;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.TicketRepository;
import com.dulich.ticketmanagement.repository.TransDetailRepository;
import com.dulich.ticketmanagement.service.EmailService;
import com.dulich.ticketmanagement.service.QrCodeService;
import com.dulich.ticketmanagement.service.ReservationService;
import com.dulich.ticketmanagement.service.TripInventory;
import com.dulich.ticketmanagement.service.strategy.TicketStrategy;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@Transactional(rollbackFor = Exception.class)
public class ReservationServiceImpl implements ReservationService {

    private final EntityManager entityManager;

    private static final Logger log = LoggerFactory.getLogger(ReservationServiceImpl.class);

    private final ReservationRepository reservationRepository;
    private final TicketRepository ticketRepository;
    private final TransDetailRepository transDetailRepository;
    private final TicketStrategyFactory strategyFactory;
    private final QrCodeService qrCodeService;
    private final EmailService emailService;

    @Autowired
    public ReservationServiceImpl(ReservationRepository reservationRepository,
                                  TicketRepository ticketRepository,
                                  TransDetailRepository transDetailRepository,
                                  TicketStrategyFactory strategyFactory,
                                  QrCodeService qrCodeService,
                                  EmailService emailService,
                                  EntityManager entityManager) {
        this.entityManager = entityManager;
        this.reservationRepository = reservationRepository;
        this.ticketRepository = ticketRepository;
        this.transDetailRepository = transDetailRepository;
        this.strategyFactory = strategyFactory;
        this.qrCodeService = qrCodeService;
        this.emailService = emailService;
    }

    @Override
    public Reservation createHoldReservation(ReservationRequestDto dto, User currentUser) {
        TripInventory.checkPartySize(dto.getPassengers().size());
        Ticket outbound = loadFare(dto.getTicketId());
        Ticket inbound = dto.getReturnTicketId() == null ? null : loadFare(dto.getReturnTicketId());
        if (dto.isRoundTrip() != (inbound != null) ||
                (inbound != null && !TripInventory.isReturn(outbound, inbound, dto.getReturnDate()))) {
            throw new BusinessException("Vui lòng chọn chuyến về đúng tuyến, đúng ngày và sau khi chuyến đi đến nơi.");
        }
        TicketStrategy strategy = strategyFactory.getStrategy(outbound.getTransportType());

        Reservation reservation = new Reservation();
        String datePrefix = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        String randomSuffix = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        reservation.setBookingCode("RES-" + datePrefix + "-" + randomSuffix);

        reservation.setUser(currentUser);
        reservation.setCustomerName(dto.getCustomerName().trim());
        reservation.setCustomerPhone(dto.getCustomerPhone().trim());
        reservation.setCustomerEmail(dto.getCustomerEmail().trim());
        reservation.setTransportType(outbound.getTransportType());
        reservation.setDeparturePlace(outbound.getDeparturePlace());
        reservation.setArrivalPlace(outbound.getArrivalPlace());
        reservation.setDepartureDate(outbound.getDepartureTime());
        reservation.setReturnDate(inbound == null ? null : inbound.getDepartureTime());
        reservation.setIsRoundTrip(inbound != null);
        reservation.setPassengerCount(dto.getPassengers().size());
        reservation.setStatus(ReservationStatus.CREATED);
        reservation.setHoldExpiresAt(LocalDateTime.now().plusMinutes(15));

        List<Ticket> tickets = new ArrayList<>();
        holdLeg(outbound, dto.getPassengers(), false, strategy, tickets);
        if (inbound != null) {
            holdLeg(inbound, dto.getPassengers(), true, strategy, tickets);
        }
        strategy.validateReservation(reservation, tickets);
        reservation.setTotalAmount(tickets.stream().map(Ticket::getFinalPrice).reduce(BigDecimal.ZERO, BigDecimal::add));
        tickets.forEach(ticket -> ticket.setReservation(reservation));
        reservation.setTickets(tickets);

        Reservation saved = reservationRepository.save(reservation);
        log.info("Tạo đơn giữ chỗ thành công: {} cho khách {}", saved.getBookingCode(), saved.getCustomerName());

        try {
            emailService.sendReservationHeldEmail(saved);
        } catch (Exception ex) {
            log.warn("Lỗi gửi email xác nhận giữ chỗ: {}", ex.getMessage());
        }

        return saved;
    }

    private Ticket loadFare(Long id) {
        if (id == null) throw new BusinessException("Vui lòng chọn chuyến.");
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Chuyến đã chọn không còn trong kho."));
        if (ticket.getDepartureTime() == null || !ticket.getDepartureTime().isAfter(LocalDateTime.now())) {
            throw new BusinessException("Chuyến đã khởi hành. Vui lòng chọn chuyến khác.");
        }
        return ticket;
    }

    private void holdLeg(Ticket fare, List<PassengerDto> passengers, boolean returning,
                         TicketStrategy strategy, List<Ticket> tickets) {
        List<Ticket> seats = TripInventory.seats(fare,
                ticketRepository.findByVehicleAndDepartureTime(fare.getVehicleCode(), fare.getDepartureTime()));
        for (PassengerDto passenger : passengers) {
            String number = returning ? passenger.getReturnSeatNumber() : passenger.getSeatNumber();
            Ticket seat = seats.stream().filter(t -> t.getSeatNumber().equalsIgnoreCase(number)).findFirst()
                    .orElseThrow(() -> new BusinessException("Vui lòng chọn ghế từ kho của từng chặng."));
            if (tickets.contains(seat)) {
                throw new BusinessException("Trùng lặp vị trí ghế " + number + " trong cùng chặng.");
            }
            if (seat.getStatus() != TicketStatus.AVAILABLE ||
                    ticketRepository.claimSeat(seat.getId(), TicketStatus.AVAILABLE, TicketStatus.HELD) != 1) {
                throw new BusinessException("Ghế " + number + " vừa được giữ hoặc đã bán. Vui lòng chọn lại.");
            }
            seat.setStatus(TicketStatus.HELD);
            seat.setPassengerName(passenger.getFullName().trim());
            seat.setIdCard(passenger.getIdCard());
            seat.setPassengerType(passenger.getPassengerType());
            seat.setFinalPrice(strategy.calculatePrice(seat, passenger.getPassengerType(), seat.getExtraFee()));
            tickets.add(seat);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Reservation getByBookingCode(String bookingCode) {
        Reservation reservation = reservationRepository.findByBookingCodeWithTickets(bookingCode)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn đặt vé: " + bookingCode));
        if (reservation.getTransDetails() != null) {
            reservation.getTransDetails().size(); // Khởi tạo an toàn trong phiên giao dịch Hibernate
        }
        return reservation;
    }

    @Override
    public Reservation confirmAndIssue(String bookingCode, PaymentMethod paymentMethod, String transactionRef, String note) {
        Reservation reservation = getByBookingCode(bookingCode);

        if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            return reservation;
        }

        if (reservation.getStatus() != ReservationStatus.CREATED) {
            throw new BusinessException("Đơn đặt vé ở trạng thái '" + reservation.getStatus().getDisplayName() + "' không thể thanh toán!");
        }

        if (!LocalDateTime.now().isBefore(reservation.getHoldExpiresAt())) {
            throw new BusinessException("Đơn đặt vé đã quá hạn giữ chỗ (15 phút)! Vui lòng tiến hành đặt vé mới.");
        }

        // 1. Cập nhật trạng thái đơn sang CONFIRMED
        transition(reservation, ReservationStatus.CONFIRMED);

        // 2. Phát hành mã vé điện tử & sinh ảnh QR Code cho từng vé
        String dateSuffix = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMdd"));
        int idx = 1;
        for (Ticket ticket : reservation.getTickets()) {
            ticket.setStatus(TicketStatus.ISSUED);
            String ticketCode = "ETK-" + reservation.getTransportType().name() + "-" + reservation.getBookingCode() + "-" + String.format("%03d", idx++);
            ticket.setTicketCode(ticketCode);

            // Tạo chuỗi mã hóa QR Code quét được
            String qrContent = String.format("ETICKET:%s|BOOKING:%s|PASSENGER:%s|SEAT:%s|ROUTE:%s",
                    ticketCode, reservation.getBookingCode(), ticket.getPassengerName(), ticket.getSeatNumber(), ticket.getRouteInfo());
            String qrBase64 = qrCodeService.generateBase64QrCode(qrContent, 200, 200);
            ticket.setQrCodeData(qrBase64);
        }

        // 3. Ghi nhận giao dịch vào bảng trans_details
        String payCode = "PAY-" + dateSuffix + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        TransDetail transDetail = new TransDetail(
                reservation,
                payCode,
                reservation.getTotalAmount(),
                paymentMethod != null ? paymentMethod : PaymentMethod.VNPAY,
                PaymentStatus.SUCCESS,
                transactionRef != null ? transactionRef : "REF-" + System.currentTimeMillis() % 1000000,
                note != null ? note : "Thanh toán thành công đơn đặt chỗ " + reservation.getBookingCode()
        );
        transDetailRepository.save(transDetail);
        reservation.getTransDetails().add(transDetail);

        Reservation saved = reservationRepository.save(reservation);
        log.info("Xác nhận thanh toán và phát hành vé điện tử thành công: {}", saved.getBookingCode());

        try {
            emailService.sendReservationConfirmedEmail(saved);
        } catch (Exception ex) {
            log.warn("Lỗi gửi email xác nhận vé điện tử: {}", ex.getMessage());
        }

        return saved;
    }

    @Override
    public Reservation cancelReservation(String bookingCode, String reason) {
        Reservation reservation = getByBookingCode(bookingCode);
        entityManager.refresh(reservation, LockModeType.PESSIMISTIC_WRITE);

        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            return reservation;
        }

        TicketStrategy strategy = strategyFactory.getStrategy(reservation.getTransportType());
        boolean wasConfirmed = (reservation.getStatus() == ReservationStatus.CONFIRMED);
        BigDecimal refundAmount = BigDecimal.ZERO;
        BigDecimal fee = BigDecimal.ZERO;

        if (wasConfirmed) {
            fee = strategy.calculateCancellationFee(reservation);
            refundAmount = reservation.getTotalAmount().subtract(fee);
            if (refundAmount.compareTo(BigDecimal.ZERO) < 0) {
                refundAmount = BigDecimal.ZERO;
            }
            log.info("Hủy đơn vé {}: Phí hủy áp dụng theo Strategy = {} VNĐ, Số tiền hoàn trả = {} VNĐ", bookingCode, fee, refundAmount);
        }

        transition(reservation, ReservationStatus.CANCELLED);
        if (reservation.getConsultationStatus() == AppointmentStatus.PENDING ||
                reservation.getConsultationStatus() == AppointmentStatus.CONFIRMED) {
            reservation.setConsultationStatus(AppointmentStatus.CANCELLED);
        }
        reservation.setCancelReason(reason != null ? reason : "Khách hàng yêu cầu hủy đơn");

        // Nhả lại trạng thái vé trong kho và xóa thông tin vé điện tử/hành khách
        releaseTicketsToInventory(reservation);

        // 2.1. Ghi nhận giao dịch hoàn tiền vào bảng trans_details nếu đơn trước đó đã thanh toán
        if (wasConfirmed && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
            String dateSuffix = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMdd"));
            String refundCode = "REFUND-" + dateSuffix + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            TransDetail refundTrans = new TransDetail(
                    reservation,
                    refundCode,
                    refundAmount,
                    PaymentMethod.VNPAY,
                    PaymentStatus.REFUNDED,
                    "REFUND-FEE-" + fee,
                    "Hoàn trả hủy vé: Tổng tiền " + reservation.getTotalAmount() + " đ, trừ phí phạt hủy " + fee + " đ"
            );
            transDetailRepository.save(refundTrans);
            reservation.getTransDetails().add(refundTrans);
        }

        Reservation saved = reservationRepository.save(reservation);

        try {
            emailService.sendReservationCancelledEmail(saved);
        } catch (Exception ex) {
            log.warn("Lỗi gửi email thông báo hủy vé: {}", ex.getMessage());
        }

        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reservation> getAllReservations() {
        return reservationRepository.findAllWithDetails();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reservation> getReservationsByPhone(String phone) {
        return reservationRepository.findByCustomerPhoneOrderByCreatedAtDesc(phone);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reservation> getReservationsByUserId(Long userId) {
        return reservationRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Override
    @Scheduled(fixedRate = 60000)
    public void releaseExpiredHoldReservations() {
        LocalDateTime now = LocalDateTime.now();
        List<Reservation> expiredList = reservationRepository.findExpiredReservations(ReservationStatus.CREATED, now);
        for (Reservation res : expiredList) {
            if (reservationRepository.transition(res.getId(), ReservationStatus.CREATED, ReservationStatus.EXPIRED) == 0) {
                continue;
            }
            res.setStatus(ReservationStatus.EXPIRED);
            releaseTicketsToInventory(res);
            reservationRepository.save(res);
            log.info("Tự động giải phóng đơn giữ chỗ quá hạn 15 phút: {}", res.getBookingCode());
            try {
                emailService.sendReservationCancelledEmail(res);
            } catch (Exception ex) {
                log.warn("Lỗi gửi email thông báo hủy đơn quá hạn: {}", ex.getMessage());
            }
        }
    }

    private void transition(Reservation reservation, ReservationStatus next) {
        if (reservationRepository.transition(reservation.getId(), reservation.getStatus(), next) != 1) {
            throw new BusinessException("Trạng thái đơn vừa thay đổi. Vui lòng tải lại chi tiết đơn.");
        }
        reservation.setStatus(next);
    }

    private void releaseTicketsToInventory(Reservation reservation) {
        if (reservation.getTickets() == null) {
            return;
        }
        for (Ticket ticket : reservation.getTickets()) {
            ticket.setStatus(TicketStatus.AVAILABLE);
            ticket.setReservation(null);
            ticket.setPassengerName(null);
            ticket.setIdCard(null);
            ticket.setPassengerType(com.dulich.ticketmanagement.entity.enums.PassengerType.ADULT);
            ticket.setFinalPrice(ticket.getBasePrice().add(ticket.getServiceFee()).add(ticket.getExtraFee()));
            ticket.setTicketCode(null);
            ticket.setQrCodeData(null);
            ticketRepository.save(ticket);
        }
    }
}
