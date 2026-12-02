package com.dulich.ticketmanagement.service.impl;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.entity.FarePolicy;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.AppointmentStatus;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.PaymentMethod;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.TicketRepository;
import com.dulich.ticketmanagement.repository.TransDetailRepository;
import com.dulich.ticketmanagement.service.EmailService;
import com.dulich.ticketmanagement.service.FareAvailability;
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
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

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
    private final FareAvailability fareAvailability;

    @Autowired
    public ReservationServiceImpl(ReservationRepository reservationRepository,
                                  TicketRepository ticketRepository,
                                  TransDetailRepository transDetailRepository,
                                  TicketStrategyFactory strategyFactory,
                                  QrCodeService qrCodeService,
                                  EmailService emailService,
                                  EntityManager entityManager, FareAvailability fareAvailability) {
        this.entityManager = entityManager;
        this.reservationRepository = reservationRepository;
        this.ticketRepository = ticketRepository;
        this.transDetailRepository = transDetailRepository;
        this.strategyFactory = strategyFactory;
        this.qrCodeService = qrCodeService;
        this.emailService = emailService;
        this.fareAvailability = fareAvailability;
    }

    @Override
    public Reservation createHoldReservation(ReservationRequestDto dto, User currentUser) {
        String phone = dto.getCustomerPhone();
        if (phone == null || !phone.matches(ReservationRequestDto.PHONE_FORMAT)) {
            throw new BusinessException(ReservationRequestDto.PHONE_FORMAT_ERROR);
        }
        TripInventory.checkPartySize(dto.getPassengers().size());
        Ticket outbound = loadFare(dto.getTicketId());
        Ticket inbound = dto.getReturnTicketId() == null ? null : loadFare(dto.getReturnTicketId());
        List<Ticket> outboundSeats = lockInventory(outbound);
        List<Ticket> inboundSeats = inbound == null ? List.of() : lockInventory(inbound);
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
        reservation.setCustomerPhone(phone);
        reservation.setCustomerEmail(dto.getCustomerEmail().trim());
        reservation.setTransportType(outbound.getTransportType());
        reservation.setDeparturePlace(outbound.getDeparturePlace());
        reservation.setArrivalPlace(outbound.getArrivalPlace());
        reservation.setDepartureDate(outbound.getEffectiveDepartureTime());
        reservation.setReturnDate(inbound == null ? null : inbound.getEffectiveDepartureTime());
        reservation.setIsRoundTrip(inbound != null);
        reservation.setPassengerCount(dto.getPassengers().size());
        reservation.setStatus(ReservationStatus.CREATED);
        reservation.setHoldExpiresAt(LocalDateTime.now().plusMinutes(15));
        reservation.setHoldExpiresAt(reservation.getPaymentDeadline());

        List<Ticket> tickets = new ArrayList<>();
        holdLeg(outbound, outboundSeats, dto.getPassengers(), false, strategy, tickets);
        if (inbound != null) {
            if (inbound.getTransportType() == TransportType.TRAIN
                    && inbound.getEffectiveDepartureTime().isBefore(LocalDateTime.now().plusMinutes(30))) {
                throw new BusinessException("Chiều về tàu hỏa cần đặt trước giờ chạy ít nhất 30 phút.");
            }
            holdLeg(inbound, inboundSeats, dto.getPassengers(), true, strategy, tickets);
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
        if (ticket.getEffectiveDepartureTime() == null || !ticket.getEffectiveDepartureTime().isAfter(LocalDateTime.now())) {
            throw new BusinessException("Chuyến đã khởi hành. Vui lòng chọn chuyến khác.");
        }
        return ticket;
    }

    private List<Ticket> lockInventory(Ticket fare) {
        List<Ticket> trip = ticketRepository.lockTripSeats(fare);
        entityManager.refresh(fare);
        if (!fare.getEffectiveDepartureTime().isAfter(LocalDateTime.now()) || trip.isEmpty()) {
            throw new BusinessException("Chuyến đã khởi hành hoặc không còn trong kho.");
        }
        return TripInventory.canonicalSeats(trip);
    }

    private void checkAdvanceSale(Ticket fare, List<Ticket> trip, int passengers, TicketStrategy strategy) {
        if (fare.getTransportType() != TransportType.AIR) {
            return;
        }
        FarePolicy rules = strategy.rules();
        long committed = trip.stream().filter(seat -> seat.getStatus() != TicketStatus.AVAILABLE).count();
        if (!rules.hasAdvanceCapacity(fare.getEffectiveDepartureTime(), LocalDateTime.now(), committed, passengers)) {
            throw new BusinessException("Chuyến bay không còn đủ chỗ trong đợt mở bán sớm. Vui lòng chọn chuyến khác.");
        }
    }

    private void holdLeg(Ticket fare, List<Ticket> trip, List<PassengerDto> passengers, boolean returning,
                         TicketStrategy strategy, List<Ticket> tickets) {
        checkAdvanceSale(fare, trip, passengers.size(), strategy);
        List<Ticket> seats = TripInventory.seats(fare, trip);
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
            applyFare(seat, strategy);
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
    public void issueTickets(Reservation reservation, TransDetail payment) {
        requirePayableHold(reservation, payment);
        if (reservation.hasScheduleConflict()) {
            throw new BusinessException("Giờ chuyến đã đổi và không còn khớp với chiều về. Vui lòng đặt lại chuyến.");
        }
        transition(reservation, ReservationStatus.CONFIRMED);
        int idx = 1;
        for (Ticket ticket : reservation.getTickets()) {
            String ticketCode = "ETK-" + reservation.getTransportType().name() + "-" + reservation.getBookingCode() + "-" + String.format("%03d", idx++);
            issueTicket(reservation, ticket, ticketCode);
        }
        sendTicketConfirmation(reservation);
    }

    @Override
    public void rejectPayment(Reservation reservation, TransDetail payment) {
        requirePayableHold(reservation, payment);
        cancelAndRelease(reservation, "Thanh toán mô phỏng thất bại");
    }

    private void requirePayableHold(Reservation reservation, TransDetail payment) {
        if (!reservation.getId().equals(payment.getReservation().getId())
                || payment.getPaymentStatus() != PaymentStatus.PENDING
                || payment.getPaymentMethod() == null
                || reservation.getStatus() != ReservationStatus.CREATED) {
            throw new BusinessException("Đơn hoặc giao dịch không còn chờ xác nhận.");
        }
        LocalDateTime deadline = reservation.getPaymentDeadline();
        if (deadline == null || !LocalDateTime.now().isBefore(deadline)
                || reservation.getTickets().isEmpty()
                || reservation.getTickets().stream().anyMatch(ticket -> ticket.getStatus() != TicketStatus.HELD)) {
            throw new BusinessException("Đơn không còn ghế được giữ để xử lý thanh toán.");
        }
    }

    private void issueTicket(Reservation reservation, Ticket ticket, String ticketCode) {
        ticket.setStatus(TicketStatus.ISSUED);
        ticket.setTicketCode(ticketCode);
        String qrContent = String.format("ETICKET:%s|BOOKING:%s|PASSENGER:%s|SEAT:%s|ROUTE:%s",
                ticketCode, reservation.getBookingCode(), ticket.getPassengerName(), ticket.getSeatNumber(), ticket.getRouteInfo());
        ticket.setQrCodeData(qrCodeService.generateBase64QrCode(qrContent, 200, 200));
    }

    private void applyFare(Ticket seat, TicketStrategy strategy) {
        seat.setServiceFee(seat.getPassengerType() == PassengerType.INFANT && seat.getTransportType() == TransportType.AIR
                ? BigDecimal.ZERO : strategy.rules().getServiceFee());
        seat.setFinalPrice(strategy.calculatePrice(seat, seat.getPassengerType(), seat.getExtraFee()));
    }

    private void sendTicketConfirmation(Reservation reservation) {
        Runnable send = () -> {
            log.info("Xác nhận thanh toán và phát hành vé điện tử thành công: {}", reservation.getBookingCode());
            try {
                emailService.sendReservationConfirmedEmail(reservation);
            } catch (Exception ex) {
                log.warn("Lỗi gửi email xác nhận vé điện tử: {}", ex.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            send.run();
                        }
                    });
        } else {
            send.run();
        }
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

        cancelAndRelease(reservation, reason != null ? reason : "Khách hàng yêu cầu hủy đơn");

        // 2.1. Ghi nhận giao dịch hoàn tiền vào bảng trans_details nếu đơn trước đó đã thanh toán
        if (wasConfirmed && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
            var simulatedCheckout = reservation.getTransDetails().stream()
                    .filter(payment -> payment.getPaymentStatus() == PaymentStatus.SUCCESS && payment.isSimulatedCheckout())
                    .findFirst();
            boolean demoPayment = simulatedCheckout.isPresent();
            boolean sandboxPayment = reservation.getTransDetails().stream()
                    .anyMatch(payment -> payment.getPaymentStatus() == PaymentStatus.SUCCESS
                            && payment.getPaymentCode().matches("VNP[0-9]+"));
            String dateSuffix = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMdd"));
            String refundPrefix = demoPayment ? TransDetail.DEMO_CODE_PREFIX + "REFUND-" : "REFUND-";
            String refundCode = refundPrefix + dateSuffix + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            TransDetail refundTrans = new TransDetail(
                    reservation,
                    refundCode,
                    refundAmount,
                    simulatedCheckout.map(TransDetail::getPaymentMethod).orElse(PaymentMethod.VNPAY),
                    sandboxPayment ? PaymentStatus.PENDING : PaymentStatus.REFUNDED,
                    "REFUND-FEE-" + fee,
                    sandboxPayment
                            ? "Yêu cầu hoàn tiền VNPAY Sandbox. Cần đối soát và hoàn tiền thủ công."
                            : (demoPayment ? "Hoàn tiền giả lập: " : "Hoàn trả hủy vé: ")
                                    + "Tổng tiền " + reservation.getTotalAmount() + " đ, trừ phí phạt hủy " + fee + " đ"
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

    private void cancelAndRelease(Reservation reservation, String reason) {
        transition(reservation, ReservationStatus.CANCELLED);
        if (reservation.getConsultationStatus() == AppointmentStatus.PENDING
                || reservation.getConsultationStatus() == AppointmentStatus.CONFIRMED) {
            reservation.setConsultationStatus(AppointmentStatus.CANCELLED);
        }
        reservation.setCancelReason(reason);
        releaseTicketsToInventory(reservation);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Ticket> exchangeOptions(String bookingCode, boolean returning) {
        Reservation reservation = getByBookingCode(bookingCode);
        List<Ticket> oldSeats = exchangeLeg(reservation, returning);
        List<Ticket> inventory = ticketRepository.findAvailableSeats(reservation.getTransportType()).stream()
                .filter(fare -> isReplacement(reservation, returning, oldSeats.get(0), fare)).toList();
        return fareAvailability.availableFares(inventory, oldSeats.size());
    }

    @Override
    @Transactional(readOnly = true)
    public ExchangeQuote quoteExchange(String bookingCode, boolean returning, long replacementId) {
        Reservation reservation = getByBookingCode(bookingCode);
        List<Ticket> oldSeats = exchangeLeg(reservation, returning);
        Ticket fare = loadFare(replacementId);
        List<Ticket> trip = ticketRepository.findByVehicleAndDepartureTime(fare.getVehicleCode(), fare.getDepartureTime())
                .stream().filter(seat -> TripInventory.sameTrip(fare, seat)).toList();
        return planExchange(reservation, returning, oldSeats, fare, trip).quote();
    }

    @Override
    public ExchangeQuote exchangeTickets(String bookingCode, boolean returning, long replacementId,
                                         long previousSeatId, BigDecimal quotedAdjustment) {
        Reservation reservation = reservationRepository.lockByBookingCode(bookingCode)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn đặt vé: " + bookingCode));
        entityManager.refresh(reservation);
        List<Ticket> oldSeats = exchangeLeg(reservation, returning);
        if (oldSeats.get(0).getId() != previousSeatId) {
            throw new BusinessException("Chặng này đã được đổi. Vui lòng tải lại đơn.");
        }
        Ticket fare = loadFare(replacementId);
        ExchangePlan plan = planExchange(reservation, returning, oldSeats, fare, lockInventory(fare));
        ExchangeQuote quote = plan.quote();
        if (quotedAdjustment.compareTo(quote.adjustment()) != 0) {
            throw new BusinessException("Giá hoặc phí đổi vừa thay đổi. Vui lòng xem lại số tiền trước khi xác nhận.");
        }
        TicketStrategy strategy = strategyFactory.getStrategy(reservation.getTransportType());
        for (int i = 0; i < oldSeats.size(); i++) {
            Ticket old = oldSeats.get(i);
            Ticket replacement = plan.seats().get(i);
            replacement.setPassengerName(old.getPassengerName());
            replacement.setPassengerType(old.getPassengerType());
            replacement.setIdCard(old.getIdCard());
            applyFare(replacement, strategy);
            reservation.getTickets().remove(old);
            releaseSeat(old);
            reservation.addTicket(replacement);
            issueTicket(reservation, replacement, "ETK-" + UUID.randomUUID());
        }
        reservation.setTotalAmount(ticketTotal(reservation.getTickets()));
        if (returning) {
            reservation.setReturnDate(fare.getEffectiveDepartureTime());
        } else {
            reservation.setDepartureDate(fare.getEffectiveDepartureTime());
        }
        recordExchange(reservation, quote);
        sendTicketConfirmation(reservation);
        return quote;
    }

    private List<Ticket> exchangeLeg(Reservation reservation, boolean returning) {
        if (reservation.getStatus() != ReservationStatus.CONFIRMED
                || reservation.getTransDetails().stream().anyMatch(payment ->
                        payment.getPaymentStatus() == PaymentStatus.SUCCESS && payment.getPaymentCode().matches("VNP[0-9]+"))) {
            throw new BusinessException("Chỉ đổi được vé đã xuất trong luồng thanh toán mô phỏng.");
        }
        List<Ticket> seats = reservation.getTickets().stream().filter(ticket -> reservation.isReturnTicket(ticket) == returning)
                .sorted(java.util.Comparator.comparing(Ticket::getId)).toList();
        if (seats.isEmpty() || seats.stream().anyMatch(ticket -> ticket.getStatus() != TicketStatus.ISSUED ||
                !ticket.getEffectiveDepartureTime().isAfter(LocalDateTime.now()))) {
            throw new BusinessException("Chặng đã khởi hành hoặc chưa có vé xuất để đổi.");
        }
        return seats;
    }

    private boolean isReplacement(Reservation reservation, boolean returning, Ticket old, Ticket fare) {
        if (!TripInventory.sameRoute(old, fare) || TripInventory.sameTrip(old, fare)) {
            return false;
        }
        if (!TripInventory.canBookAt(fare, LocalDateTime.now())) {
            return false;
        }
        return reservation.getTickets().stream().filter(ticket -> reservation.isReturnTicket(ticket) != returning)
                .allMatch(other -> returning ? fare.getEffectiveDepartureTime().isAfter(other.getEffectiveArrivalTime())
                        : other.getEffectiveDepartureTime().isAfter(fare.getEffectiveArrivalTime()));
    }

    private ExchangePlan planExchange(Reservation reservation, boolean returning, List<Ticket> oldSeats,
                                      Ticket fare, List<Ticket> trip) {
        Ticket old = oldSeats.get(0);
        if (!isReplacement(reservation, returning, old, fare)) {
            throw new BusinessException("Chọn chuyến khác cùng tuyến, đủ thời gian và phù hợp với chặng còn lại.");
        }
        TicketStrategy strategy = strategyFactory.getStrategy(reservation.getTransportType());
        checkAdvanceSale(fare, trip, oldSeats.size(), strategy);
        List<Ticket> seats = TripInventory.available(TripInventory.seats(fare, trip)).stream().limit(oldSeats.size()).toList();
        if (seats.size() != oldSeats.size()) {
            throw new BusinessException("Chuyến mới không còn đủ ghế cùng hạng.");
        }
        BigDecimal oldFare = ticketTotal(oldSeats);
        BigDecimal newFare = BigDecimal.ZERO;
        for (int i = 0; i < seats.size(); i++) {
            Ticket seat = seats.get(i);
            newFare = newFare.add(strategy.calculatePrice(seat, oldSeats.get(i).getPassengerType(), seat.getExtraFee()));
        }
        BigDecimal fee = strategy.rules().exchangeFee(oldFare);
        return new ExchangePlan(seats, new ExchangeQuote(fare, old.getId(), oldFare, newFare, fee,
                newFare.subtract(oldFare).add(fee)));
    }

    private BigDecimal ticketTotal(List<Ticket> seats) {
        return seats.stream().map(Ticket::getFinalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void recordExchange(Reservation reservation, ExchangeQuote quote) {
        BigDecimal adjustment = quote.adjustment();
        if (adjustment.signum() == 0) {
            return;
        }
        UUID reference = UUID.randomUUID();
        PaymentStatus status = adjustment.signum() > 0 ? PaymentStatus.SUCCESS : PaymentStatus.REFUNDED;
        TransDetail transaction = new TransDetail(reservation, TransDetail.EXCHANGE_CODE_PREFIX + reference, adjustment.abs(),
                PaymentMethod.CASH, status, "SIM-" + reference, "Đổi vé mô phỏng, phí đổi " + quote.fee() + " đ");
        reservation.addTransDetail(transDetailRepository.save(transaction));
    }

    private record ExchangePlan(List<Ticket> seats, ExchangeQuote quote) {}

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
            if (reservationRepository.transition(res.getId(), ReservationStatus.CREATED, ReservationStatus.CANCELLED) == 0) {
                continue;
            }
            res.setStatus(ReservationStatus.CANCELLED);
            res.setCancelReason("Hết hạn giữ chỗ");
            if (res.getConsultationStatus() == AppointmentStatus.PENDING ||
                    res.getConsultationStatus() == AppointmentStatus.CONFIRMED) {
                res.setConsultationStatus(AppointmentStatus.CANCELLED);
            }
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
        reservation.getTickets().forEach(this::releaseSeat);
    }

    private void releaseSeat(Ticket ticket) {
        ticket.setStatus(TicketStatus.AVAILABLE);
        ticket.setReservation(null);
        ticket.setPassengerName(null);
        ticket.setIdCard(null);
        ticket.setPassengerType(PassengerType.ADULT);
        ticket.setFinalPrice(ticket.getBasePrice().add(ticket.getServiceFee()).add(ticket.getExtraFee()));
        ticket.setTicketCode(null);
        ticket.setQrCodeData(null);
        ticketRepository.save(ticket);
    }
}
