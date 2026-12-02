package com.dulich.ticketmanagement.service.impl;

import com.dulich.ticketmanagement.entity.Appointment;
import com.dulich.ticketmanagement.entity.ConsultantWorkingDay;
import com.dulich.ticketmanagement.entity.ConsultationScheduleLock;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.User;
import com.dulich.ticketmanagement.entity.enums.AppointmentStatus;
import com.dulich.ticketmanagement.entity.enums.ReservationStatus;
import com.dulich.ticketmanagement.entity.enums.UserRole;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.exception.ResourceNotFoundException;
import com.dulich.ticketmanagement.repository.AppointmentRepository;
import com.dulich.ticketmanagement.repository.ConsultantWorkingDayRepository;
import com.dulich.ticketmanagement.repository.ReservationRepository;
import com.dulich.ticketmanagement.repository.UserRepository;
import com.dulich.ticketmanagement.service.AppointmentService;
import com.dulich.ticketmanagement.service.EmailService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Service
@Transactional(rollbackFor = Exception.class)
public class AppointmentServiceImpl implements AppointmentService {

    private static final Logger log = LoggerFactory.getLogger(AppointmentServiceImpl.class);
    private static final ZoneId OFFICE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalTime OPENS_AT = LocalTime.of(8, 0);
    private static final LocalTime CLOSES_AT = LocalTime.of(17, 30);
    private static final int SLOT_MINUTES = 30;
    private static final int DAILY_LIMIT = 20;

    private final AppointmentRepository appointmentRepository;
    private final ConsultantWorkingDayRepository workingDayRepository;
    private final ReservationRepository reservationRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final EntityManager entityManager;

    public AppointmentServiceImpl(AppointmentRepository appointmentRepository,
                                  ConsultantWorkingDayRepository workingDayRepository,
                                  ReservationRepository reservationRepository,
                                  UserRepository userRepository,
                                  EmailService emailService,
                                  EntityManager entityManager) {
        this.appointmentRepository = appointmentRepository;
        this.workingDayRepository = workingDayRepository;
        this.reservationRepository = reservationRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.entityManager = entityManager;
    }

    @Override
    public Appointment scheduleStandalone(Appointment form) {
        String name = form.getCustomerName() == null ? "" : form.getCustomerName().trim();
        if (name.isBlank() || name.length() > 100) {
            throw new BusinessException("Vui lòng nhập họ tên (tối đa 100 ký tự).");
        }
        String phone = normalizePhone(form.getPhone());
        if (phone.length() < 9 || phone.length() > 15) {
            throw new BusinessException("Vui lòng nhập số điện thoại hợp lệ.");
        }
        if (form.getTransportType() == null) {
            throw new BusinessException("Vui lòng chọn loại phương tiện cần tư vấn.");
        }
        LocalDateTime date = form.getPreferredDate();
        validateRequest(date, form.getNotes());
        if (date.getMinute() % SLOT_MINUTES != 0 || date.getSecond() != 0 || date.getNano() != 0) {
            throw new BusinessException("Vui lòng chọn giờ hẹn theo khung 30 phút, ví dụ 09:00 hoặc 09:30.");
        }

        lockSchedule();
        if (appointmentRepository.existsByPhoneAndPreferredDateAndStatusIn(phone, date,
                List.of(AppointmentStatus.PENDING, AppointmentStatus.CONFIRMED))) {
            throw new BusinessException("Số điện thoại này đã có lịch tư vấn vào giờ đã chọn.");
        }
        requireOfficeCapacity(date.toLocalDate(), 0);
        Appointment appointment = new Appointment();
        appointment.setAppointmentCode("APPT-" + UUID.randomUUID().toString());
        appointment.setCustomerName(name);
        appointment.setPhone(phone);
        appointment.setEmail(optionalValue(form.getEmail()));
        appointment.setPreferredDate(date);
        appointment.setTransportType(form.getTransportType());
        appointment.setNotes(optionalValue(form.getNotes()));
        appointment.setAssignedOperator(firstAvailableOperator(date, 0));
        appointment.setCreatedAt(LocalDateTime.now(OFFICE_ZONE));
        return appointmentRepository.save(appointment);
    }

