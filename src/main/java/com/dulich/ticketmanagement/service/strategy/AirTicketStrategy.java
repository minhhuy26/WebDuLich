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
import java.util.regex.Pattern;

/**
 * Hiện thực hóa quy tắc nghiệp vụ VÉ MÁY BAY (AirTicketStrategy):
 * - Thuế phí an ninh soi chiếu và quản trị sân bay: 120.000đ/khách (miễn phí em bé).
 * - Chính sách giá theo độ tuổi: Người lớn 100%, Trẻ em (2-12 tuổi) 75%, Em bé (<2 tuổi) 10%.
 * - Hạng thương gia (Business): phụ thu +80% giá cơ bản.
 * - Validation: Bắt buộc CCCD/Hộ chiếu chuẩn với người lớn; số lượng em bé không được vượt quá số người lớn.
 * - Hủy đổi vé: trước >= 24h phí 10%, trong vòng 24h phí 30%, đã cất cánh không hoàn tiền.
 */
@Component
public class AirTicketStrategy implements TicketStrategy {

    public static final BigDecimal AIRPORT_TAX_FEE = new BigDecimal("120000");
    public static final BigDecimal WINDOW_SEAT_SURCHARGE = BigDecimal.valueOf(40_000);
    private static final Pattern CCCD_PATTERN = Pattern.compile("^[0-9]{12}$");
    private static final Pattern PASSPORT_PATTERN = Pattern.compile("^[A-Z0-9]{8,9}$");
    private static final Pattern WINDOW_SEAT = Pattern.compile("[0-9]+[AF]", Pattern.CASE_INSENSITIVE);

    private final FarePolicyRepository policies;

    public AirTicketStrategy() {
        this(null);
    }

    @Autowired
    public AirTicketStrategy(FarePolicyRepository policies) {
        this.policies = policies;
    }

    @Override
    public FarePolicy rules() {
        return policies == null ? TicketStrategy.super.rules()
                : policies.findById(getTransportType()).orElseGet(TicketStrategy.super::rules);
    }

    @Override
    public TransportType getTransportType() {
        return TransportType.AIR;
    }

    @Override
    public boolean assignsSeatAutomatically(TravelItem fare, int passengerCount) {
        return passengerCount == 1 && "ECONOMY".equalsIgnoreCase(fare.getSeatClass());
    }

    @Override
    public boolean isWindowSeat(TravelItem seat) {
        String number = seat.getSeatNumber();
        return number != null && WINDOW_SEAT.matcher(number.trim()).matches();
    }

    @Override
    public BigDecimal selectedSeatFee(TravelItem seat) {
        BigDecimal fee = seat.getExtraFee();
        return isWindowSeat(seat) ? fee.add(WINDOW_SEAT_SURCHARGE) : fee;
    }

    @Override
    public java.util.Optional<LocalDateTime> occupancyRequiredFrom(LocalDateTime now) {
        int hours=rules().getAdvanceSaleHours();
        return hours>0?java.util.Optional.of(now.plusHours(hours)):java.util.Optional.empty();
    }

    @Override
    public boolean hasCapacity(TravelItem fare, LocalDateTime now, long occupied, int passengers) {
        return rules().hasAdvanceCapacity(fare.getEffectiveDepartureTime(),now,occupied,passengers);
    }

    @Override
    public void validateCapacity(TravelItem fare, LocalDateTime now, long occupied, int passengers) {
        if(!hasCapacity(fare,now,occupied,passengers)) throw new BusinessException("Chuyến bay không còn đủ chỗ trong đợt mở bán sớm. Vui lòng chọn chuyến khác.");
    }

    @Override
    public void configurePolicy(FarePolicy policy, BigDecimal fee, int early, int standard, int late,
                                 int exchange, int advanceHours, int advanceSeats) {
        policy.configure(fee,early,standard,standard,exchange,advanceHours,advanceSeats);
    }

    @Override
    public BigDecimal serviceFee(PassengerType passenger) {
        return passenger == PassengerType.INFANT ? BigDecimal.ZERO : TicketStrategy.super.serviceFee(passenger);
    }

    @Override
    public BigDecimal calculatePrice(TravelItem ticket, PassengerType passengerType, BigDecimal extraFee) {
        BigDecimal base = ticket.getBasePrice() != null ? ticket.getBasePrice() : BigDecimal.ZERO;
        BigDecimal multiplier = BigDecimal.ONE;

        if (passengerType == PassengerType.CHILD) {
            multiplier = new BigDecimal("0.75");
        } else if (passengerType == PassengerType.INFANT) {
            multiplier = new BigDecimal("0.10");
        }

        BigDecimal calculatedBase = base.multiply(multiplier).setScale(0, RoundingMode.HALF_UP);
        BigDecimal serviceFee = serviceFee(passengerType);
        BigDecimal extra = extraFee != null ? extraFee : BigDecimal.ZERO;

        return calculatedBase.add(serviceFee).add(extra);
    }

    @Override
    public void validateReservation(Reservation reservation, List<? extends TravelItem> tickets) {
        if (tickets == null || tickets.isEmpty()) {
            throw new BusinessException("Đơn đặt vé máy bay phải chọn ít nhất 1 chỗ ngồi!");
        }

        int adultCount = 0;
        int infantCount = 0;

        for (TravelItem t : tickets) {
            if (t.getPassengerType() == PassengerType.ADULT) {
                adultCount++;
                // Fare-adult starts at 12, while this form requires document numbers from age 14.
                if(t.getBirthDate()!=null && java.time.Period.between(t.getBirthDate(),t.getEffectiveDepartureTime().toLocalDate()).getYears()<14) continue;
                if (t.getIdCard() == null || t.getIdCard().trim().isEmpty()) {
                    throw new BusinessException("Hành khách người lớn (" + t.getPassengerName() + ") bắt buộc phải nhập số CCCD hoặc Hộ chiếu!");
                }
                String idCard = t.getIdCard().trim().toUpperCase();
                if (!CCCD_PATTERN.matcher(idCard).matches() && !PASSPORT_PATTERN.matcher(idCard).matches()) {
                    throw new BusinessException("Giấy tờ của " + t.getPassengerName() + " cần là CCCD 12 chữ số hoặc hộ chiếu 8–9 ký tự.");
                }
            } else if (t.getPassengerType() == PassengerType.INFANT) {
                infantCount++;
            }
        }

        if (adultCount == 0 && !tickets.isEmpty()) {
            throw new BusinessException("Chuyến bay yêu cầu phải có ít nhất 1 hành khách người lớn đi cùng!");
        }

        if (infantCount > adultCount) {
            throw new BusinessException("Theo quy chuẩn an toàn hàng không, mỗi người lớn chỉ được kèm tối đa 1 em bé dưới 2 tuổi!");
        }
    }

    @Override
    public FarePolicy.CancellationCharge cancellationCharge(Reservation reservation, LocalDateTime now) {
        return cancellationCharge(reservation.getTotalAmount(), reservation.getEffectiveDepartureDate(), now);
    }

    @Override
    public FarePolicy.CancellationCharge cancellationCharge(BigDecimal fare, LocalDateTime departure, LocalDateTime now) {
        return rules().cancellationCharge(fare, departure, now, 0);
    }

    @Override
    public String getPolicyDescription() {
        return "Quy định Hàng không: Thuế sân bay 120k/khách. Em bé 10%, Trẻ em 75%. Phí hủy >=24h là 10%, <24h là 30%.";
    }
}
