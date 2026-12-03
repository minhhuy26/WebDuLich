package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.dto.TicketSearchDto;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.service.TicketOperationsService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    private final TicketOperationsService ticketOperations;

    public HomeController(TicketOperationsService ticketOperations) {
        this.ticketOperations = ticketOperations;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("searchDto", new TicketSearchDto());
        model.addAttribute("transportTypes", TransportType.values());
        model.addAttribute("appName", "Hệ Thống Quản Lý Đặt Vé Du Lịch");
        model.addAttribute("appVersion", "2.0.0-ENTERPRISE");
        model.addAttribute("javaVersion", System.getProperty("java.version"));

        return "home";
    }

    @GetMapping("/policies")
    public String policies(Model model) {
        model.addAttribute("airRules", ticketOperations.getPolicy(TransportType.AIR));
        model.addAttribute("trainRules", ticketOperations.getPolicy(TransportType.TRAIN));
        return "policy/policies";
    }
}