    @Override
    public Reservation scheduleConsultation(String bookingCode, LocalDateTime preferredDate, String notes) {
        if (bookingCode == null || bookingCode.isBlank()) {
            throw new BusinessException("Vui lòng nhập mã đơn vé cần tư vấn.");
        }
        validateRequest(preferredDate, notes);

        lockSchedule();
        Reservation reservation = findByBookingCode(bookingCode.trim());
        requireEditableReservation(reservation);

        LocalDate date = preferredDate.toLocalDate();
        long existing = isCountedOn(reservation, date) ? 1 : 0;
        requireOfficeCapacity(date, existing);

        reservation.setAssignedConsultant(firstAvailableOperator(preferredDate, reservation.getId()));
        reservation.setHasConsultation(true);
        reservation.setConsultationDate(preferredDate);
        reservation.setConsultationNotes(optionalValue(notes));
        reservation.setConsultationStatus(AppointmentStatus.PENDING);

        Reservation saved = reservationRepository.save(reservation);
        try {
            emailService.sendConsultationConfirmedEmail(saved);
        } catch (Exception ex) {
            log.warn("Lỗi gửi email xác nhận lịch hẹn tư vấn: {}", ex.getMessage());
        }
        return saved;
    }

    @Override
    public Reservation updateStatus(Long reservationId, AppointmentStatus status, Long operatorId) {
        lockSchedule();
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn đặt vé với ID: " + reservationId));
        requireEditableReservation(reservation);
        if (!Boolean.TRUE.equals(reservation.getHasConsultation())) {
            throw new BusinessException("Đơn đặt vé này chưa đăng ký hẹn tư vấn.");
        }

        LocalDateTime date = reservation.getConsultationDate();
        requireStatusChange(reservation.getConsultationStatus(), status, date);
        if (isActive(status)) {
            requireOfficeCapacity(date.toLocalDate(), isCountedOn(reservation, date.toLocalDate()) ? 1 : 0);
            User current = reservation.getAssignedConsultant();
            if (operatorId != null && (current == null || !operatorId.equals(current.getId()))) {
                User operator = requireActiveOperator(operatorId);
                requireAvailable(operator, date, 0, reservationId);
                reservation.setAssignedConsultant(operator);
            } else if (current == null) {
                reservation.setAssignedConsultant(firstAvailableOperator(date, reservationId));
            }
        }
        reservation.setConsultationStatus(status);
        return reservationRepository.save(reservation);
    }

    @Override
    public void updateStandaloneStatus(Long id, AppointmentStatus status, Long operatorId) {
        lockSchedule();
        Appointment appointment = appointmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch hẹn tư vấn."));
        requireStatusChange(appointment.getStatus(), status, appointment.getPreferredDate());
        if (isActive(status) && operatorId != null && !operatorId.equals(appointment.getAssignedOperator().getId())) {
            User operator = requireActiveOperator(operatorId);
            requireAvailable(operator, appointment.getPreferredDate(), id, 0);
            appointment.setAssignedOperator(operator);
        }
        appointment.setStatus(status);
    }

    private void requireStatusChange(AppointmentStatus previous, AppointmentStatus next, LocalDateTime date) {
        if (next == null || next == AppointmentStatus.NONE) {
            throw new BusinessException("Vui lòng chọn trạng thái lịch hẹn hợp lệ.");
        }
        if (!isActive(previous)) {
            throw new BusinessException("Lịch hẹn đã kết thúc và không thể cập nhật.");
        }
        if (next != AppointmentStatus.CANCELLED && date == null) {
            throw new BusinessException("Lịch hẹn chưa có ngày giờ. Vui lòng đặt lại lịch.");
        }
        if (next == AppointmentStatus.COMPLETED && date.isAfter(LocalDateTime.now(OFFICE_ZONE))) {
            throw new BusinessException("Chỉ có thể đánh dấu hoàn tất từ thời điểm hẹn.");
        }
    }

