package com.dulich.ticketmanagement.exception;

public class BookingQuoteChangedException extends BusinessException {
    public BookingQuoteChangedException() {
        super("Tổng tiền đã thay đổi. Vui lòng kiểm tra giá mới rồi xác nhận để giữ chỗ.");
    }
}
