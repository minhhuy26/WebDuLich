package com.dulich.ticketmanagement.dto;
import java.time.*;
import java.math.BigDecimal;
import jakarta.validation.constraints.*;
import com.dulich.ticketmanagement.entity.*;
import com.dulich.ticketmanagement.entity.enums.*;
import org.springframework.format.annotation.DateTimeFormat;
public class AppointmentBookingDto {
    @Size(max=50)
    private String bookingCode;
    public String getBookingCode(){return bookingCode;}
    public void setBookingCode(String v){bookingCode=v;}
    @Size(max=100)
    private String customerName;
    public String getCustomerName(){return customerName;}
    public void setCustomerName(String v){customerName=v;}
    @Size(max=20)
    private String phone;
    public String getPhone(){return phone;}
    public void setPhone(String v){phone=v;}
    @Email @Size(max=100)
    private String email;
    public String getEmail(){return email;}
    public void setEmail(String v){email=v;}
    @NotNull @DateTimeFormat(pattern="yyyy-MM-dd'T'HH:mm")
    private LocalDateTime preferredDate;
    public LocalDateTime getPreferredDate(){return preferredDate;}
    public void setPreferredDate(LocalDateTime v){preferredDate=v;}
    @NotNull
    private TransportType transportType=TransportType.AIR;
    public TransportType getTransportType(){return transportType;}
    public void setTransportType(TransportType v){transportType=v;}
    @Size(max=500)
    private String notes;
    public String getNotes(){return notes;}
    public void setNotes(String v){notes=v;}
    public Appointment toEntity(){Appointment result=new Appointment();
        result.setBookingCode(bookingCode);
        result.setCustomerName(customerName);
        result.setPhone(phone);
        result.setEmail(email);
        result.setPreferredDate(preferredDate);
        result.setTransportType(transportType);
        result.setNotes(notes);
        return result;
    }
}