    @Override
    public void setWorkingDay(long operatorId, LocalDate date, boolean dayOff, LocalTime start, LocalTime end) {
        if (date == null || date.isBefore(LocalDate.now(OFFICE_ZONE)) || date.getDayOfWeek() == DayOfWeek.SUNDAY) {
            throw new BusinessException("Chọn ngày làm việc từ Thứ Hai đến Thứ Bảy, kể từ hôm nay.");
        }
        if (!dayOff && (start == null || end == null || start.isBefore(OPENS_AT)
                || end.isAfter(CLOSES_AT) || start.plusMinutes(SLOT_MINUTES).isAfter(end))) {
            throw new BusinessException("Chọn ca dài ít nhất 30 phút, trong khoảng 08:00 đến 17:30.");
        }
        lockSchedule();
        User operator = requireActiveOperator(operatorId);
        boolean wouldConflict = activeTimes(operatorId, date, 0, 0)
                .anyMatch(time -> dayOff || !fitsWorkingHours(time, start, end));
        if (wouldConflict) {
            throw new BusinessException("Chuyên viên đã có cuộc hẹn trong giờ này. Hãy phân công lại trước khi đổi ca.");
        }
        ConsultantWorkingDay day = workingDayRepository.findByOperatorIdAndDate(operatorId, date)
                .orElseGet(() -> new ConsultantWorkingDay(operator, date));
        day.setHours(dayOff ? null : start, dayOff ? null : end);
        workingDayRepository.save(day);
    }

    private void lockSchedule() {
        // Serialize the capacity and conflict checks across both appointment workflows.
        if (entityManager.find(ConsultationScheduleLock.class, 1, LockModeType.PESSIMISTIC_WRITE) == null) {
            throw new BusinessException("Lịch tư vấn chưa được khởi tạo. Vui lòng liên hệ quản trị viên.");
        }
    }

    private void validateRequest(LocalDateTime date, String notes) {
        if (date == null || !date.isAfter(LocalDateTime.now(OFFICE_ZONE))) {
            throw new BusinessException("Thời gian hẹn phải ở trong tương lai.");
        }
        if (date.getDayOfWeek() == DayOfWeek.SUNDAY || !fitsWorkingHours(date, OPENS_AT, CLOSES_AT)) {
            throw new BusinessException("Vui lòng chọn giờ bắt đầu từ 08:00 đến 17:00, Thứ Hai đến Thứ Bảy.");
        }
        if (notes != null && notes.length() > 500) {
            throw new BusinessException("Nội dung tư vấn tối đa 500 ký tự.");
        }
    }

    private boolean fitsWorkingHours(LocalDateTime date, LocalTime start, LocalTime end) {
        return start != null && end != null && !date.toLocalTime().isBefore(start)
                && !date.plusMinutes(SLOT_MINUTES).isAfter(date.toLocalDate().atTime(end));
    }

    private boolean isCountedOn(Reservation reservation, LocalDate date) {
        return Boolean.TRUE.equals(reservation.getHasConsultation())
                && (isActive(reservation.getConsultationStatus()) || reservation.getConsultationStatus() == AppointmentStatus.COMPLETED)
                && reservation.getConsultationDate() != null
                && reservation.getConsultationDate().toLocalDate().equals(date);
    }

    private void requireOfficeCapacity(LocalDate day, long excludeExisting) {
        long linked = reservationRepository.countConsultationsOnDate(day.atStartOfDay(), day.plusDays(1).atStartOfDay());
        long standalone = appointmentRepository.countByPreferredDateGreaterThanEqualAndPreferredDateLessThanAndStatusNot(
                day.atStartOfDay(), day.plusDays(1).atStartOfDay(), AppointmentStatus.CANCELLED);
        if (linked + standalone - excludeExisting >= DAILY_LIMIT) {
            throw new BusinessException("Ngày " + day.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    + " đã đủ 20 lượt hẹn. Vui lòng chọn ngày khác.");
        }
    }

    private User firstAvailableOperator(LocalDateTime date, long reservationId) {
        return userRepository.findByRole(UserRole.ROLE_OPERATOR).stream()
                .filter(operator -> Boolean.TRUE.equals(operator.getStatus()))
                .sorted(Comparator.comparing(User::getId))
                .filter(operator -> isAvailable(operator, date, 0, reservationId))
                .findFirst()
                .orElseThrow(() -> new BusinessException("Không có chuyên viên rảnh vào giờ này. Vui lòng chọn giờ khác."));
    }

