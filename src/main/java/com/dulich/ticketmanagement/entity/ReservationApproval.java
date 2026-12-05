package com.dulich.ticketmanagement.entity;

import java.time.LocalDateTime;

public class ReservationApproval {

    private Long reservationId;

    private User approvedBy;

    private LocalDateTime approvedAt;

    protected ReservationApproval() {
    }

    public ReservationApproval(Reservation reservation, User approvedBy, LocalDateTime approvedAt) {
        this.reservationId = reservation.getId();
        this.approvedBy = approvedBy;
        this.approvedAt = approvedAt;
    }

    public Long getReservationId() {
        return reservationId;
    }

    public User getApprovedBy() {
        return approvedBy;
    }

    public LocalDateTime getApprovedAt() {
        return approvedAt;
    }
}
