package com.dulich.ticketmanagement.entity;
import jakarta.persistence.*;
import java.time.*;
import java.math.BigDecimal;
import java.util.*;
import com.dulich.ticketmanagement.entity.enums.*;

@Entity
@Table(name="HanhKhachDatCho")
public class BookingPassenger {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="don_dat_cho_id",nullable=false)
    private Reservation reservation;
    @Column(name="so_thu_tu", nullable=false)
    private int sequence = 1;
    @Column(name="so_thu_tu_nguoi_di_kem")
    private Integer accompanyingPassengerSequence;
    @Column(name="ho_ten", nullable=true,length=100)
    private String fullName;
    @Column(name="so_giay_to", nullable=true,length=30)
    private String idCard;
    @Column(name="ngay_sinh", nullable=true)
    private LocalDate birthDate;
    @Enumerated(EnumType.STRING) @Column(name="danh_xung",length=12)
    private PassengerTitle title;
    @Enumerated(EnumType.STRING) @Column(name="loai_khach",nullable=false,length=20)
    private PassengerType passengerType = PassengerType.ADULT;
    @OneToMany(mappedBy="passenger",cascade={CascadeType.PERSIST,CascadeType.MERGE,CascadeType.REFRESH})
    private List<Ticket> tickets = new ArrayList<>();
    public Long getId() { return id; }
    public void setId(Long value) { this.id=value; }
    public Reservation getReservation() { return reservation; }
    public void setReservation(Reservation value) { this.reservation=value; }
    public int getSequence() { return sequence; }
    public void setSequence(int value) { this.sequence=value; }
    public Integer getAccompanyingPassengerSequence() { return accompanyingPassengerSequence; }
    public void setAccompanyingPassengerSequence(Integer value) { this.accompanyingPassengerSequence = value; }
    public String getFullName() { return fullName; }
    public void setFullName(String value) { this.fullName=value; }
    public String getIdCard() { return idCard; }
    public void setIdCard(String value) { this.idCard=value; }
    public LocalDate getBirthDate() { return birthDate; }
    public void setBirthDate(LocalDate value) { this.birthDate=value; }
    public PassengerTitle getTitle() { return title; }
    public void setTitle(PassengerTitle value) { this.title=value; }
    public PassengerType getPassengerType() { return passengerType; }
    public void setPassengerType(PassengerType value) { this.passengerType=value; }
    public List<Ticket> getTickets() { return tickets; }
    public void setTickets(List<Ticket> value) { this.tickets=value; }

}
