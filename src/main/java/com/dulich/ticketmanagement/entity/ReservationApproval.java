package com.dulich.ticketmanagement.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

public class ReservationApproval {

    private Long reservationId;

    private Reservation reservation;

    private User approvedBy;

    private LocalDateTime approvedAt;

    protected ReservationApproval() {
    }

    public ReservationApproval(Reservation reservation, User approvedBy, LocalDateTime approvedAt) {
        this.reservation = reservation;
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
