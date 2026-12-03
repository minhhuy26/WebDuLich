package com.dulich.ticketmanagement.dto;

import com.dulich.ticketmanagement.entity.enums.PassengerType;
import com.dulich.ticketmanagement.entity.enums.PassengerTitle;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public class PassengerDto {

    @NotBlank(message = "Họ và tên hành khách không được để trống")
    private String fullName;

    private String idCard;

    @NotNull(message = "Vui lòng chọn giới tính hành khách")
    private PassengerTitle title;

    @NotNull(message = "Vui lòng nhập ngày sinh hành khách")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate birthDate;

    @NotNull(message = "Vui lòng chọn loại hành khách")
    private PassengerType passengerType = PassengerType.ADULT;

    private String seatNumber;

    private int baggageKg;

    private String returnSeatNumber;

    private Integer accompanyingPassengerIndex;
    private boolean separateSeat;

    public Integer getAccompanyingPassengerIndex() { return accompanyingPassengerIndex; }
    public void setAccompanyingPassengerIndex(Integer value) { accompanyingPassengerIndex = value; }
    public boolean isSeparateSeat() { return separateSeat; }
    public void setSeparateSeat(boolean value) { separateSeat = value; }

    public String getReturnSeatNumber() {
        return returnSeatNumber;
    }

    public void setReturnSeatNumber(String returnSeatNumber) {
        this.returnSeatNumber = returnSeatNumber;
    }

    public PassengerDto() {
    }

    public PassengerDto(String fullName, String idCard, PassengerType passengerType, String seatNumber) {
        this.fullName = fullName;
        this.idCard = idCard;
        this.passengerType = passengerType;
        this.seatNumber = seatNumber;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getIdCard() {
        return idCard;
    }

    public void setIdCard(String idCard) {
        this.idCard = idCard;
    }

    public PassengerType getPassengerType() {
        return passengerType;
    }

    public void setPassengerType(PassengerType passengerType) {
        this.passengerType = passengerType;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public void setSeatNumber(String seatNumber) {
        this.seatNumber = seatNumber;
    }

    public PassengerTitle getTitle() {
        return title;
    }

    public void setTitle(PassengerTitle title) {
        this.title = title;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public void setBirthDate(LocalDate birthDate) {
        this.birthDate = birthDate;
    }

    public int getBaggageKg() {
        return baggageKg;
    }

    public void setBaggageKg(int baggageKg) {
        this.baggageKg = baggageKg;
    }
}
