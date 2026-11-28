package com.dulich.ticketmanagement.controller;

import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class NewsletterController {
    private record Subscription(@NotBlank @Email @Size(max = 254) String email) {}

    private final JdbcTemplate jdbc;
    private final Validator validator;

    public NewsletterController(JdbcTemplate jdbc, Validator validator) {
        this.jdbc = jdbc;
        this.validator = validator;
    }

    @PostMapping("/newsletter")
    public String subscribe(@RequestParam(defaultValue = "") String email, RedirectAttributes redirect) {
        Subscription subscription = new Subscription(email.strip().toLowerCase(Locale.ROOT));
        if (validator.validate(subscription).isEmpty()) {
            try {
                jdbc.update("INSERT INTO dbo.DangKyBanTin (email) VALUES (?)", subscription.email());
            } catch (DuplicateKeyException alreadySubscribed) {
                // Repeated submissions keep the original subscription.
            }
            redirect.addFlashAttribute("newsletterMessage", "Địa chỉ email của bạn đã được đăng ký nhận bản tin.");
        } else {
            redirect.addFlashAttribute("newsletterMessage", "Vui lòng nhập địa chỉ email hợp lệ.");
        }
        return "redirect:/#newsletter";
    }
}
