package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.exception.BusinessException;
import java.time.LocalDate;
import java.time.Period;
import java.util.*;

public final class PassengerParty {
    public static final int MAX_PASSENGERS = 9;
    public static final int MAX_INFANTS = 9;

    private PassengerParty() {}

    public static void validateSize(List<PassengerDto> people) {
        long infants = people.stream().filter(person -> person.getPassengerType() == PassengerType.INFANT).count();
        long otherPassengers = people.size() - infants;
        if (otherPassengers < 1 || otherPassengers > MAX_PASSENGERS || infants > MAX_INFANTS) {
            throw new BusinessException("Mỗi đơn cần từ 1 đến 9 người lớn hoặc trẻ em và tối đa 9 em bé.");
        }
    }

    public static boolean sharesSeat(PassengerDto passenger,TransportType type) {
        return passenger.getPassengerType()==PassengerType.INFANT && !(type==TransportType.TRAIN && passenger.isSeparateSeat());
    }
    public static int seatCount(List<PassengerDto> people,TransportType type) {
        return (int)people.stream().filter(p->!sharesSeat(p,type)).count();
    }
    public static int minimumSoloAge(TransportType type) {
        return type == TransportType.AIR ? 14 : 10;
    }
    public static String soloAgeMessage(TransportType type) {
        return "Đơn một hành khách chỉ áp dụng cho người đi từ đủ " + minimumSoloAge(type) + " tuổi.";
    }
    public static boolean requiresCompanion(PassengerDto passenger, TransportType type, LocalDate departure) {
        return Period.between(passenger.getBirthDate(), departure).getYears() < minimumSoloAge(type);
    }
    public static void validate(List<PassengerDto> people,TransportType type,LocalDate departure) {
        if (people.size() == 1 && requiresCompanion(people.get(0), type, departure)) {
            throw new BusinessException(soloAgeMessage(type));
        }
        validateSize(people);
        Map<Integer, Integer> sharedByCompanion = new HashMap<>();
        for (PassengerDto passenger : people) {
            if (requiresCompanion(passenger, type, departure)) {
                Integer companion = passenger.getAccompanyingPassengerIndex();
                if (companion == null || companion < 0 || companion >= people.size() || people.get(companion) == passenger
                        || Period.between(people.get(companion).getBirthDate(), departure).getYears() < 18) {
                    throw new BusinessException("Chọn người đi kèm từ đủ 18 tuổi trong cùng đơn cho " + passenger.getFullName() + ".");
                }
                if (sharesSeat(passenger, type)) {
                    int limit = type == TransportType.AIR ? 1 : 2;
                    if (sharedByCompanion.merge(companion, 1, Integer::sum) > limit) {
                        throw new BusinessException("Mỗi người lớn được đi cùng tối đa " + limit + " trẻ không chiếm chỗ riêng trong luồng này.");
                    }
                }
            }
            if (type == TransportType.AIR && passenger.getPassengerType() == PassengerType.INFANT && passenger.isSeparateSeat()) {
                throw new BusinessException("Luồng mô phỏng chỉ hỗ trợ em bé máy bay đi cùng người lớn, không có ghế riêng.");
            }
            if ((type == TransportType.TRAIN || sharesSeat(passenger, type)) && passenger.getBaggageKg() != 0)
                throw new BusinessException("Gói hành lý mua thêm chỉ áp dụng cho vé máy bay có chỗ riêng.");
        }
        if(seatCount(people,type)<1) throw new BusinessException("Đơn cần ít nhất một hành khách có chỗ riêng.");
    }
}
