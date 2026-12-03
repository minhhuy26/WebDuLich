package com.dulich.ticketmanagement.entity;
import jakarta.persistence.*;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import com.dulich.ticketmanagement.entity.enums.*;

@Entity
@Table(name="ChuyenDi")
public class Trip {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING) @Column(name="loai_phuong_tien",nullable=false,length=20)
    private TransportType transportType = TransportType.AIR;
    @Column(name="so_hieu_chuyen", nullable=false,length=100)
    private String vehicleCode;
    @Column(name="ten_phuong_tien", nullable=false,length=100)
    private String vehicleName;
    @Column(name="diem_di", nullable=false,length=100)
    private String departurePlace;
    @Column(name="diem_den", nullable=false,length=100)
    private String arrivalPlace;
    @Column(name="gio_di", nullable=false)
    private LocalDateTime departureTime;
    @Column(name="gio_den", nullable=false)
    private LocalDateTime arrivalTime;
    @Column(name="gio_di_du_kien", nullable=true)
    private LocalDateTime revisedDepartureTime;
    @Column(name="thong_bao_lich", nullable=true,length=250)
    private String scheduleNotice;
    public Long getId() { return id; }
    public void setId(Long value) { this.id=value; }
    public TransportType getTransportType() { return transportType; }
    public void setTransportType(TransportType value) { this.transportType=value; }
    public String getVehicleCode() { return vehicleCode; }
    public void setVehicleCode(String value) { this.vehicleCode=value; }
    public String getVehicleName() { return vehicleName; }
    public void setVehicleName(String value) { this.vehicleName=value; }
    public String getDeparturePlace() { return departurePlace; }
    public void setDeparturePlace(String value) { this.departurePlace=value; }
    public String getArrivalPlace() { return arrivalPlace; }
    public void setArrivalPlace(String value) { this.arrivalPlace=value; }
    public LocalDateTime getDepartureTime() { return departureTime; }
    public void setDepartureTime(LocalDateTime value) { this.departureTime=value; }
    public LocalDateTime getArrivalTime() { return arrivalTime; }
    public void setArrivalTime(LocalDateTime value) { this.arrivalTime=value; }
    public LocalDateTime getRevisedDepartureTime() { return revisedDepartureTime; }
    public void setRevisedDepartureTime(LocalDateTime value) { this.revisedDepartureTime=value; }
    public String getScheduleNotice() { return scheduleNotice; }
    public void setScheduleNotice(String value) { this.scheduleNotice=value; }

}
