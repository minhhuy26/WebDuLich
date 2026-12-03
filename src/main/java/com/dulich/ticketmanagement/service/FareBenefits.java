package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.TravelItem;
import com.dulich.ticketmanagement.entity.TripSeat;
import com.dulich.ticketmanagement.entity.enums.TransportType;

public final class FareBenefits {
    private FareBenefits() {}

    public static String label(TripSeat seat) {
        String seatClass = seat.getSeatClass();
        if (seatClass == null || seatClass.isBlank()) return "Chưa có hạng vé";
        return switch (seatClass) {
            case "ECONOMY" -> "Phổ thông";
            case "BUSINESS" -> "Thương gia";
            case "FIRST" -> "Hạng nhất";
            case "SOFT_SEAT" -> "Ghế mềm điều hòa";
            case "HARD_SEAT" -> "Ghế cứng";
            case "SLEEPER_4" -> "Giường nằm khoang 4";
            case "SLEEPER_6" -> "Giường nằm khoang 6";
            default -> seat.getSeatClassDisplayName();
        };
    }

    public static int includedCheckedKg(TravelItem fare) {
        return fare.getTransportType() == TransportType.AIR && "BUSINESS".equals(fare.getSeatClass()) ? 20 : 0;
    }

    public static String description(TravelItem fare) {
        if (fare.getTransportType() == TransportType.AIR) {
            return switch (fare.getSeatClass()) {
                case "ECONOMY" -> "Hành lý xách tay 7 kg, chưa gồm ký gửi.";
                case "BUSINESS" -> "Gồm 20 kg ký gửi, ưu tiên chọn ghế trong khoang Thương gia.";
                default -> "Chọn chỗ trong khoang theo hạng vé.";
            };
        }
        return switch (fare.getSeatClass()) {
            case "SOFT_SEAT" -> "Ghế mềm trong toa điều hòa.";
            case "HARD_SEAT" -> "Ghế ngồi cứng.";
            case "SLEEPER_4" -> "Giường nằm trong khoang 4 chỗ.";
            case "SLEEPER_6" -> "Giường nằm trong khoang 6 chỗ.";
            default -> "Chọn toa và vị trí theo hạng chỗ.";
        };
    }
}
