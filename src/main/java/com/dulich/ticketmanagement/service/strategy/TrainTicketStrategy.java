package com.dulich.ticketmanagement.service.strategy;

import com.dulich.ticketmanagement.entity.FarePolicy;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.TravelItem;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.repository.FarePolicyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Hiện thực hóa quy tắc nghiệp vụ VÉ TÀU HỎA (TrainTicketStrategy):
 * - Phí bảo hiểm hành khách đường sắt: 10.000đ/vé.
 * - Chính sách ưu tiên đối tượng:
 *   + Trẻ em: giảm 25% giá vé.
 *   + Giữ cách tính giá sinh viên và người cao tuổi khi đổi vé đã bán theo chính sách cũ.
 * - Validation: Điểm ga đi và ga đến không được trùng nhau; phải đặt trước tối thiểu 30 phút.
 * - Hủy vé: trước >= 24h phí 10%, từ 4h - 24h phí 20%, < 4h phí 30%, sau giờ chạy không hoàn trả.
 */
@Component
public class TrainTicketStrategy implements TicketStrategy {

    public static final BigDecimal RAIL_INSURANCE_FEE = new BigDecimal("10000");

    private final FarePolicyRepository policies;

    public TrainTicketStrategy() {
        this(null);
    }

    @Autowired
    public TrainTicketStrategy(FarePolicyRepository policies) {
        this.policies = policies;
    }

    @Override
    public FarePolicy rules() {
        return policies == null ? TicketStrategy.super.rules()
                : policies.findById(getTransportType()).orElseGet(TicketStrategy.super::rules);
    }

    @Override
    public TransportType getTransportType() {
        return TransportType.TRAIN;
    }

    @Override
    public BigDecimal serviceFee(PassengerType passenger) {
        return passenger==PassengerType.INFANT?BigDecimal.ZERO:TicketStrategy.super.serviceFee(passenger);
    }

    private boolean acceptsDeparture(LocalDateTime departure,LocalDateTime now){
        return departure!=null && !departure.isBefore(now.plusMinutes(30));
    }

    @Override
    public boolean canBookAt(TravelItem fare, LocalDateTime now) { return acceptsDeparture(fare.getEffectiveDepartureTime(),now); }

    @Override
    public void validateDeparture(TravelItem fare, LocalDateTime now) {
        if(!canBookAt(fare,now)) throw new BusinessException("Vé tàu hỏa chỉ được đặt trước giờ khởi hành tối thiểu 30 phút!");
    }

    @Override
    public void configurePolicy(FarePolicy policy,BigDecimal fee,int early,int standard,int late,int exchange,int advanceHours,int advanceSeats){
        policy.configure(fee,early,standard,late,exchange,0,0);
    }

    @Override
    public BigDecimal calculatePrice(TravelItem ticket, PassengerType passengerType, BigDecimal extraFee) {
        if(passengerType==PassengerType.INFANT) return BigDecimal.ZERO;
        BigDecimal base = ticket.getBasePrice() != null ? ticket.getBasePrice() : BigDecimal.ZERO;
        BigDecimal multiplier = BigDecimal.ONE;

        if (passengerType == PassengerType.CHILD) {
            multiplier = new BigDecimal("0.75");
        } else if (passengerType == PassengerType.STUDENT) {
            multiplier = new BigDecimal("0.90");
        } else if (passengerType == PassengerType.SENIOR) {
            multiplier = new BigDecimal("0.85");
        }

        BigDecimal calculatedBase = base.multiply(multiplier).setScale(0, RoundingMode.HALF_UP);
        BigDecimal extra = extraFee != null ? extraFee : BigDecimal.ZERO;

        return calculatedBase.add(rules().getServiceFee()).add(extra);
    }

    @Override
    public void validateReservation(Reservation reservation, List<? extends TravelItem> tickets) {
        if (tickets == null || tickets.isEmpty()) {
            throw new BusinessException("Đơn đặt vé tàu hỏa phải có ít nhất 1 chỗ ngồi/giường nằm!");
        }

        if (reservation.getDeparturePlace() != null && reservation.getDeparturePlace().equalsIgnoreCase(reservation.getArrivalPlace())) {
            throw new BusinessException("Ga khởi hành và ga đến không được trùng nhau!");
        }

        LocalDateTime now = LocalDateTime.now();
        if (!acceptsDeparture(reservation.getDepartureDate(),now)) {
            throw new BusinessException("Vé tàu hỏa chỉ được đặt trước giờ khởi hành tối thiểu 30 phút!");
        }
    }

    @Override
    public FarePolicy.CancellationCharge cancellationCharge(Reservation reservation, LocalDateTime now) {
        return cancellationCharge(reservation.getTotalAmount(), reservation.getEffectiveDepartureDate(), now);
    }

    @Override
    public FarePolicy.CancellationCharge cancellationCharge(BigDecimal fare, LocalDateTime departure, LocalDateTime now) {
        return rules().cancellationCharge(fare, departure, now, 4);
    }

    @Override
    public String getPolicyDescription() {
        return "Quy định Đường sắt: Bảo hiểm 10k/vé. Trẻ em giảm 25%. Hủy >=24h phí 10%, 4-24h phí 20%.";
    }
}
