package com.dulich.ticketmanagement.entity;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "LichLamViecTuVan", uniqueConstraints =
        @UniqueConstraint(name = "UQ_LichLamViecTuVan_nhan_vien_ngay", columnNames = {"nhan_vien_id", "ngay_lam_viec"}))
public class ConsultantWorkingDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "nhan_vien_id", nullable = false)
    private User operator;

    @Column(name = "ngay_lam_viec", nullable = false)
    private LocalDate date;

    @Column(name = "gio_bat_dau")
    private LocalTime start;

    @Column(name = "gio_ket_thuc")
    private LocalTime end;

    protected ConsultantWorkingDay() {
    }

    public ConsultantWorkingDay(User operator, LocalDate date) {
        this.operator = operator;
        this.date = date;
    }

    public User getOperator() {
        return operator;
    }

    public LocalDate getDate() {
        return date;
    }

    public LocalTime getStart() {
        return start;
    }

    public LocalTime getEnd() {
        return end;
    }

    public boolean isDayOff() {
        return start == null;
    }

    public void setHours(LocalTime start, LocalTime end) {
        this.start = start;
        this.end = end;
    }
}