    private User requireActiveOperator(long operatorId) {
        return userRepository.findById(operatorId)
                .filter(user -> user.getRole() == UserRole.ROLE_OPERATOR && Boolean.TRUE.equals(user.getStatus()))
                .orElseThrow(() -> new BusinessException("Vui lòng chọn chuyên viên đang hoạt động."));
    }

    private boolean isAvailable(User operator, LocalDateTime date, long appointmentId, long reservationId) {
        ConsultantWorkingDay day = workingDayRepository.findByOperatorIdAndDate(operator.getId(), date.toLocalDate()).orElse(null);
        LocalTime start = day == null ? OPENS_AT : day.getStart();
        LocalTime end = day == null ? CLOSES_AT : day.getEnd();
        return date.getDayOfWeek() != DayOfWeek.SUNDAY && fitsWorkingHours(date, start, end)
                && activeTimes(operator.getId(), date.toLocalDate(), appointmentId, reservationId)
                .noneMatch(time -> time.isBefore(date.plusMinutes(SLOT_MINUTES)) && time.plusMinutes(SLOT_MINUTES).isAfter(date));
    }

    private void requireAvailable(User operator, LocalDateTime date, long appointmentId, long reservationId) {
        if (!isAvailable(operator, date, appointmentId, reservationId)) {
            throw new BusinessException("Chuyên viên không có ca làm hoặc đang bận vào giờ hẹn.");
        }
    }

    private Stream<LocalDateTime> activeTimes(long operatorId, LocalDate day, long appointmentId, long reservationId) {
        LocalDateTime start = day.atStartOfDay();
        LocalDateTime end = day.plusDays(1).atStartOfDay();
        return Stream.concat(
                appointmentRepository.findActiveTimes(operatorId, appointmentId, start, end).stream(),
                reservationRepository.findActiveConsultationTimes(operatorId, reservationId, start, end).stream());
    }

    private boolean isActive(AppointmentStatus status) {
        return status == AppointmentStatus.PENDING || status == AppointmentStatus.CONFIRMED;
    }

    private void requireEditableReservation(Reservation reservation) {
        entityManager.refresh(reservation, LockModeType.PESSIMISTIC_WRITE);
        if (reservation.getStatus() == ReservationStatus.CANCELLED || reservation.getStatus() == ReservationStatus.EXPIRED) {
            throw new BusinessException("Đơn đặt vé đã hủy hoặc hết hạn nên không thể cập nhật lịch tư vấn.");
        }
    }

    private String normalizePhone(String phone) {
        if (phone == null || !phone.matches("[+0-9 ().-]+")) {
            return "";
        }
        return phone.replaceAll("[^0-9]", "");
    }

    private String optionalValue(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reservation> findAll() {
        return reservationRepository.findByHasConsultationTrueOrderByCreatedAtDesc();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Reservation> findByPhone(String phone) {
        return reservationRepository.findByHasConsultationTrueAndCustomerPhoneOrderByCreatedAtDesc(phone);
    }

    @Override
    @Transactional(readOnly = true)
    public Reservation findByBookingCode(String bookingCode) {
        return reservationRepository.findByBookingCode(bookingCode)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn đặt vé với mã: " + bookingCode));
    }

    @Override
    @Transactional(readOnly = true)
    public Appointment findStandaloneByCode(String code) {
        return appointmentRepository.findByAppointmentCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch hẹn tư vấn."));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Appointment> findStandalone(String phone) {
        return phone == null || phone.isBlank()
                ? appointmentRepository.findAllByOrderByCreatedAtDesc()
                : appointmentRepository.findByPhoneOrderByCreatedAtDesc(normalizePhone(phone));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConsultantWorkingDay> findUpcomingWorkingDays() {
        return workingDayRepository.findByDateGreaterThanEqualOrderByDateAscOperatorIdAsc(LocalDate.now(OFFICE_ZONE));
    }

    @Override
    @Transactional(readOnly = true)
    public long count() {
        return reservationRepository.countByHasConsultationTrue() + appointmentRepository.count();
    }

    @Override
    @Transactional(readOnly = true)
    public long countPending() {
        return reservationRepository.countByHasConsultationTrueAndConsultationStatus(AppointmentStatus.PENDING)
                + appointmentRepository.countByStatus(AppointmentStatus.PENDING);
    }
}
