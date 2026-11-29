package com.dulich.ticketmanagement.config;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.TicketRepository;
import com.dulich.ticketmanagement.repository.TransDetailRepository;
import com.dulich.ticketmanagement.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Tự động nạp toàn bộ dữ liệu mẫu (tài khoản, kho vé, lịch khứ hồi, đơn đặt chỗ và giao dịch)
 * khi chạy profile "render" với database PostgreSQL trống. Không chạy ở môi trường local SQL Server.
 */
@Configuration
@Profile("render")
public class RenderSeedConfig {

    private static final Logger log = LoggerFactory.getLogger(RenderSeedConfig.class);

    @Bean
    public CommandLineRunner renderDataSeeder(
            UserRepository userRepository,
            TicketRepository ticketRepository,
            ReservationRepository reservationRepository,
            TransDetailRepository transDetailRepository,
            PasswordEncoder passwordEncoder) {
        return args -> seedIfEmpty(userRepository, ticketRepository, reservationRepository, transDetailRepository, passwordEncoder);
    }

    @Transactional
    protected void seedIfEmpty(
            UserRepository userRepository,
            TicketRepository ticketRepository,
            ReservationRepository reservationRepository,
            TransDetailRepository transDetailRepository,
            PasswordEncoder passwordEncoder) {
        if (ticketRepository.count() > 0) {
            log.info("PostgreSQL đã có dữ liệu vé ({} vé), bỏ qua bước nạp dữ liệu mẫu.", ticketRepository.count());
            return;
        }

        User admin = findOrCreateUser(userRepository, passwordEncoder,
                "admin", "admin123", "Quản Trị Viên Hệ Thống", "admin@dulich.vn", "0901000001", UserRole.ROLE_ADMIN);
        User operatorMai = findOrCreateUser(userRepository, passwordEncoder,
                "operator_mai", "operator123", "Nguyễn Thị Mai (Điều hành vé)", "mai.operator@dulich.vn", "0902000002", UserRole.ROLE_OPERATOR);
        User agentSaigon = findOrCreateUser(userRepository, passwordEncoder,
                "agent_saigontour", "agent123", "Đại Lý Du Lịch Sài Gòn", "contact@saigontour.vn", "0903000003", UserRole.ROLE_AGENT);
        User travelerAn = findOrCreateUser(userRepository, passwordEncoder,
                "traveler_an", "traveler123", "Trần Văn An (Du khách)", "an.tran@gmail.com", "0912345678", UserRole.ROLE_TRAVELER);

        LocalDateTime now = LocalDateTime.now();
        List<Ticket> availableTickets = new ArrayList<>();

        // Vé máy bay mẫu (data.sql)
        availableTickets.add(createAvailableTicket(TransportType.AIR, "VN210", "Vietnam Airlines Airbus A321",
                "Hà Nội (HAN)", "TP. Hồ Chí Minh (SGN)", now.plusDays(3), 130, "12A", "ECONOMY", 1500000, 120000));
        availableTickets.add(createAvailableTicket(TransportType.AIR, "VN210", "Vietnam Airlines Airbus A321",
                "Hà Nội (HAN)", "TP. Hồ Chí Minh (SGN)", now.plusDays(3), 130, "12B", "ECONOMY", 1500000, 120000));
        availableTickets.add(createAvailableTicket(TransportType.AIR, "VN210", "Vietnam Airlines Airbus A321",
                "Hà Nội (HAN)", "TP. Hồ Chí Minh (SGN)", now.plusDays(3), 130, "02A", "BUSINESS", 3200000, 120000));
        availableTickets.add(createAvailableTicket(TransportType.AIR, "VJ134", "Vietjet Air Airbus A320",
                "Hà Nội (HAN)", "Đà Nẵng (DAD)", now.plusDays(2), 80, "15C", "ECONOMY", 980000, 120000));
        availableTickets.add(createAvailableTicket(TransportType.AIR, "QH203", "Bamboo Airways Embraer 190",
                "Hà Nội (HAN)", "Phú Quốc (PQC)", now.plusDays(5), 135, "08A", "ECONOMY", 1850000, 120000));
        availableTickets.add(createAvailableTicket(TransportType.AIR, "VN211", "Vietnam Airlines Airbus A321",
                "Sài Gòn (SGN)", "Hà Nội (HAN)", now.plusDays(2), 130, "16A", "ECONOMY", 1550000, 120000));
        availableTickets.add(createAvailableTicket(TransportType.AIR, "VJ135", "Vietjet Air Airbus A320",
                "Đà Nẵng (DAD)", "Hà Nội (HAN)", now.plusDays(3), 80, "11B", "ECONOMY", 950000, 120000));
        availableTickets.add(createAvailableTicket(TransportType.AIR, "QH204", "Bamboo Airways Embraer 190",
                "Phú Quốc (PQC)", "Hà Nội (HAN)", now.plusDays(4), 135, "07C", "ECONOMY", 1890000, 120000));

        // Vé tàu hỏa mẫu (data.sql)
        availableTickets.add(createAvailableTicket(TransportType.TRAIN, "SE1", "Đoàn Tàu Thống Nhất SE1",
                "Ga Hà Nội", "Ga Đà Nẵng", now.plusDays(2), 16 * 60, "Toa 2 - Ghế 15", "SOFT_SEAT", 580000, 10000));
        availableTickets.add(createAvailableTicket(TransportType.TRAIN, "SE1", "Đoàn Tàu Thống Nhất SE1",
                "Ga Hà Nội", "Ga Đà Nẵng", now.plusDays(2), 16 * 60, "Toa 4 - Giường 11", "SLEEPER_4", 950000, 10000));
        availableTickets.add(createAvailableTicket(TransportType.TRAIN, "SE3", "Đoàn Tàu Thống Nhất SE3",
                "Ga Hà Nội", "Ga Sài Gòn", now.plusDays(4), 30 * 60, "Toa 5 - Giường 08 VIP", "SLEEPER_4", 1350000, 10000));
        availableTickets.add(createAvailableTicket(TransportType.TRAIN, "SE5", "Đoàn Tàu Thống Nhất SE5",
                "Ga Hà Nội", "Ga Huế", now.plusDays(3), 13 * 60, "Toa 3 - Ghế 22", "SOFT_SEAT", 490000, 10000));
        availableTickets.add(createAvailableTicket(TransportType.TRAIN, "SE2", "Đoàn Tàu Thống Nhất SE2",
                "Ga Sài Gòn", "Ga Hà Nội", now.plusDays(2), 30 * 60, "Toa 3 - Giường 09 VIP", "SLEEPER_4", 1350000, 10000));
        availableTickets.add(createAvailableTicket(TransportType.TRAIN, "SE4", "Đoàn Tàu Thống Nhất SE4",
                "Ga Đà Nẵng", "Ga Hà Nội", now.plusDays(3), 16 * 60, "Toa 2 - Ghế 18", "SOFT_SEAT", 580000, 10000));

        // Vé khứ hồi bổ sung (demo_round_trip.sql)
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        for (int n = 1; n <= 5; n++) {
            String airSeat = "12" + (char) ('A' + n - 1);
            String trainSeat = "Toa 2 - Ghế " + n;
            availableTickets.add(createAvailableTicket(TransportType.AIR, "VN320", "Vietnam Airlines",
                    "Hà Nội (HAN)", "TP. Hồ Chí Minh (SGN)", todayStart.plusDays(2).plusHours(9), 120, airSeat, "ECONOMY", 1500000, 120000));
            availableTickets.add(createAvailableTicket(TransportType.AIR, "VN321", "Vietnam Airlines",
                    "TP. Hồ Chí Minh (SGN)", "Hà Nội (HAN)", todayStart.plusDays(5).plusHours(16), 120, airSeat, "ECONOMY", 1450000, 120000));
            availableTickets.add(createAvailableTicket(TransportType.TRAIN, "SE7", "Tàu Thống Nhất SE7",
                    "Ga Hà Nội", "Ga Đà Nẵng", todayStart.plusDays(2).plusHours(8), 16 * 60, trainSeat, "SOFT_SEAT", 580000, 10000));
            availableTickets.add(createAvailableTicket(TransportType.TRAIN, "SE8", "Tàu Thống Nhất SE8",
                    "Ga Đà Nẵng", "Ga Hà Nội", todayStart.plusDays(5).plusHours(14), 16 * 60, trainSeat, "SOFT_SEAT", 560000, 10000));
        }

        ticketRepository.saveAll(availableTickets);

        // Đơn đặt chỗ, vé đã xuất và giao dịch mẫu (data.sql)
        if (reservationRepository.count() == 0) {
            Reservation res1 = new Reservation();
            res1.setBookingCode("RES-202611-0001");
            res1.setUser(travelerAn);
            res1.setCustomerName("Trần Văn An");
            res1.setCustomerPhone("0912345678");
            res1.setCustomerEmail("an.tran@gmail.com");
            res1.setTransportType(TransportType.AIR);
            res1.setDeparturePlace("Hà Nội (HAN)");
            res1.setArrivalPlace("TP. Hồ Chí Minh (SGN)");
            res1.setDepartureDate(now.plusDays(7));
            res1.setIsRoundTrip(false);
            res1.setPassengerCount(1);
            res1.setTotalAmount(BigDecimal.valueOf(1620000));
            res1.setStatus(ReservationStatus.CONFIRMED);
            res1.setHoldExpiresAt(now.plusHours(1));
            res1.setHasConsultation(true);
            res1.setConsultationDate(now.plusDays(2));
            res1.setConsultationNotes("Tư vấn thêm hành lý ký gửi quá cước và dịch vụ đón tiễn sân bay");
            res1.setConsultationStatus(AppointmentStatus.CONFIRMED);
            res1.setAssignedConsultant(operatorMai);
            res1 = reservationRepository.save(res1);

            Ticket issuedAir = createAvailableTicket(TransportType.AIR, "VN210", "Vietnam Airlines Airbus A321",
                    "Hà Nội (HAN)", "TP. Hồ Chí Minh (SGN)", now.plusDays(7), 130, "14C", "ECONOMY", 1500000, 120000);
            issuedAir.setReservation(res1);
            issuedAir.setPassengerName("Trần Văn An");
            issuedAir.setIdCard("001200001234");
            issuedAir.setTicketCode("ETK-AIR-998822");
            issuedAir.setQrCodeData("VERIFY:ETK-AIR-998822|RES-202611-0001|VN210|14C|TRAN VAN AN");
            issuedAir.setStatus(TicketStatus.ISSUED);
            ticketRepository.save(issuedAir);

            transDetailRepository.save(new TransDetail(
                    res1, "PAY-202611-9988", BigDecimal.valueOf(1620000),
                    PaymentMethod.VNPAY, PaymentStatus.SUCCESS, "VNPAY-REF-88776655",
                    "Thanh toán thành công qua VNPAY-QR mã đơn RES-202611-0001"));

            Reservation res2 = new Reservation();
            res2.setBookingCode("RES-202611-0002");
            res2.setUser(agentSaigon);
            res2.setCustomerName("Đại Lý Du Lịch Sài Gòn");
            res2.setCustomerPhone("0903000003");
            res2.setCustomerEmail("contact@saigontour.vn");
            res2.setTransportType(TransportType.TRAIN);
            res2.setDeparturePlace("Ga Hà Nội");
            res2.setArrivalPlace("Ga Sài Gòn");
            res2.setDepartureDate(now.plusDays(10));
            res2.setIsRoundTrip(false);
            res2.setPassengerCount(1);
            res2.setTotalAmount(BigDecimal.valueOf(1360000));
            res2.setStatus(ReservationStatus.CONFIRMED);
            res2.setHoldExpiresAt(now.plusHours(1));
            res2.setHasConsultation(true);
            res2.setConsultationDate(now.plusDays(3));
            res2.setConsultationNotes("Tư vấn xuất hóa đơn VAT điện tử cho đoàn công tác");
            res2.setConsultationStatus(AppointmentStatus.PENDING);
            res2 = reservationRepository.save(res2);

            Ticket issuedTrain = createAvailableTicket(TransportType.TRAIN, "SE3", "Đoàn Tàu Thống Nhất SE3",
                    "Ga Hà Nội", "Ga Sài Gòn", now.plusDays(10), 30 * 60, "Toa 5 - Giường 09 VIP", "SLEEPER_4", 1350000, 10000);
            issuedTrain.setReservation(res2);
            issuedTrain.setPassengerName("Nguyễn Văn Bình");
            issuedTrain.setIdCard("079200004567");
            issuedTrain.setTicketCode("ETK-TRN-776655");
            issuedTrain.setQrCodeData("VERIFY:ETK-TRN-776655|RES-202611-0002|SE3|G09|NGUYEN VAN BINH");
            issuedTrain.setStatus(TicketStatus.ISSUED);
            ticketRepository.save(issuedTrain);

            transDetailRepository.save(new TransDetail(
                    res2, "PAY-202611-9989", BigDecimal.valueOf(1360000),
                    PaymentMethod.BANK_TRANSFER, PaymentStatus.SUCCESS, "MB-REF-44332211",
                    "Chuyển khoản VietQR thành công mã đơn RES-202611-0002"));
        }

        log.info("Đã nạp thành công dữ liệu mẫu lên PostgreSQL ({} vé, {} đơn đặt chỗ, tài khoản admin={}).",
                ticketRepository.count(), reservationRepository.count(), admin.getUsername());
    }

