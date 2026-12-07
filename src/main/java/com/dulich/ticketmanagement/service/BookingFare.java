package com.dulich.ticketmanagement.service;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.dulich.ticketmanagement.entity.TravelItem;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.service.strategy.TicketStrategy;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record BookingFare(@JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal base,
                          @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal service,
                          @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal seat,
                          BigDecimal baggage, BigDecimal discount) {
    public static final String AUTO_SEAT = "AUTO";

    public static BookingFare quote(TravelItem ticket, PassengerType passenger, boolean automatic, int baggageKg,
                                    TicketStrategy strategy) {
        if (strategy.getTransportType()==com.dulich.ticketmanagement.entity.enums.TransportType.TRAIN && baggageKg!=0)
            throw new BusinessException("Vé tàu không bán gói hành lý ký gửi máy bay.");
        BigDecimal service = strategy.serviceFee(passenger);
        BigDecimal base = strategy.calculatePrice(ticket, passenger, BigDecimal.ZERO).subtract(service);
        return new BookingFare(base, service, automatic ? BigDecimal.ZERO : strategy.selectedSeatFee(ticket), baggageFee(baggageKg), BigDecimal.ZERO);
    }

    public static BookingFare sharedSeat(TravelItem fare, TicketStrategy strategy) {
        if(strategy.getTransportType()==com.dulich.ticketmanagement.entity.enums.TransportType.TRAIN)
            return new BookingFare(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        return quote(fare,PassengerType.INFANT,true,0,strategy);
    }

    public static BigDecimal baggageFee(int kilograms) {
        return switch (kilograms) {
            case 0 -> BigDecimal.ZERO;
            case 20 -> BigDecimal.valueOf(200_000);
            case 30 -> BigDecimal.valueOf(350_000);
            default -> throw new BusinessException("Chọn gói hành lý 0, 20 hoặc 30 kg.");
        };
    }

    public BigDecimal total() {
        return base.subtract(discount).add(service).add(seat).add(baggage);
    }

    public BookingFare withDiscount(int rate) {
        if (rate == 0) return this;
        BigDecimal amount = base.multiply(BigDecimal.valueOf(rate)).movePointLeft(2).setScale(2, RoundingMode.HALF_UP);
        return new BookingFare(base, service, seat, baggage, amount);
    }
}
