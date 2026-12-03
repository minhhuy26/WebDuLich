package com.dulich.ticketmanagement.entity;

import com.dulich.ticketmanagement.entity.enums.AppointmentStatus;
import com.dulich.ticketmanagement.entity.enums.TransportType;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.Nationalized;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

@Entity
@Table(name = "LichHenTuVan", indexes = {
        @Index(name = "IX_LichHenTuVan_ngay_trang_thai", columnList = "ngay_hen,trang_thai"),
        @Index(name = "IX_LichHenTuVan_nhan_vien_ngay", columnList = "nhan_vien_id,ngay_hen")
})
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Transient
    @Size(max = 50)
    private String bookingCode;

    @Column(name = "ma_lich_hen", nullable = false, unique = true, length = 42)
    private String appointmentCode;

    @Nationalized
    @Size(max = 100, message = "Họ tên tối đa 100 ký tự")
    @Column(name = "ho_ten", nullable = false, length = 100)
    private String customerName;

    @Size(max = 20, message = "Số điện thoại tối đa 20 ký tự")
    @Column(name = "so_dien_thoai", nullable = false, length = 20)
    private String phone;

    @Email(message = "Email không đúng định dạng")
    @Size(max = 100, message = "Email tối đa 100 ký tự")
    @Column(name = "email", length = 100)
    @Nationalized
    private String email;

    @NotNull(message = "Vui lòng chọn thời gian hẹn mong muốn")
    @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm")
    @Column(name = "ngay_hen", nullable = false)
    private LocalDateTime preferredDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "loai_phuong_tien", nullable = false, length = 20)
    private TransportType transportType = TransportType.AIR;

    @Size(max = 500, message = "Nội dung tối đa 500 ký tự")
    @Column(name = "ghi_chu", length = 500)
    @Nationalized
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "trang_thai", nullable = false, length = 20)
    private AppointmentStatus status = AppointmentStatus.PENDING;

    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="don_dat_cho_id")
    private Reservation reservation;
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="lich_lam_viec_id")
    private ConsultantWorkingDay workingDay;
    @Transient private User assignedOperator;

    @Column(name = "ngay_tao", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public Reservation getReservation(){return reservation;}
    public void setReservation(Reservation value){reservation=value;}
    public ConsultantWorkingDay getWorkingDay(){return workingDay;}
    public void setWorkingDay(ConsultantWorkingDay value){workingDay=value;}
    @PrePersist private void prepareLinked(){
      if(reservation!=null){customerName=reservation.getCustomerName();phone=reservation.getCustomerPhone();email=reservation.getCustomerEmail();transportType=reservation.getTransportType();}
    }
    public Appointment() {
    }

    public Appointment(String bookingCode, LocalDateTime preferredDate, String notes) {
        this.bookingCode = bookingCode;
        this.preferredDate = preferredDate;
        this.notes = notes;
    }

    public static Appointment fromReservation(Reservation r) {
        Appointment a = new Appointment();
        a.setId(r.getId());
        a.setBookingCode(r.getBookingCode());
        a.setAppointmentCode(r.getConsultationCode());
        a.setCustomerName(r.getCustomerName());
        a.setPhone(r.getCustomerPhone());
        a.setEmail(r.getCustomerEmail());
        a.setPreferredDate(r.getConsultationDate());
        a.setTransportType(r.getTransportType());
        a.setNotes(r.getConsultationNotes());
        a.setStatus(r.getConsultationStatus());
        a.setAssignedOperator(r.getAssignedConsultant());
        a.setCreatedAt(r.getCreatedAt());
        return a;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBookingCode() {
        return reservation==null?bookingCode:reservation.getBookingCode();
    }

    public void setBookingCode(String bookingCode) {
        this.bookingCode = bookingCode;
    }

    public String getAppointmentCode() {
        return appointmentCode;
    }

    public void setAppointmentCode(String appointmentCode) {
        this.appointmentCode = appointmentCode;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public LocalDateTime getPreferredDate() {
        return preferredDate;
    }

    public void setPreferredDate(LocalDateTime preferredDate) {
        this.preferredDate = preferredDate;
    }

    public TransportType getTransportType() {
        return transportType;
    }

    public void setTransportType(TransportType transportType) {
        this.transportType = transportType;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public void setStatus(AppointmentStatus status) {
        this.status = status;
    }

    public User getAssignedOperator() {
        return workingDay==null?assignedOperator:workingDay.getOperator();
    }

    public void setAssignedOperator(User assignedOperator) {
        this.assignedOperator = assignedOperator;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
