package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.PassengerDto;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.exception.BusinessException;
import java.time.LocalDate;
import java.time.Period;
import java.util.*;

public final class PassengerParty {
    private PassengerParty() {}
    public static boolean sharesSeat(PassengerDto passenger,TransportType type) {
        return passenger.getPassengerType()==PassengerType.INFANT && !(type==TransportType.TRAIN && passenger.isSeparateSeat());
    }
    public static int seatCount(List<PassengerDto> people,TransportType type) {
        return (int)people.stream().filter(p->!sharesSeat(p,type)).count();
    }
    public static void validate(List<PassengerDto> people,TransportType type,LocalDate departure) {
        boolean adult=people.stream().anyMatch(p->Period.between(p.getBirthDate(),departure).getYears()>=18);
        Map<Integer,Integer> children=new HashMap<>();
        for(PassengerDto p:people) {
            int age=Period.between(p.getBirthDate(),departure).getYears();
            if(age<(type==TransportType.AIR?14:10) && !adult)
                throw new BusinessException("Trẻ em cần đi cùng ít nhất một người từ đủ 18 tuổi trong cùng đơn.");
            if(p.getPassengerType()==PassengerType.INFANT) {
                if(type==TransportType.AIR && p.isSeparateSeat())
                    throw new BusinessException("Luồng mô phỏng chỉ hỗ trợ em bé máy bay đi cùng người lớn, không có ghế riêng.");
                Integer companion=p.getAccompanyingPassengerIndex();
                if(companion==null || companion<0 || companion>=people.size() || people.get(companion)==p
                        || Period.between(people.get(companion).getBirthDate(),departure).getYears()<18)
                    throw new BusinessException("Chọn người đi kèm từ đủ 18 tuổi cho mỗi trẻ nhỏ.");
                int limit=type==TransportType.AIR?1:2;
                if(sharesSeat(p,type) && children.merge(companion,1,Integer::sum)>limit)
                    throw new BusinessException("Mỗi người lớn được đi cùng tối đa "+limit+" trẻ không chiếm chỗ riêng trong luồng này.");
            }
            if((type==TransportType.TRAIN || sharesSeat(p,type)) && p.getBaggageKg()!=0)
                throw new BusinessException("Gói hành lý mua thêm chỉ áp dụng cho vé máy bay có chỗ riêng.");
        }
        if(seatCount(people,type)<1) throw new BusinessException("Đơn cần ít nhất một hành khách có chỗ riêng.");
    }
}
