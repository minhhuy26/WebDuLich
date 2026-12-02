package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.service.NewsletterService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class NewsletterController {
    private final NewsletterService newsletter;

    public NewsletterController(NewsletterService newsletter) {
        this.newsletter = newsletter;
    }

    @PostMapping("/newsletter")
    public String subscribe(@RequestParam(defaultValue = "") String email, RedirectAttributes redirect) {
        redirect.addFlashAttribute("newsletterMessage", newsletter.subscribe(email)
                ? "Địa chỉ email của bạn đã được đăng ký nhận bản tin."
                : "Vui lòng nhập địa chỉ email hợp lệ.");
        return "redirect:/#newsletter";
    }
}
