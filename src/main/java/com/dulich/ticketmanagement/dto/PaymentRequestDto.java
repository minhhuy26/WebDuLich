package com.dulich.ticketmanagement.dto;

import com.dulich.ticketmanagement.entity.enums.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public class PaymentRequestDto {

    @NotBlank(message = "Mã đơn đặt vé không được để trống")
    @Size(max = 30)
    private String bookingCode;

    @NotNull(message = "Vui lòng chọn phương thức thanh toán")
    private PaymentMethod paymentMethod = PaymentMethod.VNPAY;

    private BigDecimal amount;
    private BigDecimal reviewedAmount;

    private boolean simulateFailure;

    private String customerPhone;

    @Size(max = 255)
    private String note;

    public PaymentRequestDto() {
    }

    public PaymentRequestDto(String bookingCode, PaymentMethod paymentMethod, BigDecimal amount) {
        this.bookingCode = bookingCode;
        this.paymentMethod = paymentMethod;
        this.amount = amount;
    }

    public String getBookingCode() {
        return bookingCode;
    }

    public void setBookingCode(String bookingCode) {
        this.bookingCode = bookingCode;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(PaymentMethod paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public BigDecimal getReviewedAmount() {
        return reviewedAmount;
    }

    public void setReviewedAmount(BigDecimal reviewedAmount) {
        this.reviewedAmount = reviewedAmount;
    }

    public boolean isSimulateFailure() {
        return simulateFailure;
    }

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public void setCustomerPhone(String customerPhone) {
        this.customerPhone = customerPhone;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }
}
