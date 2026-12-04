package com.dulich.ticketmanagement.service.impl;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.BookingPassenger;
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
import com.dulich.ticketmanagement.repository.TripSeatRepository;
import com.dulich.ticketmanagement.service.TravelDates;
import com.dulich.ticketmanagement.repository.TransDetailRepository;
import com.dulich.ticketmanagement.service.BookingActions;
import com.dulich.ticketmanagement.service.CancellationQuote;
import com.dulich.ticketmanagement.service.EmailService;
import com.dulich.ticketmanagement.service.BookingFare;
import com.dulich.ticketmanagement.service.FareAvailability;
import com.dulich.ticketmanagement.service.QrCodeService;
import com.dulich.ticketmanagement.service.PassengerDetails;
import com.dulich.ticketmanagement.service.PassengerParty;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional(rollbackFor = Exception.class)
public class ReservationServiceImpl implements ReservationService {

    private final EntityManager entityManager;

    private static final Logger log = LoggerFactory.getLogger(ReservationServiceImpl.class);

    private final ReservationRepository reservationRepository;
    private final TripSeatRepository ticketRepository;
    private final TravelDates travelDates;
    private final TransDetailRepository transDetailRepository;
    private final TicketStrategyFactory strategyFactory;
    private final QrCodeService qrCodeService;
    private final EmailService emailService;
    private final FareAvailability fareAvailability;
    private final com.dulich.ticketmanagement.service.SqlTransactionLocks transactionLocks;

    @Autowired
    public ReservationServiceImpl(ReservationRepository reservationRepository,
                                  TripSeatRepository ticketRepository,
                                  TransDetailRepository transDetailRepository,
                                  TicketStrategyFactory strategyFactory,
                                  QrCodeService qrCodeService,
                                  EmailService emailService,
                                  EntityManager entityManager, FareAvailability fareAvailability,
                                  com.dulich.ticketmanagement.service.SqlTransactionLocks transactionLocks, TravelDates travelDates) {
        this.transactionLocks=transactionLocks;
        this.entityManager = entityManager;
        this.reservationRepository = reservationRepository;
        this.ticketRepository = ticketRepository;
        this.travelDates = travelDates;
        this.transDetailRepository = transDetailRepository;
        this.strategyFactory = strategyFactory;
        this.qrCodeService = qrCodeService;
        this.emailService = emailService;
        this.fareAvailability = fareAvailability;
    }

