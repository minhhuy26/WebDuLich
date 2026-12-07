package com.dulich.ticketmanagement.entity;
import jakarta.persistence.*;
import java.time.*;
import java.math.BigDecimal;
import com.dulich.ticketmanagement.entity.enums.*;

@Entity
@Table(name="Ve")
public class Ticket implements TravelItem {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="cho_chuyen_id",nullable=false)
    private TripSeat seat = new TripSeat();
    @ManyToOne(fetch=FetchType.LAZY,cascade={CascadeType.PERSIST,CascadeType.MERGE}) @JoinColumn(name="hanh_khach_id",nullable=false)
    private BookingPassenger passenger = new BookingPassenger();
    @Column(name="chieu_ve", nullable=false)
    private boolean returning = false;
    @Enumerated(EnumType.STRING) @Column(name="trang_thai",nullable=false,length=20)
    private TicketStatus status = TicketStatus.HELD;
    @Column(name="ma_ve_dien_tu", nullable=true,length=50)
    private String ticketCode;
    @Column(name="du_lieu_qr", nullable=true,length=100000)
    private String qrCodeData;
    @Transient
    private String displayQrCodeData;
    @Column(name="so_ghe_chon", nullable=true,length=50)
    private String selectedSeatNumber;
    @Column(name="hanh_ly_kg", nullable=false)
    private int baggageKg = 0;
    @Column(name="gia_goc_ap_dung", nullable=false,precision=18,scale=2)
    private BigDecimal basePrice = BigDecimal.ZERO;
    @Column(name="giam_gia", nullable=false,precision=18,scale=2)
    private BigDecimal discount = BigDecimal.ZERO;
    @Column(name="phi_dich_vu", nullable=false,precision=18,scale=2)
    private BigDecimal serviceFee = BigDecimal.ZERO;
    @Column(name="phu_phi", nullable=false,precision=18,scale=2)
    private BigDecimal extraFee = BigDecimal.ZERO;
    @Column(name="phi_hanh_ly", nullable=false,precision=18,scale=2)
    private BigDecimal baggageFee = BigDecimal.ZERO;
    @Column(name="gia_cuoi", nullable=false,precision=18,scale=2)
    private BigDecimal finalPrice = BigDecimal.ZERO;
    @Column(name="ngay_tao", nullable=false)
    private LocalDateTime createdAt = LocalDateTime.now();
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="ve_truoc_id")
    private Ticket previousTicket;
    @ManyToOne(fetch=FetchType.LAZY,cascade={CascadeType.PERSIST,CascadeType.MERGE}) @JoinColumn(name="ve_nguoi_di_kem_id")
    private Ticket accompanyingTicket;
    @Embedded
    private TicketCancellation cancellation;

    public TicketCancellation getCancellation() { return cancellation; }
    public void setCancellation(TicketCancellation value) { this.cancellation = value; }
    public boolean isCancellationPending() {
        return cancellation != null && cancellation.getState() == TicketCancellation.State.PENDING;
    }
    public Ticket getAccompanyingTicket() { return accompanyingTicket; }
    public void setAccompanyingTicket(Ticket value) { accompanyingTicket=value; }
    public boolean isSharingSeat() { return accompanyingTicket!=null; }
    public Long getId() { return id; }
    public void setId(Long value) { this.id=value; }
    public TripSeat getSeat() { return seat; }
    public void setSeat(TripSeat value) { this.seat=value; }
    public BookingPassenger getPassenger() { return passenger; }
    public void setPassenger(BookingPassenger value) { this.passenger=value; }
    public boolean getReturning() { return returning; }
    public void setReturning(boolean value) { this.returning=value; }
    public TicketStatus getStatus() { return status; }
    public void setStatus(TicketStatus value) { this.status=value; }
    public String getTicketCode() { return ticketCode; }
    public void setTicketCode(String value) { this.ticketCode=value; }
    public String getQrCodeData() { return qrCodeData; }
    public void setQrCodeData(String value) { this.qrCodeData=value; }
    public String getDisplayQrCodeData() { return displayQrCodeData==null?qrCodeData:displayQrCodeData; }
    public void setDisplayQrCodeData(String value) { this.displayQrCodeData=value; }
    public String getSelectedSeatNumber() { return selectedSeatNumber; }
    public void setSelectedSeatNumber(String value) { this.selectedSeatNumber=value; }
    public int getBaggageKg() { return baggageKg; }
    public void setBaggageKg(int value) { this.baggageKg=value; }
    public BigDecimal getBasePrice() { return basePrice; }
    public void setBasePrice(BigDecimal value) { this.basePrice=value; }
    public BigDecimal getDiscount() { return discount; }
    public void setDiscount(BigDecimal value) { this.discount=value; }
    public BigDecimal getServiceFee() { return serviceFee; }
    public void setServiceFee(BigDecimal value) { this.serviceFee=value; }
    public BigDecimal getExtraFee() { return extraFee; }
    public void setExtraFee(BigDecimal value) { this.extraFee=value; }
    public BigDecimal getBaggageFee() { return baggageFee; }
    public void setBaggageFee(BigDecimal value) { this.baggageFee=value; }
    public BigDecimal getFinalPrice() { return finalPrice; }
    public void setFinalPrice(BigDecimal value) { this.finalPrice=value; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime value) { this.createdAt=value; }
    public Ticket getPreviousTicket() { return previousTicket; }
    public void setPreviousTicket(Ticket value) { this.previousTicket=value; }

    public boolean occupiesSeat(){return !isSharingSeat() && (status==TicketStatus.HELD||status==TicketStatus.ISSUED);}
    public Reservation getReservation(){return passenger.getReservation();}
    public void setReservation(Reservation value){passenger.setReservation(value);}
    public String getPassengerName(){return passenger.getFullName();}
    public void setPassengerName(String v){passenger.setFullName(v);}
    public String getIdCard(){return passenger.getIdCard();}
    public void setIdCard(String v){passenger.setIdCard(v);}
    public PassengerType getPassengerType(){return passenger.getPassengerType();}
    public void setPassengerType(PassengerType v){passenger.setPassengerType(v);}
    public PassengerTitle getPassengerTitle(){return passenger.getTitle();}
    public void setPassengerTitle(PassengerTitle v){passenger.setTitle(v);}
    public LocalDate getBirthDate(){return passenger.getBirthDate();}
    public void setBirthDate(LocalDate v){passenger.setBirthDate(v);}
    public String getCustomerSeatNumber(){return getBirthDate()==null?getSeatNumber():selectedSeatNumber;}
    public String getCustomerSeatLabel(){return isSharingSeat()?"Không chiếm chỗ riêng · Đi cùng " + accompanyingTicket.getPassengerName():getCustomerSeatNumber()==null?"Phân chỗ khi check-in":getCustomerSeatNumber();}
    public TransportType getTransportType(){return seat.getTransportType();}
    public void setTransportType(TransportType v){seat.setTransportType(v);}
    public String getVehicleCode(){return seat.getVehicleCode();}
    public void setVehicleCode(String v){seat.setVehicleCode(v);}
    public String getVehicleName(){return seat.getVehicleName();}
    public void setVehicleName(String v){seat.setVehicleName(v);}
    public String getDeparturePlace(){return seat.getDeparturePlace();}
    public void setDeparturePlace(String v){seat.setDeparturePlace(v);}
    public String getArrivalPlace(){return seat.getArrivalPlace();}
    public void setArrivalPlace(String v){seat.setArrivalPlace(v);}
    public LocalDateTime getDepartureTime(){return seat.getDepartureTime();}
    public void setDepartureTime(LocalDateTime v){seat.setDepartureTime(v);}
    public LocalDateTime getArrivalTime(){return seat.getArrivalTime();}
    public void setArrivalTime(LocalDateTime v){seat.setArrivalTime(v);}
    public LocalDateTime getRevisedDepartureTime(){return seat.getRevisedDepartureTime();}
    public void setRevisedDepartureTime(LocalDateTime v){seat.setRevisedDepartureTime(v);}
    public String getScheduleNotice(){return seat.getScheduleNotice();}
    public void setScheduleNotice(String v){seat.setScheduleNotice(v);}
    public String getSeatNumber(){return seat.getSeatNumber();}
    public void setSeatNumber(String v){seat.setSeatNumber(v);}
    public String getSeatClass(){return seat.getSeatClass();}
    public void setSeatClass(String v){seat.setSeatClass(v);}
    public String getRouteInfo(){return seat.getRouteInfo();}
    public void setRouteInfo(String v){seat.setRouteInfo(v);}
    public LocalDateTime getEffectiveDepartureTime(){return seat.getEffectiveDepartureTime();}
    public LocalDateTime getEffectiveArrivalTime(){return seat.getEffectiveArrivalTime();}
    public String getDurationLabel(){return seat.getDurationLabel();}
    public String getSeatClassDisplayName(){return seat.getSeatClassDisplayName();}
    public void setScheduleChange(LocalDateTime d,String n){seat.setScheduleChange(d,n);}

}
