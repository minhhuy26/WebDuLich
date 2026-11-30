package com.dulich.ticketmanagement.repository;

import com.dulich.ticketmanagement.entity.FarePolicy;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FarePolicyRepository extends JpaRepository<FarePolicy, TransportType> {
}
