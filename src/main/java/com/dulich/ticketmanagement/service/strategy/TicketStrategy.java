package com.dulich.ticketmanagement.service.strategy;

import com.dulich.ticketmanagement.entity.FarePolicy;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.TravelItem;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.TransportType;

import java.math.BigDecimal;
import java.util.List;
import java.time.LocalDateTime;
import java.util.Optional;
import com.dulich.ticketmanagement.exception.BusinessException;

/**
 * Interface Strategy Pattern định nghĩa bộ quy tắc nghiệp vụ đặc thù
 * cho từng phương tiện vận tải (Hàng không, Tàu hỏa, Xe khách, Tàu thủy)
 * Tuân thủ nguyên lý Open/Closed Principle (OCP) theo chuẩn đề cương của Giảng viên.
 */
public interface TicketStrategy {

    TransportType getTransportType();

    default FarePolicy rules() {
        return FarePolicy.defaults(getTransportType());
    }

    default boolean assignsSeatAutomatically(TravelItem fare, int passengerCount) {
        return false;
    }

    default boolean isWindowSeat(TravelItem seat) {
        return false;
    }

    default BigDecimal selectedSeatFee(TravelItem seat) {
        return seat.getExtraFee();
    }

    default BigDecimal serviceFee(PassengerType passenger) {
        return rules().getServiceFee();
    }

    default boolean canBookAt(TravelItem fare, LocalDateTime now) {
        return fare.getEffectiveDepartureTime()!=null && fare.getEffectiveDepartureTime().isAfter(now);
    }

    default void validateDeparture(TravelItem fare, LocalDateTime now) {
        if(!canBookAt(fare,now)) throw new BusinessException("Chuyến không còn trong thời gian nhận đặt chỗ.");
    }

    default Optional<LocalDateTime> occupancyRequiredFrom(LocalDateTime now) { return Optional.empty(); }

    default boolean hasCapacity(TravelItem fare, LocalDateTime now, long occupied, int passengers) { return true; }

    default void validateCapacity(TravelItem fare, LocalDateTime now, long occupied, int passengers) {
        if(!hasCapacity(fare,now,occupied,passengers)) throw new BusinessException("Chuyến không còn đủ hạn mức đặt chỗ.");
    }

    default void configurePolicy(FarePolicy policy, BigDecimal fee, int early, int standard, int late,
                                 int exchange, int advanceHours, int advanceSeats) {
        policy.configure(fee,early,standard,late,exchange,advanceHours,advanceSeats);
    }

    /**
     * Thuật toán tính toán giá vé cuối cùng sau khi cộng trừ thuế phí, phụ thu và giảm giá đối tượng
     */
    BigDecimal calculatePrice(TravelItem ticket, PassengerType passengerType, BigDecimal extraFee);

    /**
     * Thẩm định tính hợp lệ của đơn đặt chỗ (CCCD/Hộ chiếu, tỉ lệ trẻ em/người lớn, thời gian đặt tối thiểu...)
     */
    void validateReservation(Reservation reservation, List<? extends TravelItem> tickets);

    /**
     * Tính toán phí hủy vé dựa trên khung thời gian đến giờ khởi hành
     */
    FarePolicy.CancellationCharge cancellationCharge(Reservation reservation, LocalDateTime now);

    FarePolicy.CancellationCharge cancellationCharge(BigDecimal fare, LocalDateTime departure, LocalDateTime now);

    /**
     * Mô tả chính sách và quy định đặc thù của phương tiện
     */
    String getPolicyDescription();
}
