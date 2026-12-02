package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Appointment;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.ReservationApproval;
import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.PaymentMethod;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.entity.enums.UserRole;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.repository.UserRepository;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.TicketRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AdminOperationsService {

    private static final Set<UserRole> APPROVER_ROLES = Set.of(UserRole.ROLE_ADMIN, UserRole.ROLE_OPERATOR);

    private final EntityManager entityManager;
    private final UserRepository userRepository;
    private final ReservationRepository reservations;
    private final TicketRepository tickets;
    private final AppointmentService appointments;

    public AdminOperationsService(EntityManager entityManager, UserRepository userRepository,
                                  ReservationRepository reservations, TicketRepository tickets, AppointmentService appointments) {
        this.entityManager = entityManager;
        this.userRepository = userRepository;
        this.reservations = reservations;
        this.tickets = tickets;
        this.appointments = appointments;
    }

    public Dashboard dashboard() {
        BigDecimal revenue = reservations.calculateTotalRevenue();
        return new Dashboard(reservations.count(), reservations.countByStatus(ReservationStatus.CONFIRMED),
                reservations.countByStatus(ReservationStatus.CREATED), revenue == null ? BigDecimal.ZERO : revenue,
                appointments.count(), appointments.countPending(), tickets.count(), userRepository.count(),
                reservations.findAllWithDetails().stream().limit(10).toList(),
                appointments.findAll().stream().limit(5).toList(),
                appointments.findStandalone(null).stream().limit(5).toList());
    }

    public record Dashboard(long totalReservations, long confirmedCount, long holdingCount, BigDecimal totalRevenue,
                            long totalAppointments, long pendingAppointments, long totalTickets, long totalUsers,
                            List<Reservation> recentReservations, List<Reservation> recentAppointments,
                            List<Appointment> recentStandaloneAppointments) {}

    public ReservationsPage listReservations(TransportType type, ReservationStatus status) {
        List<Reservation> orders;
        if (type != null) {
            orders = reservations.findByTransportTypeOrderByCreatedAtDesc(type);
        } else if (status != null) {
            orders = reservations.findByStatusOrderByCreatedAtDesc(status);
        } else {
            orders = reservations.findAllWithDetails();
        }
        Map<Long, ReservationApproval> approvals = approvals();
        return new ReservationsPage(orders, approvals, approvableIds(orders, approvals.keySet()));
    }

    public record ReservationsPage(List<Reservation> reservations, Map<Long, ReservationApproval> approvals,
                                   Set<Long> approvableIds) {}

    @Transactional
    public void approveReservation(String bookingCode, String staffUsername) {
        User approver = userRepository.findByUsername(staffUsername)
                .filter(user -> Boolean.TRUE.equals(user.getStatus()) && APPROVER_ROLES.contains(user.getRole()))
                .orElseThrow(() -> new BusinessException("Tài khoản không có quyền duyệt đơn."));
        Reservation reservation = entityManager.createQuery("""
                SELECT r FROM Reservation r WHERE r.bookingCode = :bookingCode
                """, Reservation.class)
                .setParameter("bookingCode", bookingCode)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList().stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn đặt chỗ."));

        // The order row serializes approvals with payment, expiration and cancellation.
        LocalDateTime now = LocalDateTime.now();
        if (!canApprove(reservation, now)) {
            throw new BusinessException("Đơn đã hủy, hết thời gian giữ chỗ hoặc đã khởi hành.");
        }
        if (entityManager.find(ReservationApproval.class, reservation.getId()) == null) {
            entityManager.persist(new ReservationApproval(reservation, approver, now));
        }
    }

    public Set<Long> approvableIds(List<Reservation> reservations, Set<Long> approvedIds) {
        LocalDateTime now = LocalDateTime.now();
        return reservations.stream()
                .filter(reservation -> !approvedIds.contains(reservation.getId()) && canApprove(reservation, now))
                .map(Reservation::getId)
                .collect(Collectors.toUnmodifiableSet());
    }

    public Map<Long, ReservationApproval> approvals() {
        return entityManager.createQuery("""
                SELECT a FROM ReservationApproval a JOIN FETCH a.approvedBy
                """, ReservationApproval.class).getResultList().stream()
                .collect(Collectors.toMap(ReservationApproval::getReservationId, Function.identity()));
    }

    public String exportRevenue(LocalDate from, LocalDate through) {
        ReportPeriod period = new ReportPeriod(from, through);
        List<TransDetail> transactions = entityManager.createQuery("""
                SELECT t FROM TransDetail t JOIN FETCH t.reservation
                WHERE t.transactionTime >= :start AND t.transactionTime < :end
                ORDER BY t.transactionTime, t.id
                """, TransDetail.class)
                .setParameter("start", period.start()).setParameter("end", period.end()).getResultList();

        StringBuilder csv = new StringBuilder("\uFEFF");
        row(csv, "Thời gian ghi nhận", "Mã giao dịch", "Mã đơn", "Phương tiện", "Nguồn giao dịch", "Trạng thái",
                "Giá trị giao dịch (VND)", "Thu VNPAY Sandbox (VND)", "Thu mô phỏng/cũ (VND)",
                "Hoàn tiền ghi sổ nội bộ (VND)", "Đề nghị hoàn tiền chờ đối soát (VND)", "Ghi chú");
        for (TransDetail transaction : transactions) {
            PaymentStatus status = transaction.getPaymentStatus();
            BigDecimal amount = transaction.getAmount();
            boolean gatewayTransaction = transaction.getPaymentMethod() == PaymentMethod.VNPAY &&
                    transaction.getPaymentCode().equals("VNP" + transaction.getReservation().getId());
            boolean refundRequest = status == PaymentStatus.PENDING && transaction.getPaymentMethod() == PaymentMethod.VNPAY &&
                    transaction.getPaymentCode().startsWith("REFUND-") && transaction.getNote() != null &&
                    transaction.getNote().startsWith("Yêu cầu hoàn tiền VNPAY Sandbox");
            BigDecimal sandboxReceipt = gatewayTransaction && status == PaymentStatus.SUCCESS ? amount : BigDecimal.ZERO;
            BigDecimal legacyReceipt = !gatewayTransaction && status == PaymentStatus.SUCCESS ? amount : BigDecimal.ZERO;
            row(csv, transaction.getTransactionTime(), transaction.getPaymentCode(),
                    transaction.getReservation().getBookingCode(), transaction.getReservation().getTransportType().getShortName(),
                    gatewayTransaction || refundRequest ? "VNPAY Sandbox" : "Nội bộ / dữ liệu cũ", status.getDisplayName(),
                    amount, sandboxReceipt, legacyReceipt, status == PaymentStatus.REFUNDED ? amount : BigDecimal.ZERO,
                    refundRequest ? amount : BigDecimal.ZERO, transaction.getNote());
        }
        return csv.toString();
    }

    public String exportOperations(LocalDate from, LocalDate through) {
        ReportPeriod period = new ReportPeriod(from, through);
        List<Reservation> reservations = entityManager.createQuery("""
                SELECT r FROM Reservation r
                WHERE r.createdAt >= :start AND r.createdAt < :end
                ORDER BY r.createdAt, r.id
                """, Reservation.class)
                .setParameter("start", period.start()).setParameter("end", period.end()).getResultList();
        Map<Long, ReservationApproval> approvals = entityManager.createQuery("""
                SELECT a FROM ReservationApproval a JOIN FETCH a.approvedBy
                WHERE a.reservation.createdAt >= :start AND a.reservation.createdAt < :end
                """, ReservationApproval.class)
                .setParameter("start", period.start()).setParameter("end", period.end()).getResultList().stream()
                .collect(Collectors.toMap(ReservationApproval::getReservationId, Function.identity()));

        StringBuilder csv = new StringBuilder("\uFEFF");
        row(csv, "Ngày tạo đơn", "Mã đơn", "Phương tiện", "Điểm đi", "Điểm đến", "Khởi hành", "Số khách",
                "Giá trị đơn (VND)", "Trạng thái hiện tại", "Duyệt nghiệp vụ", "Người duyệt", "Thời điểm duyệt");
        for (Reservation reservation : reservations) {
            ReservationApproval approval = approvals.get(reservation.getId());
            row(csv, reservation.getCreatedAt(), reservation.getBookingCode(), reservation.getTransportType().getShortName(),
                    reservation.getDeparturePlace(), reservation.getArrivalPlace(), reservation.getDepartureDate(),
                    reservation.getPassengerCount(), reservation.getTotalAmount(), reservation.getStatus().getDisplayName(),
                    approval == null ? "Chưa duyệt" : "Đã duyệt",
                    approval == null ? null : approval.getApprovedBy().getFullName(),
                    approval == null ? null : approval.getApprovedAt());
        }
        return csv.toString();
    }

    private static boolean canApprove(Reservation reservation, LocalDateTime now) {
        if (reservation.getStatus() == ReservationStatus.CREATED) {
            LocalDateTime deadline = reservation.getPaymentDeadline();
            return deadline != null && deadline.isAfter(now);
        }
        if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            LocalDateTime departure = reservation.getEffectiveDepartureDate();
            return departure != null && departure.isAfter(now);
        }
        return false;
    }

    private static void row(StringBuilder csv, Object... fields) {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(csvCell(fields[i]));
        }
        csv.append("\r\n");
    }

    static String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal number) {
            return number.toPlainString();
        }
        if (value instanceof Number) {
            return value.toString();
        }
        String text = value.toString();
        String formulaCheck = text.replace("\uFEFF", "").stripLeading();
        if ((!formulaCheck.isEmpty() && "=+-@＝＋－＠".indexOf(formulaCheck.charAt(0)) >= 0) ||
                (!text.isEmpty() && "\t\r\n".indexOf(text.charAt(0)) >= 0)) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private record ReportPeriod(LocalDate from, LocalDate through) {
        private ReportPeriod {
            if (from.getYear() < 1 || through.isBefore(from) || !through.isBefore(LocalDate.of(9999, 12, 31))) {
                throw new BusinessException("Khoảng ngày báo cáo không hợp lệ.");
            }
        }

        LocalDateTime start() {
            return from.atStartOfDay();
        }

        LocalDateTime end() {
            return through.plusDays(1).atStartOfDay();
        }
    }
}
