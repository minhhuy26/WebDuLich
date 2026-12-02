package com.dulich.ticketmanagement.service;

import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class NewsletterService {
    private record Subscription(@NotBlank @Email @Size(max = 254) String email) {}

    private final JdbcTemplate jdbc;
    private final Validator validator;

    public NewsletterService(JdbcTemplate jdbc, Validator validator) {
        this.jdbc = jdbc;
        this.validator = validator;
    }

    public boolean subscribe(String email) {
        Subscription subscription = new Subscription(email.strip().toLowerCase(Locale.ROOT));
        if (!validator.validate(subscription).isEmpty()) return false;
        try {
            jdbc.update("INSERT INTO DangKyBanTin (email) VALUES (?)", subscription.email());
        } catch (DuplicateKeyException alreadySubscribed) {
            // Repeated submissions keep the original subscription.
        }
        return true;
    }
}
