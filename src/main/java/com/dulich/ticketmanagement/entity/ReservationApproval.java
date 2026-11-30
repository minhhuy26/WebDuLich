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

@Entity
@Table(name = "PheDuyetDonDatCho")
public class ReservationApproval {

    @Id
    @Column(name = "don_dat_cho_id")
    private Long reservationId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "don_dat_cho_id")
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nguoi_duyet_id", nullable = false)
    private User approvedBy;

    @Column(name = "ngay_duyet", nullable = false)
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
