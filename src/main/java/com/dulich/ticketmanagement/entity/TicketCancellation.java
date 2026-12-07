package com.dulich.ticketmanagement.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Embeddable
public class TicketCancellation {
    public enum State { PENDING, APPROVED, REJECTED }

    @Column(name = "ma_yeu_cau_huy", length = 36)
    private String requestKey;
    @Enumerated(EnumType.STRING)
    @Column(name = "trang_thai_duyet_huy", length = 12)
    private State state;
    @Column(name = "ly_do_yeu_cau_huy", length = 255)
    private String reason;
    @Column(name = "thoi_gian_yeu_cau_huy")
    private LocalDateTime requestedAt;
    @Column(name = "so_tien_hoan_du_kien", precision = 18, scale = 2)
    private BigDecimal refund;
    @Column(name = "nguoi_duyet_huy_id")
    private Long reviewerId;
    @Column(name = "thoi_gian_duyet_huy")
    private LocalDateTime reviewedAt;

    protected TicketCancellation() {}

    public TicketCancellation(String requestKey, String reason, LocalDateTime requestedAt, BigDecimal refund) {
        this.requestKey = requestKey;
        this.state = State.PENDING;
        this.reason = reason;
        this.requestedAt = requestedAt;
        this.refund = refund;
    }

    public void decide(boolean approved, long reviewerId, LocalDateTime reviewedAt) {
        this.state = approved ? State.APPROVED : State.REJECTED;
        this.reviewerId = reviewerId;
        this.reviewedAt = reviewedAt;
    }

    public String getRequestKey() { return requestKey; }
    public State getState() { return state; }
    public String getReason() { return reason; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public BigDecimal getRefund() { return refund; }
}