    @Override
    public Reservation createHoldReservation(ReservationRequestDto dto, User currentUser) {
        if(currentUser==null || currentUser.getId()==null)
            throw new BusinessException("Vui lòng đăng nhập để đặt vé.");
        if(dto.getRequestKey()==null || !dto.getRequestKey().matches("[a-f0-9\\-]{36}"))
            throw new BusinessException("Phiên đặt vé không hợp lệ. Vui lòng mở lại form.");
        String fingerprint=com.dulich.ticketmanagement.service.BookingRequestIdentity.fingerprint(dto);
        transactionLocks.acquire("booking:"+currentUser.getId()+":"+dto.getRequestKey());
        var previous=reservationRepository.findByUserIdAndRequestKey(currentUser.getId(),dto.getRequestKey());
        if(previous.isPresent()) {
            if(!fingerprint.equals(previous.get().getRequestFingerprint()))
                throw new BusinessException("Yêu cầu này đã tạo đơn. Vui lòng mở đơn cũ hoặc bắt đầu lượt đặt mới.");
            return previous.get();
        }
        String phone = dto.getCustomerPhone();
        if (phone == null || !phone.matches(ReservationRequestDto.PHONE_FORMAT)) {
            throw new BusinessException(ReservationRequestDto.PHONE_FORMAT_ERROR);
        }
        TripInventory.checkPartySize(dto.getPassengers().size());
        TripSeat outbound = loadFare(dto.getTicketId());
        LocalDate departureDay = outbound.getEffectiveDepartureTime().toLocalDate();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        if (dto.isBookerIsPassenger()) dto.getPassengers().get(0).setFullName(dto.getCustomerName());
        dto.getPassengers().forEach(passenger -> PassengerDetails.validate(passenger, departureDay, today, outbound.getTransportType()));
        PassengerParty.validate(dto.getPassengers(),outbound.getTransportType(),departureDay);
        TripSeat inbound = dto.getReturnTicketId() == null ? null : loadFare(dto.getReturnTicketId());
        verifyFareSelection(outbound, dto.getTripId(), dto.getSeatClass());
        verifyFareSelection(inbound, dto.getReturnTripId(), dto.getReturnSeatClass());
        List<TripSeat> outboundSeats = lockInventory(outbound);
        List<TripSeat> inboundSeats = inbound == null ? List.of() : lockInventory(inbound);
        if (dto.isRoundTrip() != (inbound != null) ||
                (inbound != null && !TripInventory.isReturn(outbound, inbound, dto.getReturnDate()))) {
            throw new BusinessException("Vui lòng chọn chuyến về đúng tuyến, đúng ngày và sau khi chuyến đi đến nơi.");
        }
        if (inbound != null && dto.getPassengers().stream().anyMatch(passenger -> !PassengerDetails.matchesAge(
                passenger.getPassengerType(), passenger.getBirthDate(), inbound.getEffectiveDepartureTime().toLocalDate(),outbound.getTransportType()))) {
            throw new BusinessException("Đối tượng hành khách thay đổi ở chiều về do ngày sinh. Vui lòng đặt từng chiều riêng.");
        }
        TicketStrategy strategy = strategyFactory.getStrategy(outbound.getTransportType());

        Reservation reservation = new Reservation();
        reservation.setRequestKey(dto.getRequestKey());
        reservation.setRequestFingerprint(fingerprint);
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

        List<SeatHold> selections = new ArrayList<>();
        planLeg(outbound, outboundSeats, dto.getPassengers(), false, dto.getTripId() != null, strategy, selections);
        if (inbound != null) {
            planLeg(inbound, inboundSeats, dto.getPassengers(), true, dto.getReturnTripId() != null, strategy, selections);
        }
        BigDecimal total = selections.stream().map(selection -> selection.fare().total()).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (dto.getQuotedTotal() == null || total.compareTo(dto.getQuotedTotal()) != 0) {
            throw new com.dulich.ticketmanagement.exception.BookingQuoteChangedException();
        }
        var people = new java.util.IdentityHashMap<PassengerDto,BookingPassenger>();
        for(var person:dto.getPassengers()){
            BookingPassenger p=new BookingPassenger();p.setFullName(person.getFullName());p.setIdCard(person.getIdCard());
            p.setBirthDate(person.getBirthDate());p.setTitle(person.getTitle());p.setPassengerType(person.getPassengerType());people.put(person,p);
        }
        List<Ticket> tickets=new ArrayList<>();
        for(SeatHold selection:selections) {
            Ticket ticket=claimSeat(selection);ticket.setPassenger(people.get(selection.passenger()));
            if(selection.companion()!=null) ticket.setAccompanyingTicket(tickets.stream().filter(t->
                    t.getPassenger()==people.get(selection.companion()) && t.getReturning()==selection.returning()).findFirst().orElseThrow());
            tickets.add(ticket);
        }
        strategy.validateReservation(reservation, tickets);
        reservation.setTotalAmount(total);
        var passengerOrder=dto.getPassengers().stream().map(people::get).toList();
        tickets.sort(java.util.Comparator.comparingInt(ticket->passengerOrder.indexOf(ticket.getPassenger())));
        tickets.forEach(ticket -> ticket.setReservation(reservation));
        reservation.setTickets(tickets);

        Reservation saved = reservationRepository.save(reservation);
        var accompanied = dto.getPassengers().stream().filter(passenger ->
                PassengerParty.requiresCompanion(passenger, outbound.getTransportType(), departureDay)).toList();
        if (!accompanied.isEmpty()) {
            // Insert the whole group before linking passengers, since a child can be listed first.
            reservationRepository.flush();
            for (PassengerDto passenger : accompanied) {
                BookingPassenger companion = passengerOrder.get(passenger.getAccompanyingPassengerIndex());
                people.get(passenger).setAccompanyingPassengerSequence(companion.getSequence());
            }
        }
        log.info("Tạo đơn giữ chỗ thành công: {} cho khách {}", saved.getBookingCode(), saved.getCustomerName());

        Runnable notify=()->{try {emailService.sendReservationHeldEmail(saved);}
            catch(Exception ex){log.warn("Lỗi gửi email xác nhận giữ chỗ: {}",ex.getMessage());}};
        if(TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCommit(){notify.run();}});
        else notify.run();

