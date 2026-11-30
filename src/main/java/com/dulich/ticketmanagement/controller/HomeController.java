package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.dto.SystemStatsDto;
import com.dulich.ticketmanagement.dto.TicketSearchDto;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.repository.*;
import com.dulich.ticketmanagement.service.TicketOperationsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import javax.sql.DataSource;
import java.sql.Connection;

@Controller
public class HomeController {

    private static final Logger log = LoggerFactory.getLogger(HomeController.class);

    private final UserRepository userRepository;
    private final ReservationRepository reservationRepository;
    private final TransDetailRepository transDetailRepository;
    private final DataSource dataSource;
    private final TicketOperationsService ticketOperations;

    @Autowired
    public HomeController(UserRepository userRepository,
                          ReservationRepository reservationRepository,
                          TransDetailRepository transDetailRepository,
                          DataSource dataSource, TicketOperationsService ticketOperations) {
        this.userRepository = userRepository;
        this.reservationRepository = reservationRepository;
        this.transDetailRepository = transDetailRepository;
        this.dataSource = dataSource;
        this.ticketOperations = ticketOperations;
    }

    @GetMapping("/")
    public String index(Model model) {
        SystemStatsDto stats = new SystemStatsDto();

        try (Connection conn = dataSource.getConnection()) {
            stats.setDatabaseConnected(true);
            stats.setDatabaseUrl(conn.getMetaData().getURL());
            stats.setDatabaseName(conn.getCatalog());
            stats.setUserCount(userRepository.count());
            stats.setCustomerCount(reservationRepository.count());
            stats.setBookingCount(reservationRepository.count());
            stats.setPaymentCount(transDetailRepository.count());
            stats.setConsultationCount(reservationRepository.countByHasConsultationTrue());
        } catch (Exception ex) {
            log.error("Không thể kết nối CSDL khi tải trang chủ: {}", ex.getMessage());
            stats.setDatabaseConnected(false);
            stats.setDatabaseUrl("Chưa thể kết nối cơ sở dữ liệu.");
        }

        model.addAttribute("stats", stats);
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
