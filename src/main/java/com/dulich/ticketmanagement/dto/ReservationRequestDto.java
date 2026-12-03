package com.dulich.ticketmanagement.dto;

import com.dulich.ticketmanagement.entity.enums.TransportType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class ReservationRequestDto {
    @NotBlank(message = "Phiên đặt vé không hợp lệ. Vui lòng mở lại form đặt vé.")
    @Pattern(regexp = "[a-f0-9\\-]{36}", message = "Phiên đặt vé không hợp lệ.")
    private String requestKey = java.util.UUID.randomUUID().toString();
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String value) { requestKey = value; }
    public static final String PHONE_FORMAT = "0[0-9]{9}";
    public static final String PHONE_FORMAT_ERROR = "Số điện thoại phải có 10 chữ số và bắt đầu bằng 0.";

    @NotNull(message = "Vui lòng chọn chuyến đi")
    private Long ticketId; // ID của vé/chuyến đã chọn từ kho

    @NotNull(message = "Loại phương tiện không được để trống")
    private TransportType transportType;

    @NotBlank(message = "Số hiệu chuyến không được để trống")
    private String vehicleCode;

    private String vehicleName;

    @NotBlank(message = "Điểm khởi hành không được để trống")
    private String departurePlace;

    @NotBlank(message = "Điểm đến không được để trống")
    private String arrivalPlace;

    @NotNull(message = "Ngày khởi hành không được để trống")
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate departureDate;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate returnDate;

    private Long returnTicketId;

    private boolean roundTrip = false;

    @NotNull(message = "Vui lòng xem tổng tiền trước khi giữ chỗ.")
    @DecimalMin(value = "0", message = "Tổng tiền không hợp lệ.")
    private BigDecimal quotedTotal;

    public BigDecimal getQuotedTotal() {
        return quotedTotal;
    }

    public void setQuotedTotal(BigDecimal quotedTotal) {
        this.quotedTotal = quotedTotal;
    }

    @NotBlank(message = "Họ và tên người đặt không được để trống")
    private String customerName;

    @NotBlank(message = "Số điện thoại người đặt không được để trống")
    @Pattern(regexp = "(?:" + PHONE_FORMAT + ")?", message = PHONE_FORMAT_ERROR)
    private String customerPhone;

    private boolean bookerIsPassenger;

    public boolean isBookerIsPassenger() { return bookerIsPassenger; }
    public void setBookerIsPassenger(boolean bookerIsPassenger) { this.bookerIsPassenger = bookerIsPassenger; }

    @NotBlank(message = "Email không được để trống")
    @Email(message = "Email không đúng định dạng")
    private String customerEmail;

    private String seatClass = "ECONOMY";
    private Long tripId;
    private Long returnTripId;
    private String returnSeatClass;

    public Long getTripId() { return tripId; }
    public void setTripId(Long value) { tripId = value; }
    public Long getReturnTripId() { return returnTripId; }
    public void setReturnTripId(Long value) { returnTripId = value; }
    public String getReturnSeatClass() { return returnSeatClass; }
    public void setReturnSeatClass(String value) { returnSeatClass = value; }

    @NotEmpty(message = "Phải có ít nhất 1 hành khách trong đơn đặt vé")
    @Valid
    private List<PassengerDto> passengers = new ArrayList<>();

    public ReservationRequestDto() {
    }

    public Long getReturnTicketId() {
        return returnTicketId;
    }

    public void setReturnTicketId(Long returnTicketId) {
        this.returnTicketId = returnTicketId;
    }

    public Long getTicketId() {
        return ticketId;
    }

    public void setTicketId(Long ticketId) {
        this.ticketId = ticketId;
    }

    public TransportType getTransportType() {
        return transportType;
    }

    public void setTransportType(TransportType transportType) {
        this.transportType = transportType;
    }

    public String getVehicleCode() {
        return vehicleCode;
    }

    public void setVehicleCode(String vehicleCode) {
        this.vehicleCode = vehicleCode;
    }

    public String getVehicleName() {
        return vehicleName;
    }

    public void setVehicleName(String vehicleName) {
        this.vehicleName = vehicleName;
    }

    public String getDeparturePlace() {
        return departurePlace;
    }

    public void setDeparturePlace(String departurePlace) {
        this.departurePlace = departurePlace;
    }

    public String getArrivalPlace() {
        return arrivalPlace;
    }

    public void setArrivalPlace(String arrivalPlace) {
        this.arrivalPlace = arrivalPlace;
    }

    public LocalDate getDepartureDate() {
        return departureDate;
    }

    public void setDepartureDate(LocalDate departureDate) {
        this.departureDate = departureDate;
    }

    public LocalDate getReturnDate() {
        return returnDate;
    }

    public void setReturnDate(LocalDate returnDate) {
        this.returnDate = returnDate;
    }

    public boolean isRoundTrip() {
        return roundTrip;
    }

    public void setRoundTrip(boolean roundTrip) {
        this.roundTrip = roundTrip;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public void setCustomerPhone(String customerPhone) {
        this.customerPhone = customerPhone == null ? null : customerPhone.strip();
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public void setCustomerEmail(String customerEmail) {
        this.customerEmail = customerEmail;
    }

    public String getSeatClass() {
        return seatClass;
    }

    public void setSeatClass(String seatClass) {
        this.seatClass = seatClass;
    }

    public List<PassengerDto> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<PassengerDto> passengers) {
        this.passengers = passengers;
    }
}
