package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.FarePolicy;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.repository.FarePolicyRepository;
import com.dulich.ticketmanagement.repository.TripSeatRepository;
import com.dulich.ticketmanagement.service.strategy.TicketStrategyFactory;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class TicketOperationsService {
    private final TripSeatRepository tickets;
    private final FarePolicyRepository policies;
    private final TicketStrategyFactory strategies;
    private final EntityManager entityManager;
    private final SqlTransactionLocks locks;
    private final TravelDates travelDates;

    public TicketOperationsService(TripSeatRepository tickets, FarePolicyRepository policies,
                                   TicketStrategyFactory strategies, EntityManager entityManager, SqlTransactionLocks locks, TravelDates travelDates) {
        this.travelDates = travelDates;
        this.tickets = tickets;
        this.policies = policies;
        this.strategies = strategies;
        this.entityManager = entityManager;
        this.locks=locks;
    }

    @Transactional(readOnly = true)
    public Inventory inventory(TransportType type) {
        List<TripSeat> list = tickets.findInventoryByType(type);
        var prices=list.stream().collect(java.util.stream.Collectors.toMap(TripSeat::getId,strategies::adultFare));
        return new Inventory(list, TripInventory.upcomingTrips(list), prices);
    }

    public record Inventory(List<TripSeat> tickets, List<TripSeat> trips, java.util.Map<Long,BigDecimal> prices) {}

    public void createTicket(TripSeat form, LocalDate date, int hour, int minute, int durationHours) {
        if (date == null || form.getTransportType() == null || durationHours < 1 || durationHours > 72) {
            throw new BusinessException("Chọn loại vé, ngày đi và thời lượng từ 1 đến 72 giờ.");
        }
        LocalDateTime departure;
        try {
            departure = date.atTime(hour, minute);
        } catch (DateTimeException ex) {
            throw new BusinessException("Giờ hoặc phút khởi hành không hợp lệ.");
        }
        TripSeat ticket = new TripSeat();
        ticket.setTransportType(form.getTransportType());
        ticket.setVehicleCode(text(form.getVehicleCode(), 50));
        ticket.setVehicleName(text(form.getVehicleName(), 100));
        ticket.setDeparturePlace(text(form.getDeparturePlace(), 100));
        ticket.setArrivalPlace(text(form.getArrivalPlace(), 100));
        ticket.setSeatNumber(text(form.getSeatNumber(), 50));
        ticket.setSeatClass(text(form.getSeatClass(), 50));
        if (ticket.getDeparturePlace().equalsIgnoreCase(ticket.getArrivalPlace())) {
            throw new BusinessException("Điểm đi và điểm đến phải khác nhau.");
        }
        ticket.setDepartureTime(departure);
        ticket.setArrivalTime(departure.plusHours(durationHours));
        ticket.setRouteInfo(ticket.getDeparturePlace() + " → " + ticket.getArrivalPlace());
        if (ticket.getRouteInfo().length() > 200) {
            throw new BusinessException("Tuyến đường quá dài.");
        }

        ticket.setBasePrice(amount(form.getBasePrice()));
        ticket.setExtraFee(amount(form.getExtraFee()));



        locks.acquire("inventory:"+java.util.UUID.nameUUIDFromBytes((ticket.getTransportType()+"|"+ticket.getVehicleCode()+"|"+departure+"|"+ticket.getDeparturePlace()+"|"+ticket.getArrivalPlace()).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        ticket.setSeatNumber(ticket.getSeatNumber().toUpperCase(java.util.Locale.ROOT));
        var existing = tickets.lockTripSeats(ticket);
        if (existing.stream().anyMatch(seat -> seat.getSeatNumber().trim().equalsIgnoreCase(ticket.getSeatNumber()))) {
            throw new BusinessException("Vị trí ghế này đã có trong chuyến.");
        }
        if (!existing.isEmpty()) {
            TripSeat trip = existing.get(0);
            ticket.setTrip(trip.getTrip());
            ticket.setArrivalTime(trip.getArrivalTime());
            ticket.setScheduleChange(trip.getRevisedDepartureTime(), trip.getScheduleNotice());
        }
        travelDates.checkDate(ticket.getEffectiveDepartureTime().toLocalDate());
        if (!ticket.getEffectiveDepartureTime().isAfter(LocalDateTime.now())) {
            throw new BusinessException("Chỉ có thể thêm ghế cho chuyến chưa khởi hành.");
        }
        tickets.save(ticket);
    }

    public void changeSchedule(long ticketId, LocalDateTime newDeparture, String note) {
        TripSeat reference = tickets.findById(ticketId)
                .orElseThrow(() -> new BusinessException("Không tìm thấy chuyến đã chọn."));
        var trip = tickets.lockTripSeats(reference);
        entityManager.refresh(reference);
        LocalDateTime now = LocalDateTime.now();
        if (!reference.getEffectiveDepartureTime().isAfter(now)) {
            throw new BusinessException("Chuyến đã khởi hành.");
        }
        if (newDeparture == null) {
            if (!reference.getDepartureTime().isAfter(now)) {
                throw new BusinessException("Giờ ban đầu đã qua. Hãy chọn giờ dự kiến mới.");
            }
            trip.forEach(seat -> seat.setScheduleChange(null, null));
            return;
        }
        if (!newDeparture.isAfter(now) || !newDeparture.isAfter(reference.getDepartureTime())
                || newDeparture.isAfter(reference.getDepartureTime().plusDays(30))) {
            throw new BusinessException("Giờ mới phải sau giờ gốc và trong vòng 30 ngày.");
        }
        String notice = text(note, 250);
        trip.forEach(seat -> seat.setScheduleChange(newDeparture, notice));
    }

    @Transactional(readOnly = true)
    public FarePolicy getPolicy(TransportType type) {
        return strategies.getStrategy(type).rules();
    }

    public void savePolicy(TransportType type, BigDecimal serviceFee, int early, int standard, int late,
                           int exchange, int advanceHours, int advanceSeats) {
        FarePolicy policy = getPolicy(type);
        strategies.getStrategy(type).configurePolicy(policy,serviceFee,early,standard,late,exchange,advanceHours,advanceSeats);
        policies.save(policy);
    }

    private String text(String value, int limit) {
        if (value == null || value.isBlank() || value.trim().length() > limit) {
            throw new BusinessException("Các trường văn bản bắt buộc phải có từ 1 đến " + limit + " ký tự.");
        }
        return value.trim();
    }

    private BigDecimal amount(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value.signum() < 0 || value.scale() > 2 || value.compareTo(BigDecimal.valueOf(1_000_000_000_000L)) > 0) {
            throw new BusinessException("Giá và phụ phí phải hợp lệ và không được âm.");
        }
        return value;
    }
}
