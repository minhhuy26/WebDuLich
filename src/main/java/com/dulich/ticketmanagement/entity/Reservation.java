package com.dulich.ticketmanagement.entity;

import com.dulich.ticketmanagement.entity.enums.AppointmentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "DonDatCho")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Mã đặt chỗ không được để trống")
    @Column(name = "ma_dat_cho", nullable = false, unique = true, length = 30)
    private String bookingCode;

    @Column(name="ma_yeu_cau", length=36)
    private String requestKey;
    @Column(name="bam_yeu_cau", length=64)
    private String requestFingerprint;
    public String getRequestKey() { return requestKey; }
    public void setRequestKey(String value) { requestKey=value; }
    public String getRequestFingerprint() { return requestFingerprint; }
    public void setRequestFingerprint(String value) { requestFingerprint=value; }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nguoi_dung_id")
    private User user;

    @NotBlank(message = "Tên khách hàng không được để trống")
    @Column(name = "ten_khach_hang", nullable = false, length = 100)
    private String customerName;

    @NotBlank(message = "Số điện thoại không được để trống")
    @Column(name = "so_dien_thoai", nullable = false, length = 20)
    private String customerPhone;

    @NotBlank(message = "Email không được để trống")
    @Column(name = "email", nullable = false, length = 100)
    private String customerEmail;

    @NotNull(message = "Loại phương tiện không được để trống")
    @Enumerated(EnumType.STRING)
    @Column(name = "loai_phuong_tien", nullable = false, length = 20)
    private TransportType transportType;

    @NotBlank(message = "Điểm khởi hành không được để trống")
    @Column(name = "diem_di", nullable = false, length = 100)
    private String departurePlace;

    @NotBlank(message = "Điểm đến không được để trống")
    @Column(name = "diem_den", nullable = false, length = 100)
    private String arrivalPlace;

    @NotNull(message = "Ngày khởi hành không được để trống")
    @Column(name = "ngay_di", nullable = false)
    private LocalDateTime departureDate;

    @Column(name = "ngay_ve")
    private LocalDateTime returnDate;

    @Column(name = "la_khu_hoi", nullable = false)
    private Boolean isRoundTrip = false;

    @Min(value = 1, message = "Số lượng hành khách tối thiểu là 1")
    @Column(name = "so_luong_khach", nullable = false)
    private Integer passengerCount = 1;

    @NotNull
    @Column(name = "tong_tien", nullable = false, precision = 18, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "ty_le_giam_gia", nullable = false)
    private int discountRate;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "trang_thai", nullable = false, length = 20)
    private ReservationStatus status = ReservationStatus.CREATED;

    @NotNull
    @Column(name = "han_giu_cho", nullable = false)
    private LocalDateTime holdExpiresAt;

    @Column(name = "ly_do_huy", length = 255)
    private String cancelReason;

    @OneToMany(mappedBy="reservation",cascade={CascadeType.PERSIST,CascadeType.MERGE})
    private List<Appointment> appointments=new ArrayList<>();
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="nguoi_duyet_id")
    private User approvedBy;
    @Column(name="ngay_duyet") private LocalDateTime approvedAt;
    @OneToMany(mappedBy="reservation",cascade={CascadeType.PERSIST,CascadeType.MERGE,CascadeType.REFRESH})
    @OrderBy("sequence ASC")
    private List<BookingPassenger> passengers=new ArrayList<>();
    @Column(name = "ngay_tao", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "ngay_cap_nhat")
    private LocalDateTime updatedAt;

    @Transient
    private List<Ticket> tickets;

    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<TransDetail> transDetails = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        if (this.holdExpiresAt == null) {
            this.holdExpiresAt = LocalDateTime.now().plusMinutes(15);
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Reservation() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBookingCode() {
        return bookingCode;
    }

    public void setBookingCode(String bookingCode) {
        this.bookingCode = bookingCode;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public void setCustomerPhone(String customerPhone) {
        this.customerPhone = customerPhone;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public void setCustomerEmail(String customerEmail) {
        this.customerEmail = customerEmail;
    }

    public TransportType getTransportType() {
        return transportType;
    }

    public void setTransportType(TransportType transportType) {
        this.transportType = transportType;
    }

    public String getDeparturePlace() {
        return departurePlace;
    }

    public void setDeparturePlace(String departurePlace) {
        this.departurePlace = departurePlace;
    }

    public String getArrivalPlace() {
        return arrivalPlace;
    }

    public void setArrivalPlace(String arrivalPlace) {
        this.arrivalPlace = arrivalPlace;
    }

    public LocalDateTime getDepartureDate() {
        return departureDate;
    }

    public void setDepartureDate(LocalDateTime departureDate) {
        this.departureDate = departureDate;
    }

    public boolean isReturnTicket(Ticket ticket) { return ticket.getReturning(); }

    public LocalDateTime getEffectiveDepartureDate() {

        return getTickets().stream().filter(ticket -> !isReturnTicket(ticket))
                .findFirst().map(Ticket::getEffectiveDepartureTime).orElse(departureDate);
    }

    public LocalDateTime getEffectiveReturnDate() {

        return getTickets().stream().filter(this::isReturnTicket)
                .findFirst().map(Ticket::getEffectiveDepartureTime).orElse(returnDate);
    }

    public boolean hasScheduleConflict() {
        List<Ticket> active = getTickets();
        LocalDateTime inbound = active.stream().filter(Ticket::getReturning)
                .findFirst().map(Ticket::getEffectiveDepartureTime).orElse(null);
        return inbound != null && active.stream().filter(ticket -> !isReturnTicket(ticket))
                .anyMatch(ticket -> !inbound.isAfter(ticket.getEffectiveArrivalTime()));
    }

    public LocalDateTime getReturnDate() {
        return returnDate;
    }

    public void setReturnDate(LocalDateTime returnDate) {
        this.returnDate = returnDate;
    }

    public Boolean getIsRoundTrip() {
        return isRoundTrip;
    }

    public void setIsRoundTrip(Boolean isRoundTrip) {
        this.isRoundTrip = isRoundTrip;
    }

    public Integer getPassengerCount() {
        return passengerCount;
    }

    public void setPassengerCount(Integer passengerCount) {
        this.passengerCount = passengerCount;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public void setTotalAmount(BigDecimal totalAmount) {
        this.totalAmount = totalAmount;
    }

    public int getDiscountRate() {
        return discountRate;
    }

    public void setDiscountRate(int discountRate) {
        this.discountRate = discountRate;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public void setStatus(ReservationStatus status) {
        this.status = status;
    }

    public LocalDateTime getHoldExpiresAt() {
        return holdExpiresAt;
    }

    public LocalDateTime getPaymentDeadline() {
        LocalDateTime deadline = earlier(holdExpiresAt, departureDate);
        if (!getTickets().isEmpty()) {
            for (Ticket ticket : getTickets()) {
                deadline = earlier(deadline, ticket.getEffectiveDepartureTime());
            }
        }
        return deadline;
    }

    private LocalDateTime earlier(LocalDateTime first, LocalDateTime second) {
        return first == null || (second != null && second.isBefore(first)) ? second : first;
    }

    public void setHoldExpiresAt(LocalDateTime holdExpiresAt) {
        this.holdExpiresAt = holdExpiresAt;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public void setCancelReason(String cancelReason) {
        this.cancelReason = cancelReason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public List<Ticket> getTickets() {
        return passengers.stream().flatMap(passenger -> passenger.getTickets().stream())
                .filter(ticket -> ticket.getStatus() != TicketStatus.REPLACED)
                .filter(ticket -> status == ReservationStatus.CANCELLED || ticket.getStatus() != TicketStatus.CANCELLED)
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    public List<Ticket> getTicketHistory(){return passengers.stream().flatMap(p->p.getTickets().stream()).toList();}

    public void setTickets(List<Ticket> tickets) {
        this.tickets = tickets;
        for(Ticket ticket:tickets){
            BookingPassenger person=ticket.getPassenger();
            person.setReservation(this);
            if(!passengers.contains(person)){person.setSequence(passengers.size()+1);passengers.add(person);}
            if(!person.getTickets().contains(ticket))person.getTickets().add(ticket);
        }
    }

    public List<TransDetail> getTransDetails() {
        return transDetails;
    }

    public void setTransDetails(List<TransDetail> transDetails) {
        this.transDetails = transDetails;
    }

    public void addTicket(Ticket ticket) {
        if(tickets==null) tickets=getTickets();
        tickets.add(ticket);
        BookingPassenger person=ticket.getPassenger();
        if(!passengers.contains(person)){person.setSequence(passengers.size()+1);passengers.add(person);}
        if(!person.getTickets().contains(ticket))person.getTickets().add(ticket);
        ticket.setReservation(this);
    }

    public void addTransDetail(TransDetail detail) {
        transDetails.add(detail);
        detail.setReservation(this);
    }

    private Appointment consultation(boolean create){
        if(appointments.isEmpty()&&create){
            Appointment a=new Appointment();a.setReservation(this);a.setAppointmentCode("APPT-"+java.util.UUID.randomUUID());
            appointments.add(a);
        }
        return appointments.isEmpty()?null:appointments.get(appointments.size()-1);
    }
    public List<Appointment> getAppointments(){return appointments;}
    public Boolean getHasConsultation(){return !appointments.isEmpty();}
    public String getConsultationCode(){var a=consultation(false);return a==null?null:a.getAppointmentCode();}
    public void setHasConsultation(Boolean value){if(Boolean.TRUE.equals(value))consultation(true);}
    public LocalDateTime getConsultationDate(){var a=consultation(false);return a==null?null:a.getPreferredDate();}
    public void setConsultationDate(LocalDateTime value){consultation(true).setPreferredDate(value);}
    public String getConsultationNotes(){var a=consultation(false);return a==null?null:a.getNotes();}
    public void setConsultationNotes(String value){consultation(true).setNotes(value);}
    public AppointmentStatus getConsultationStatus(){var a=consultation(false);return a==null?AppointmentStatus.NONE:a.getStatus();}
    public void setConsultationStatus(AppointmentStatus value){if(value!=AppointmentStatus.NONE)consultation(true).setStatus(value);}
    public User getAssignedConsultant(){var a=consultation(false);return a==null?null:a.getAssignedOperator();}
    public void setAssignedConsultant(User value){consultation(true).setAssignedOperator(value);}
    public User getApprovedBy(){return approvedBy;}
    public LocalDateTime getApprovedAt(){return approvedAt;}
    public void approve(User staff,LocalDateTime time){this.approvedBy=staff;this.approvedAt=time;}
    public ReservationApproval getApproval(){return approvedBy==null?null:new ReservationApproval(this,approvedBy,approvedAt);}
}
