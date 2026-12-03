package com.dulich.ticketmanagement.entity;
import jakarta.persistence.*;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import com.dulich.ticketmanagement.entity.enums.*;

@Entity
@Table(name="ChoChuyen")
public class TripSeat implements TravelItem {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch=FetchType.LAZY,cascade={CascadeType.PERSIST,CascadeType.MERGE}) @JoinColumn(name="chuyen_di_id",nullable=false)
    private Trip trip = new Trip();
    @Column(name="so_ghe", nullable=false,length=50)
    private String seatNumber;
    @Column(name="hang_ve", nullable=false,length=50)
    private String seatClass;
    @Column(name="gia_goc", nullable=false,precision=18,scale=2)
    private BigDecimal basePrice = BigDecimal.ZERO;
    @Column(name="phu_phi", nullable=false,precision=18,scale=2)
    private BigDecimal extraFee = BigDecimal.ZERO;
    @Column(name="ngay_tao", nullable=false)
    private LocalDateTime createdAt = LocalDateTime.now();
    @OneToMany(mappedBy="seat")
    private List<Ticket> tickets = new ArrayList<>();
    public Long getId() { return id; }
    public void setId(Long value) { this.id=value; }
    public Trip getTrip() { return trip; }
    public void setTrip(Trip value) { this.trip=value; }
    public String getSeatNumber() { return seatNumber; }
    public void setSeatNumber(String value) { this.seatNumber=value; }
    public String getSeatClass() { return seatClass; }
    public void setSeatClass(String value) { this.seatClass=value; }
    public BigDecimal getBasePrice() { return basePrice; }
    public void setBasePrice(BigDecimal value) { this.basePrice=value; }
    public BigDecimal getExtraFee() { return extraFee; }
    public void setExtraFee(BigDecimal value) { this.extraFee=value; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime value) { this.createdAt=value; }
    public List<Ticket> getTickets() { return tickets; }
    public void setTickets(List<Ticket> value) { this.tickets=value; }
    public TransportType getTransportType(){return trip.getTransportType();}
    public void setTransportType(TransportType value){trip.setTransportType(value);}
    public String getVehicleCode(){return trip.getVehicleCode();}
    public void setVehicleCode(String value){trip.setVehicleCode(value);}
    public String getVehicleName(){return trip.getVehicleName();}
    public void setVehicleName(String value){trip.setVehicleName(value);}
    public String getDeparturePlace(){return trip.getDeparturePlace();}
    public void setDeparturePlace(String value){trip.setDeparturePlace(value);}
    public String getArrivalPlace(){return trip.getArrivalPlace();}
    public void setArrivalPlace(String value){trip.setArrivalPlace(value);}
    public LocalDateTime getDepartureTime(){return trip.getDepartureTime();}
    public void setDepartureTime(LocalDateTime value){trip.setDepartureTime(value);}
    public LocalDateTime getArrivalTime(){return trip.getArrivalTime();}
    public void setArrivalTime(LocalDateTime value){trip.setArrivalTime(value);}
    public LocalDateTime getRevisedDepartureTime(){return trip.getRevisedDepartureTime();}
    public void setRevisedDepartureTime(LocalDateTime value){trip.setRevisedDepartureTime(value);}
    public String getScheduleNotice(){return trip.getScheduleNotice();}
    public void setScheduleNotice(String value){trip.setScheduleNotice(value);}
    public String getSeatClassDisplayName() {
        if (getSeatClass() == null) return "";
        switch (getSeatClass().trim().toUpperCase()) {
            case "ECONOMY": return "Phổ Thông";
            case "BUSINESS": return "Thương Gia";
            case "FIRST": return "Hạng Nhất";
            case "SOFT_SEAT": return "Ghế Mềm";
            case "HARD_SEAT": return "Ghế Cứng";
            case "SLEEPER_4": return "Giường Khoang 4";
            case "SLEEPER_6": return "Giường Khoang 6";
            default: return getSeatClass();
        }
    }
    public String getDurationLabel() {
        long minutes = java.time.Duration.between(getDepartureTime(), getArrivalTime()).toMinutes();
        long hours = minutes / 60;
        long remainder = minutes % 60;
        if (hours == 0) return remainder + " phút";
        return remainder == 0 ? hours + " giờ" : hours + " giờ " + remainder + " phút";
    }

    public LocalDateTime getEffectiveDepartureTime(){return getRevisedDepartureTime()==null?getDepartureTime():getRevisedDepartureTime();}
    public LocalDateTime getEffectiveArrivalTime(){return getEffectiveDepartureTime().plus(Duration.between(getDepartureTime(),getArrivalTime()));}
    public void setScheduleChange(LocalDateTime departure,String notice){trip.setRevisedDepartureTime(departure);trip.setScheduleNotice(notice);}
    public String getRouteInfo(){return getDeparturePlace()+" → "+getArrivalPlace();}
    public void setRouteInfo(String ignored){} // Route is derived from the single trip row.
    public TicketStatus getStatus(){return tickets.stream().filter(Ticket::occupiesSeat).findFirst().map(Ticket::getStatus).orElse(TicketStatus.AVAILABLE);}
    public String getPassengerName(){return tickets.stream().filter(Ticket::occupiesSeat).findFirst().map(Ticket::getPassengerName).orElse(null);}
    public Reservation getReservation(){return tickets.stream().filter(Ticket::occupiesSeat).findFirst().map(Ticket::getReservation).orElse(null);}
    public String getTicketCode(){return tickets.stream().filter(Ticket::occupiesSeat).findFirst().map(Ticket::getTicketCode).orElse(null);}
    public String getQrCodeData(){return tickets.stream().filter(Ticket::occupiesSeat).findFirst().map(Ticket::getQrCodeData).orElse(null);}
    public String getCustomerSeatNumber(){return tickets.stream().filter(Ticket::occupiesSeat).findFirst().map(Ticket::getCustomerSeatNumber).orElse(null);}

}
