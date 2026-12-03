package com.dulich.ticketmanagement.dto;
import java.time.*;
import java.math.BigDecimal;
import jakarta.validation.constraints.*;
import com.dulich.ticketmanagement.entity.*;
import com.dulich.ticketmanagement.entity.enums.*;
import org.springframework.format.annotation.DateTimeFormat;
public class TicketInventoryDto {
    @NotNull
    private TransportType transportType;
    public TransportType getTransportType(){return transportType;}
    public void setTransportType(TransportType v){transportType=v;}
    @NotBlank @Size(max=50)
    private String vehicleCode;
    public String getVehicleCode(){return vehicleCode;}
    public void setVehicleCode(String v){vehicleCode=v;}
    @NotBlank @Size(max=100)
    private String vehicleName;
    public String getVehicleName(){return vehicleName;}
    public void setVehicleName(String v){vehicleName=v;}
    @NotBlank @Size(max=100)
    private String departurePlace;
    public String getDeparturePlace(){return departurePlace;}
    public void setDeparturePlace(String v){departurePlace=v;}
    @NotBlank @Size(max=100)
    private String arrivalPlace;
    public String getArrivalPlace(){return arrivalPlace;}
    public void setArrivalPlace(String v){arrivalPlace=v;}
    @NotBlank @Size(max=50)
    private String seatNumber;
    public String getSeatNumber(){return seatNumber;}
    public void setSeatNumber(String v){seatNumber=v;}
    @NotBlank @Size(max=50)
    private String seatClass;
    public String getSeatClass(){return seatClass;}
    public void setSeatClass(String v){seatClass=v;}
    @NotNull @DecimalMin("0")
    private BigDecimal basePrice=BigDecimal.ZERO;
    public BigDecimal getBasePrice(){return basePrice;}
    public void setBasePrice(BigDecimal v){basePrice=v;}
    @NotNull @DecimalMin("0")
    private BigDecimal extraFee=BigDecimal.ZERO;
    public BigDecimal getExtraFee(){return extraFee;}
    public void setExtraFee(BigDecimal v){extraFee=v;}
    public TripSeat toEntity(){TripSeat result=new TripSeat();
        result.setTransportType(transportType);
        result.setVehicleCode(vehicleCode);
        result.setVehicleName(vehicleName);
        result.setDeparturePlace(departurePlace);
        result.setArrivalPlace(arrivalPlace);
        result.setSeatNumber(seatNumber);
        result.setSeatClass(seatClass);
        result.setBasePrice(basePrice);
        result.setExtraFee(extraFee);
        return result;
    }
}