    private User findOrCreateUser(UserRepository repo, PasswordEncoder encoder,
                                 String username, String rawPassword, String fullName,
                                 String email, String phone, UserRole role) {
        return repo.findByUsername(username).orElseGet(() -> {
            User user = new User();
            user.setUsername(username);
            user.setPassword(encoder.encode(rawPassword));
            user.setFullName(fullName);
            user.setEmail(email);
            user.setPhone(phone);
            user.setRole(role);
            user.setStatus(true);
            return repo.save(user);
        });
    }

    private Ticket createAvailableTicket(TransportType type, String code, String vehicleName,
                                         String departure, String arrival, LocalDateTime departureTime,
                                         int durationMinutes, String seatNumber, String seatClass,
                                         long basePrice, long serviceFee) {
        Ticket ticket = new Ticket();
        ticket.setTransportType(type);
        ticket.setVehicleCode(code);
        ticket.setVehicleName(vehicleName);
        ticket.setRouteInfo(departure + " ➔ " + arrival);
        ticket.setDeparturePlace(departure);
        ticket.setArrivalPlace(arrival);
        ticket.setDepartureTime(departureTime);
        ticket.setArrivalTime(departureTime.plusMinutes(durationMinutes));
        ticket.setSeatNumber(seatNumber);
        ticket.setSeatClass(seatClass);
        ticket.setPassengerType(PassengerType.ADULT);
        ticket.setBasePrice(BigDecimal.valueOf(basePrice));
        ticket.setServiceFee(BigDecimal.valueOf(serviceFee));
        ticket.setExtraFee(BigDecimal.ZERO);
        ticket.setFinalPrice(BigDecimal.valueOf(basePrice + serviceFee));
        ticket.setStatus(TicketStatus.AVAILABLE);
        return ticket;
    }
}
