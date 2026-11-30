package com.dulich.ticketmanagement.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "KhoaLichTuVan")
public class ConsultationScheduleLock {

    @Id
    private Integer id;
}
