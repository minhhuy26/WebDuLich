package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.TransDetail;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.PaymentStatus;
import com.dulich.ticketmanagement.repository.TicketRepository;
import com.dulich.ticketmanagement.repository.TransDetailRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Service
@Transactional(readOnly = true)
public class CustomerTransactionService {
    private static final int PAGE_SIZE = 15;
    private final TransDetailRepository transactions;
    private final TicketRepository tickets;

    public CustomerTransactionService(TransDetailRepository transactions, TicketRepository tickets) {
        this.transactions = transactions;
        this.tickets = tickets;
    }

    public Page<PaymentEntry> payments(User user, int page) {
        return transactions.findCustomerHistory(ownerId(user), pageRequest(page)).map(PaymentEntry::from);
    }

    public Page<ExchangeEntry> exchanges(User user, int page) {
        return tickets.findCustomerExchanges(ownerId(user), pageRequest(page)).map(ticket ->
                new ExchangeEntry(ticket.getReservation().getBookingCode(), ticket.getCreatedAt(),
                        ticket.getPassengerName(), ticket.getReturning(), ticket.getPreviousTicket().getTicketCode(),
                        ticket.getTicketCode()));
    }

    private long ownerId(User user) {
        if (user == null || user.getId() == null) {
            throw new AccessDeniedException("Vui lòng đăng nhập để xem lịch sử giao dịch.");
        }
        return user.getId();
    }

    private PageRequest pageRequest(int page) {
        return PageRequest.of(Math.max(0, Math.min(page, Integer.MAX_VALUE / PAGE_SIZE)), PAGE_SIZE);
    }

    public record PaymentEntry(String bookingCode, LocalDateTime time, String code, String operation,
                               PaymentStatus status, String statusLabel, String method, BigDecimal amount) {
        static PaymentEntry from(TransDetail detail) {
            String code = detail.getPaymentCode();
            PaymentStatus status = detail.getPaymentStatus();
            boolean exchange = code.startsWith(TransDetail.EXCHANGE_CODE_PREFIX);
            boolean refund = status == PaymentStatus.REFUNDED || code.startsWith("REFUND-")
                    || code.startsWith(TransDetail.DEMO_CODE_PREFIX + "REFUND-");
            String operation = refund ? (exchange ? "Hoàn chênh lệch đổi vé" : "Hoàn tiền vé")
                    : (exchange ? "Thu chênh lệch đổi vé" : "Thanh toán vé");
            String method = detail.isSimulatedCheckout() || code.startsWith(TransDetail.DEMO_CODE_PREFIX)
                    ? "Mô phỏng" : detail.getPaymentMethodLabel();
            String statusLabel = status == PaymentStatus.PENDING && refund ? "Chờ hoàn tiền" : status.getDisplayName();
            return new PaymentEntry(detail.getReservation().getBookingCode(), detail.getTransactionTime(),
                    code, operation, status, statusLabel, method, detail.getAmount().abs());
        }
    }

    public record ExchangeEntry(String bookingCode, LocalDateTime time, String passenger, boolean returning,
                                String previousCode, String ticketCode) {}
}
