package com.dulich.ticketmanagement.entity;

import com.dulich.ticketmanagement.entity.enums.TransportType;
import com.dulich.ticketmanagement.exception.BusinessException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;

@Entity
@Table(name = "QuyTacGiaVe")
public class FarePolicy {
    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "loai_phuong_tien", length = 20)
    private TransportType transportType;
    @Column(name = "phi_dich_vu", nullable = false, precision = 18, scale = 2)
    private BigDecimal serviceFee;
    @Column(name = "ty_le_huy_som", nullable = false)
    private int earlyCancellationPercent;
    @Column(name = "ty_le_huy_gan_gio", nullable = false)
    private int standardCancellationPercent;
    @Column(name = "ty_le_huy_sat_gio", nullable = false)
    private int lateCancellationPercent;
    @Column(name = "ty_le_doi", nullable = false)
    private int exchangePercent;
    @Column(name = "gio_mo_ban_som", nullable = false)
    private int advanceSaleHours;
    @Column(name = "so_cho_mo_ban_som", nullable = false)
    private int advanceSeatLimit;

    public static FarePolicy defaults(TransportType type) {
        FarePolicy policy = new FarePolicy();
        policy.transportType = type;
        boolean air = type == TransportType.AIR;
        policy.configure(BigDecimal.valueOf(air ? 120_000 : 10_000), 10, air ? 30 : 20, 30,
                air ? 10 : 5, air ? 48 : 0, air ? 30 : 0);
        return policy;
    }

    public void configure(BigDecimal serviceFee, int early, int standard, int late, int exchange,
                          int advanceHours, int seatLimit) {
        if (serviceFee == null || serviceFee.signum() < 0 || serviceFee.scale() > 2
                || serviceFee.compareTo(new BigDecimal("9999999999999999.99")) > 0
                || early < 0 || standard < early || late < standard || late > 100
                || exchange < 0 || exchange > 100
                || advanceHours < 0 || advanceHours > 8760 || seatLimit < 0 || seatLimit > 1000) {
            throw new BusinessException("Kiểm tra lại phí, tỷ lệ hủy/đổi và hạn mức mở bán.");
        }
        this.serviceFee = serviceFee;
        this.earlyCancellationPercent = early;
        this.standardCancellationPercent = standard;
        this.lateCancellationPercent = late;
        this.exchangePercent = exchange;
        this.advanceSaleHours = advanceHours;
        this.advanceSeatLimit = seatLimit;
    }

    public CancellationCharge cancellationCharge(BigDecimal fare, LocalDateTime departure, LocalDateTime now, int lateWindowHours) {
        if (!departure.isAfter(now)) {
            throw new BusinessException("Chuyến đã khởi hành, không thể hoàn hủy vé.");
        }
        long hours = Duration.between(now, departure).toHours();
        if (hours >= 24) return new CancellationCharge(earlyCancellationPercent, 24, null, fee(fare, earlyCancellationPercent));
        if (hours < lateWindowHours) return new CancellationCharge(lateCancellationPercent, 0, lateWindowHours, fee(fare, lateCancellationPercent));
        return new CancellationCharge(standardCancellationPercent, lateWindowHours, 24, fee(fare, standardCancellationPercent));
    }

    public record CancellationCharge(int percent, int minHours, Integer maxHours, BigDecimal fee) {}

    public boolean limitsAdvanceSales(LocalDateTime departure, LocalDateTime now) {
        return advanceSaleHours > 0 && !departure.isBefore(now.plusHours(advanceSaleHours));
    }

    public boolean hasAdvanceCapacity(LocalDateTime departure, LocalDateTime now, long occupied, int requested) {
        return !limitsAdvanceSales(departure, now) || occupied + requested <= advanceSeatLimit;
    }

    public BigDecimal exchangeFee(BigDecimal fare) {
        return fee(fare, exchangePercent);
    }

    private BigDecimal fee(BigDecimal fare, int percent) {
        return fare.multiply(BigDecimal.valueOf(percent)).movePointLeft(2).setScale(0, RoundingMode.HALF_UP);
    }

    public TransportType getTransportType() { return transportType; }
    public BigDecimal getServiceFee() { return serviceFee; }
    public int getEarlyCancellationPercent() { return earlyCancellationPercent; }
    public int getStandardCancellationPercent() { return standardCancellationPercent; }
    public int getLateCancellationPercent() { return lateCancellationPercent; }
    public int getExchangePercent() { return exchangePercent; }
    public int getAdvanceSaleHours() { return advanceSaleHours; }
    public int getAdvanceSeatLimit() { return advanceSeatLimit; }
}
