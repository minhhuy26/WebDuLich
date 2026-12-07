package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.exception.BusinessException;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Locale;

public final class PassengerDetails {
    public static final List<PassengerType> BOOKABLE_TYPES =
            List.of(PassengerType.ADULT, PassengerType.CHILD, PassengerType.INFANT);

    private PassengerDetails() {}

    public static boolean isBookableType(PassengerType type) {
        return type != null && BOOKABLE_TYPES.contains(type);
    }

    public static void validate(PassengerDto passenger, LocalDate departure, LocalDate today) {
        validate(passenger, departure, today, TransportType.AIR);
    }

    public static void validate(PassengerDto passenger, LocalDate departure, LocalDate today, TransportType transport) {
        String name = passenger.getFullName() == null ? "" : Normalizer.normalize(passenger.getFullName(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ', 'd').replace('Đ', 'D')
                .strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
        if (name.length() > 100 || !name.matches("[A-Z]+(?: [A-Z]+)*")) {
            throw new BusinessException("Họ tên hành khách chỉ được chứa chữ cái và khoảng trắng, tối đa 100 ký tự.");
        }
        if (passenger.getTitle() == null || passenger.getBirthDate() == null || passenger.getBirthDate().isAfter(today)) {
            throw new BusinessException("Vui lòng chọn giới tính và nhập ngày sinh không sau hôm nay.");
        }
        if (!isBookableType(passenger.getPassengerType())) {
            throw new BusinessException("Vui lòng chọn người lớn, trẻ em hoặc em bé cho đơn vé mới.");
        }
        if (!matchesAge(passenger.getPassengerType(), passenger.getBirthDate(), departure, transport)) {
            throw new BusinessException("Đối tượng của " + name + " không khớp với tuổi vào ngày khởi hành.");
        }
        String document = passenger.getIdCard() == null ? "" : passenger.getIdCard().strip().toUpperCase(Locale.ROOT);
        boolean adult = Period.between(passenger.getBirthDate(), departure).getYears() >= 14;
        if (adult && !document.matches("(?:[0-9]{12}|[A-Z0-9]{8,9})")) {
            throw new BusinessException("Nhập CCCD 12 chữ số hoặc hộ chiếu 8–9 ký tự cho " + name + ".");
        }
        if (!adult && !document.matches("[A-Z0-9]{0,30}")) {
            throw new BusinessException("Giấy tờ của " + name + " chỉ được chứa chữ cái và chữ số.");
        }
        BookingFare.baggageFee(passenger.getBaggageKg());
        passenger.setFullName(name);
        passenger.setIdCard(document.isEmpty() ? null : document);
    }

    public static boolean matchesAge(PassengerType type, LocalDate birthDate, LocalDate departure) {
        return matchesAge(type, birthDate, departure, TransportType.AIR);
    }

    public static boolean matchesAge(PassengerType type, LocalDate birthDate, LocalDate departure, TransportType transport) {
        if (type == null || birthDate == null || departure == null) return false;
        if (birthDate.isAfter(departure)) return false;
        int age = Period.between(birthDate, departure).getYears();
        if (transport == TransportType.TRAIN) return switch (type) {
            case INFANT -> age < 6;
            case CHILD -> age >= 6 && age < 10;
            case ADULT, STUDENT -> age >= 10;
            case SENIOR -> age >= 60;
        };
        return switch (type) {
            case INFANT -> age < 2 && !birthDate.plusDays(7).isAfter(departure);
            case CHILD -> age >= 2 && age < 12;
            case ADULT -> age >= 12;
            case STUDENT, SENIOR -> false;
        };
    }
}