        return saved;
    }

    private TripSeat loadFare(Long id) {
        if (id == null) throw new BusinessException("Vui lòng chọn chuyến.");
        TripSeat ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Chuyến đã chọn không còn trong kho."));
        if (ticket.getEffectiveDepartureTime() == null || !ticket.getEffectiveDepartureTime().isAfter(LocalDateTime.now())) {
            throw new BusinessException("Chuyến đã khởi hành. Vui lòng chọn chuyến khác.");
        }
        travelDates.checkDate(ticket.getEffectiveDepartureTime().toLocalDate());
        return ticket;
    }

    private List<TripSeat> lockInventory(TripSeat fare) {
        List<TripSeat> trip = ticketRepository.lockTripSeats(fare);
        entityManager.refresh(fare);
        if (!fare.getEffectiveDepartureTime().isAfter(LocalDateTime.now()) || trip.isEmpty()) {
            throw new BusinessException("Chuyến đã khởi hành hoặc không còn trong kho.");
        }
        travelDates.checkDate(fare.getEffectiveDepartureTime().toLocalDate());
        return TripInventory.canonicalSeats(trip);
    }

    private void checkAdvanceSale(TripSeat fare, List<TripSeat> trip, int passengers, TicketStrategy strategy) {
        long committed = trip.stream().filter(seat -> seat.getStatus() != TicketStatus.AVAILABLE).count();
        strategy.validateCapacity(fare,LocalDateTime.now(),committed,passengers);
    }

    private record SeatHold(TripSeat seat, PassengerDto passenger, boolean automatic, BookingFare fare, boolean returning, PassengerDto companion) {}

    private void verifyFareSelection(TripSeat fare, Long tripId, String seatClass) {
        if (tripId != null && (fare == null || !tripId.equals(fare.getTrip().getId()) || !fare.getSeatClass().equals(seatClass))) {
            throw new BusinessException("Chuyến hoặc hạng vé không còn khớp. Vui lòng chọn lại.");
        }
    }

    private void planLeg(TripSeat fare, List<TripSeat> trip, List<PassengerDto> passengers, boolean returning,
                         boolean byClass, TicketStrategy strategy, List<SeatHold> selections) {
        strategy.validateDeparture(fare,LocalDateTime.now());
        checkAdvanceSale(fare, trip, PassengerParty.seatCount(passengers,fare.getTransportType()), strategy);
        List<TripSeat> seats = TripInventory.bookingSeats(fare, trip, byClass);
        boolean automatic = strategy.assignsSeatAutomatically(fare, passengers.size());
        Set<Long> planned = selections.stream().map(selection -> selection.seat().getId()).collect(Collectors.toSet());
        for (PassengerDto passenger : passengers) {
            if(PassengerParty.sharesSeat(passenger,fare.getTransportType())) continue;
            String number = seatChoice(passenger, returning);
            if (automatic != BookingFare.AUTO_SEAT.equalsIgnoreCase(number)) {
                throw new BusinessException(automatic ? "Khách đi một mình hạng Phổ thông được phân ghế ngẫu nhiên."
                        : "Vui lòng chọn vị trí cụ thể để xác nhận giá vé.");
            }
            TripSeat seat = automatic ? assignRandomSeat(seats, planned)
                    : seats.stream().filter(candidate -> candidate.getSeatNumber().equalsIgnoreCase(number)).findFirst()
                    .orElseThrow(() -> new BusinessException("Vui lòng chọn ghế từ kho của từng chặng."));
            if (!planned.add(seat.getId())) {
                throw new BusinessException("Trùng lặp vị trí ghế " + number + " trong cùng chặng.");
            }
            if (seat.getStatus() != TicketStatus.AVAILABLE) {
                throw new BusinessException("Ghế " + number + " vừa được giữ hoặc đã bán. Vui lòng chọn lại.");
            }
            PassengerType pricedType=passenger.getPassengerType()==PassengerType.INFANT?PassengerType.CHILD:passenger.getPassengerType();
            var quote = BookingFare.quote(seat, pricedType, automatic, passenger.getBaggageKg(), strategy);
            selections.add(new SeatHold(seat, passenger, automatic, quote, returning,null));
        }
        for(PassengerDto passenger:passengers) {
            if(!PassengerParty.sharesSeat(passenger,fare.getTransportType())) continue;
            PassengerDto companion=passengers.get(passenger.getAccompanyingPassengerIndex());
            SeatHold adult=selections.stream().filter(s->s.passenger()==companion && s.returning()==returning).findFirst().orElseThrow();
            selections.add(new SeatHold(adult.seat(),passenger,true,BookingFare.sharedSeat(adult.seat(),strategy),returning,companion));
        }
    }

    private TripSeat assignRandomSeat(List<TripSeat> seats, Set<Long> planned) {
        var available = TripInventory.available(seats).stream().filter(seat -> !planned.contains(seat.getId())).toList();
        var candidates = TripInventory.lowestBaseSeats(available);
        if (candidates.isEmpty()) throw new BusinessException("Không còn ghế trống để phân chỗ tự động.");
        return candidates.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    private Ticket claimSeat(SeatHold selection) {
        Ticket seat = new Ticket();
        seat.setSeat(selection.seat());seat.setReturning(selection.returning());seat.setBasePrice(selection.fare().base());
        seat.setExtraFee(selection.fare().seat());seat.setBaggageFee(selection.fare().baggage());
        PassengerDto passenger = selection.passenger();
        seat.setStatus(TicketStatus.HELD);
        seat.setPassengerName(passenger.getFullName());
        seat.setIdCard(passenger.getIdCard());
        seat.setPassengerType(passenger.getPassengerType());
        seat.setPassengerTitle(passenger.getTitle());
        seat.setBirthDate(passenger.getBirthDate());
        seat.setBaggageKg(passenger.getBaggageKg());
        seat.setSelectedSeatNumber(selection.automatic() ? null : seat.getSeatNumber());
        seat.setServiceFee(selection.fare().service());
        seat.setFinalPrice(selection.fare().total());
        selection.seat().getTickets().add(seat);
        return seat;
    }

    private String seatChoice(PassengerDto passenger, boolean returning) {
        return returning ? passenger.getReturnSeatNumber() : passenger.getSeatNumber();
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
        if (!requirePayableHold(reservation, payment)) return;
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
        if (!requirePayableHold(reservation, payment)) return;
        cancelAndRelease(reservation, "Thanh toán mô phỏng thất bại");
    }

    private boolean requirePayableHold(Reservation reservation, TransDetail payment) {
        if (!reservation.getId().equals(payment.getReservation().getId())
                || payment.getPaymentStatus() != PaymentStatus.PENDING
                || payment.getPaymentMethod() == null
                || reservation.getStatus() != ReservationStatus.CREATED) {
            throw new BusinessException("Đơn hoặc giao dịch không còn chờ xác nhận.");
        }
        LocalDateTime deadline = reservation.getPaymentDeadline();
        if (deadline == null || !LocalDateTime.now().isBefore(deadline)) {
            cancelAndRelease(reservation, BookingActions.HOLD_EXPIRED_REASON);
            payment.setPaymentStatus(PaymentStatus.FAILED);
            payment.setNote("Đơn đã hết hạn giữ chỗ, đã hủy và trả chỗ. Số tiền thu 0 đ.");
            return false;
        }
        if (reservation.getTickets().isEmpty()
                || reservation.getTickets().stream().anyMatch(ticket -> ticket.getStatus() != TicketStatus.HELD)) {
            throw new BusinessException("Đơn không còn ghế được giữ để xử lý thanh toán.");
        }
        return true;
    }

    private void issueTicket(Reservation reservation, Ticket ticket, String ticketCode) {
        String qrContent = String.format("ETICKET:%s|BOOKING:%s|PASSENGER:%s|SEAT:%s|ROUTE:%s|LEG:%s",
                ticketCode, reservation.getBookingCode(), ticket.getPassengerName(), ticket.getCustomerSeatLabel(),
                ticket.getRouteInfo(), ticket.getReturning() ? "INBOUND" : "OUTBOUND");
        String qrImage = qrCodeService.generateBase64QrCode(qrContent, 200, 200);
        if (qrImage == null || qrImage.isBlank()) {
            throw new BusinessException("Chưa thể tạo mã QR cho vé. Vui lòng thử lại.");
        }
        ticket.setStatus(TicketStatus.ISSUED);
        ticket.setTicketCode(ticketCode);
        ticket.setQrCodeData(qrImage);
    }

    private void sendTicketConfirmation(Reservation reservation) {
        afterCommit(() -> {
            log.info("Xác nhận thanh toán và phát hành vé điện tử thành công: {}", reservation.getBookingCode());
            try {
                emailService.sendReservationConfirmedEmail(reservation);
            } catch (Exception ex) {
                log.warn("Lỗi gửi email xác nhận vé điện tử: {}", ex.getMessage());
            }
        });
    }

    private void afterCommit(Runnable send) {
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
    @Transactional(readOnly = true)
    public CancellationQuote quoteCancellation(Reservation reservation) {
        LocalDateTime now = LocalDateTime.now();
        String block = BookingActions.cancellationBlock(reservation, now);
        if (block != null) {
            return new CancellationQuote(block, null, BigDecimal.ZERO, null, BigDecimal.ZERO, false, null);
        }
        boolean paid = reservation.getStatus() == ReservationStatus.CONFIRMED;
        LocalDateTime deadline = paid ? reservation.getEffectiveDepartureDate() : reservation.getPaymentDeadline();
        BigDecimal basis = paid ? reservation.getTotalAmount() : BigDecimal.ZERO;
        var charge = paid ? strategyFactory.getStrategy(reservation.getTransportType()).cancellationCharge(reservation, now) : null;
        BigDecimal refund = paid ? basis.subtract(charge.fee()).max(BigDecimal.ZERO) : BigDecimal.ZERO;
        boolean legacy = paid && reservation.getTransDetails().stream().anyMatch(payment ->
                payment.getPaymentStatus() == PaymentStatus.SUCCESS && payment.getPaymentCode().matches("VNP[0-9]+"));
        String activeTickets = reservation.getTickets().stream().map(ticket -> String.valueOf(ticket.getId()))
                .sorted().collect(Collectors.joining(","));
        String reviewVersion = String.join("|", reservation.getBookingCode(), reservation.getStatus().name(), deadline.toString(),
                String.valueOf(reservation.getEffectiveReturnDate()), basis.stripTrailingZeros().toPlainString(),
                String.valueOf(charge), Boolean.toString(legacy), activeTickets);
        return new CancellationQuote(null, deadline, basis, charge, refund, legacy, reviewVersion);
    }

    @Override
    public Reservation cancelReservation(String bookingCode, String reason) {
        return cancelReservation(bookingCode, reason, null);
    }

    @Override
    public Reservation cancelReservation(String bookingCode, String reason, String quoteVersion) {
        Reservation reservation = getByBookingCode(bookingCode);
        entityManager.refresh(reservation, LockModeType.PESSIMISTIC_WRITE);

        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            return reservation;
        }

        CancellationQuote quote = quoteCancellation(reservation);
        if (!quote.allowed()) throw new BusinessException(quote.unavailableReason());
        if (quoteVersion != null && !quoteVersion.equals(quote.reviewVersion())) {
            throw new BusinessException("Điều kiện hoặc số tiền hoàn vừa thay đổi. Vui lòng xem lại trước khi xác nhận hủy.");
        }

        cancelAndRelease(reservation, reason != null ? reason : "Khách hàng yêu cầu hủy đơn");

        if (quote.refund().signum() > 0) {
            var simulatedCheckout = reservation.getTransDetails().stream()
                    .filter(payment -> payment.getPaymentStatus() == PaymentStatus.SUCCESS && payment.isSimulatedCheckout())
                    .findFirst();
            String dateSuffix = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMdd"));
            String refundPrefix = quote.legacyReconciliation() ? "REFUND-" : TransDetail.DEMO_CODE_PREFIX + "REFUND-";
            String refundCode = refundPrefix + dateSuffix + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
            TransDetail refundTrans = new TransDetail(
                    reservation,
                    refundCode,
                    quote.refund(),
                    simulatedCheckout.map(TransDetail::getPaymentMethod).orElse(PaymentMethod.VNPAY),
                    quote.legacyReconciliation() ? PaymentStatus.PENDING : PaymentStatus.REFUNDED,
                    "REFUND-FEE-" + quote.fee(),
                    quote.legacyReconciliation()
                            ? "Yêu cầu hoàn tiền cho giao dịch VNPAY cũ, chờ đối soát."
                            : "Hoàn tiền mô phỏng. Giá trị vé " + quote.basis() + " đ, phí hủy " + quote.fee() + " đ"
            );
            transDetailRepository.save(refundTrans);
            reservation.getTransDetails().add(refundTrans);
        }

        Reservation saved = reservationRepository.save(reservation);
        afterCommit(() -> {
            try {
                emailService.sendReservationCancelledEmail(saved);
            } catch (Exception ex) {
                log.warn("Lỗi gửi email thông báo hủy vé: {}", ex.getMessage());
            }
        });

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
    public ExchangeOptions exchangeOptions(String bookingCode, boolean returning) {
        Reservation reservation = getByBookingCode(bookingCode);
        List<Ticket> oldSeats = exchangeLeg(reservation, returning);
        Ticket original = oldSeats.get(0);
        List<TripSeat> inventory = ticketRepository.findAvailableSeats(reservation.getTransportType(), travelDates.earliestDeparture()).stream()
                .filter(fare -> isReplacement(reservation, returning, original, fare) && agesMatch(oldSeats, fare)).toList();
        List<ExchangeOption> choices = fareAvailability.availableFares(inventory, seatsNeeded(oldSeats)).stream()
                .map(ExchangeOption::new).toList();
        return new ExchangeOptions(original, oldSeats.size(), ticketTotal(oldSeats), choices);
    }

    @Override
    @Transactional(readOnly = true)
    public ExchangeQuote quoteExchange(String bookingCode, boolean returning, long replacementId) {
        Reservation reservation = getByBookingCode(bookingCode);
        List<Ticket> oldSeats = exchangeLeg(reservation, returning);
        TripSeat fare = loadFare(replacementId);
        List<TripSeat> trip = TripInventory.canonicalSeats(ticketRepository.findCabins(List.of(fare.getTrip().getId())));
        return planExchange(reservation, returning, oldSeats, fare, trip).quote();
    }

    @Override
    public ExchangeQuote exchangeTickets(String bookingCode, boolean returning, long replacementId,
                                         long previousSeatId, BigDecimal quotedAdjustment) {
        return exchangeTickets(bookingCode, returning, replacementId, previousSeatId, quotedAdjustment, null);
    }

    @Override
    public ExchangeQuote exchangeTickets(String bookingCode, boolean returning, long replacementId,
                                         long previousSeatId, BigDecimal quotedAdjustment, String quoteVersion) {
        Reservation reservation = reservationRepository.lockByBookingCode(bookingCode)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn đặt vé: " + bookingCode));
        entityManager.refresh(reservation);
        List<Ticket> oldSeats = exchangeLeg(reservation, returning);
        if (oldSeats.get(0).getSeat().getId() != previousSeatId) {
            throw new BusinessException("Chặng này đã được đổi. Vui lòng tải lại đơn.");
        }
        TripSeat fare = loadFare(replacementId);
        ExchangePlan plan = planExchange(reservation, returning, oldSeats, fare, lockInventory(fare));
        ExchangeQuote quote = plan.quote();
        if (quotedAdjustment.compareTo(quote.adjustment()) != 0
                || (quoteVersion != null && !quoteVersion.equals(quote.reviewVersion()))) {
            throw new BusinessException("Thông tin chuyến hoặc giá đổi vừa thay đổi. Vui lòng xem lại báo giá trước khi xác nhận.");
        }
        // Release the old active claims before Hibernate inserts replacement identity rows.
        // All changes remain inside this transaction and roll back together if any insert fails.
        oldSeats.forEach(ticket -> ticket.setStatus(TicketStatus.REPLACED));
        entityManager.flush();
        var replacements = new IdentityHashMap<Ticket, Ticket>();
        for (ExchangeSeat line : plan.lines()) {
            Ticket old = line.previous();
            Ticket replacement = new Ticket();
            replacement.setSeat(line.position());
            replacement.setPassenger(old.getPassenger());
            replacement.setReturning(old.getReturning());
            replacement.setPreviousTicket(old);
            replacement.setAccompanyingTicket(replacements.get(old.getAccompanyingTicket()));
            replacement.setBaggageKg(line.baggageKg());
            replacement.setSelectedSeatNumber(old.getCustomerSeatNumber() == null ? null : line.position().getSeatNumber());
            replacement.setBasePrice(line.fare().base());
            replacement.setExtraFee(line.fare().seat());
            replacement.setBaggageFee(line.fare().baggage());
            replacement.setServiceFee(line.fare().service());
            replacement.setFinalPrice(line.fare().total());
            replacements.put(old, replacement);
            line.position().getTickets().add(replacement);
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
        if (!BookingActions.exchangePaymentAllowed(reservation)) {
            throw new BusinessException("Chỉ đổi được vé đã xuất trong luồng thanh toán mô phỏng.");
        }
        List<Ticket> seats = BookingActions
                .exchangeableTickets(reservation.getTickets(), returning, LocalDateTime.now()).stream()
                .sorted(Comparator.comparing(Ticket::getId)).toList();
        if (seats.isEmpty()) {
            throw new BusinessException("Chặng đã khởi hành hoặc chưa có vé xuất để đổi.");
        }
        return seats;
    }

    private boolean isReplacement(Reservation reservation, boolean returning, Ticket old, TripSeat fare) {
        if (!TripInventory.sameRoute(old, fare) || TripInventory.sameTrip(old, fare)) {
            return false;
        }
        if (!strategyFactory.getStrategy(fare.getTransportType()).canBookAt(fare, LocalDateTime.now())) {
            return false;
        }
        return reservation.getTickets().stream().filter(ticket -> reservation.isReturnTicket(ticket) != returning)
                .allMatch(other -> returning ? fare.getEffectiveDepartureTime().isAfter(other.getEffectiveArrivalTime())
                        : other.getEffectiveDepartureTime().isAfter(fare.getEffectiveArrivalTime()));
    }

    private ExchangePlan planExchange(Reservation reservation, boolean returning, List<Ticket> oldSeats,
                                      TripSeat fare, List<TripSeat> trip) {
        Ticket old = oldSeats.get(0);
        if (!isReplacement(reservation, returning, old, fare)) {
            throw new BusinessException("Chọn chuyến khác cùng tuyến, đủ thời gian và phù hợp với chặng còn lại.");
        }
        if (!agesMatch(oldSeats, fare)) {
            throw new BusinessException("Tuổi hành khách ở chuyến mới không còn khớp với loại vé đã mua. Vui lòng chọn chuyến khác.");
        }
        TicketStrategy strategy = strategyFactory.getStrategy(reservation.getTransportType());
        int count = seatsNeeded(oldSeats);
        checkAdvanceSale(fare, trip, count, strategy);
        List<TripSeat> seats = TripInventory.available(TripInventory.seats(fare, trip)).stream().limit(count).toList();
        if (seats.size() != count) {
            throw new BusinessException("Chuyến mới không còn đủ ghế cùng hạng.");
        }
        BigDecimal oldFare = ticketTotal(oldSeats);
        var lines = new ArrayList<ExchangeSeat>();
        var positions = new IdentityHashMap<Ticket, TripSeat>();
        int index = 0;
        boolean train = fare.getTransportType() == TransportType.TRAIN;
        for (Ticket previous : oldSeats.stream().sorted(Comparator.comparing(Ticket::isSharingSeat)).toList()) {
            boolean sharing = previous.isSharingSeat();
            TripSeat position = sharing ? positions.get(previous.getAccompanyingTicket()) : seats.get(index++);
            if (position == null) throw new BusinessException("Không tìm thấy chỗ của người đi kèm trên chặng đổi vé.");
            positions.put(previous, position);
            int baggageKg = train || sharing ? 0 : previous.getBaggageKg();
            PassengerType type = previous.getPassengerType();
            PassengerType pricedType = train && type == PassengerType.INFANT ? PassengerType.CHILD : type;
            BookingFare price = sharing ? BookingFare.sharedSeat(position, strategy)
                    : BookingFare.quote(position, pricedType, previous.getCustomerSeatNumber() == null, baggageKg, strategy);
            lines.add(new ExchangeSeat(previous, position, baggageKg, price));
        }
        BigDecimal newFare = lines.stream().map(line -> line.fare().total()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal fee = strategy.rules().exchangeFee(oldFare);
        return new ExchangePlan(lines, new ExchangeQuote(fare, old.getSeat().getId(), oldFare, newFare, fee,
                newFare.subtract(oldFare).add(fee), old.getId()));
    }

    private boolean agesMatch(List<Ticket> tickets, TripSeat fare) {
        LocalDate departure = fare.getEffectiveDepartureTime().toLocalDate();
        return tickets.stream().allMatch(ticket -> ticket.getBirthDate() == null || PassengerDetails.matchesAge(
                ticket.getPassengerType(), ticket.getBirthDate(), departure, fare.getTransportType()));
    }

    private int seatsNeeded(List<Ticket> seats) {
        return (int) seats.stream().filter(ticket -> !ticket.isSharingSeat()).count();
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

    private record ExchangeSeat(Ticket previous, TripSeat position, int baggageKg, BookingFare fare) {}

    private record ExchangePlan(List<ExchangeSeat> lines, ExchangeQuote quote) {}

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
            res.setCancelReason(BookingActions.HOLD_EXPIRED_REASON);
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
        ticket.setStatus(TicketStatus.CANCELLED);
    }
}
