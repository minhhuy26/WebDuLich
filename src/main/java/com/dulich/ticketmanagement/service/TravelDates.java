package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Component
public class TravelDates {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final LocalDate firstDeparture;

    public TravelDates(@Value("${app.tickets.first-departure}") String firstDeparture) {
        this.firstDeparture = LocalDate.parse(firstDeparture);
    }

    public LocalDateTime earliestDeparture() {
        LocalDateTime now = LocalDateTime.now(VIETNAM);
        return now.toLocalDate().isBefore(firstDeparture) ? firstDeparture.atStartOfDay() : now;
    }

    public LocalDate minimumDate() {
        return earliestDeparture().toLocalDate();
    }

    public void checkDate(LocalDate date) {
        LocalDate minimum = minimumDate();
        if (date != null && date.isBefore(minimum)) {
            throw new BusinessException("Vui lòng chọn chuyến khởi hành từ ngày " + minimum.format(DISPLAY) + ".");
        }
    }
}
