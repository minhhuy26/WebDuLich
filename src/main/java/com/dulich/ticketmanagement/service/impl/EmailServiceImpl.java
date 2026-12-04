package com.dulich.ticketmanagement.service.impl;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Appointment;
import com.dulich.ticketmanagement.service.EmailService;
import com.dulich.ticketmanagement.support.MoneyFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

import jakarta.mail.internet.MimeMessage;
import java.time.format.DateTimeFormatter;

@Service
public class EmailServiceImpl implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailServiceImpl.class);
    private static final DateTimeFormatter APPOINTMENT_TIME = DateTimeFormatter.ofPattern("HH:mm - dd/MM/yyyy");

    private final JavaMailSender mailSender;
    private final MoneyFormatter moneyFormatter;

    @Value("${spring.mail.username:}")
    private String fromEmail;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${app.public-base-url}")
    private String publicBaseUrl;

    public EmailServiceImpl(JavaMailSender mailSender) {
        this(mailSender,new MoneyFormatter());
    }

    @Autowired
    public EmailServiceImpl(JavaMailSender mailSender, MoneyFormatter moneyFormatter) {
        this.mailSender = mailSender;
        this.moneyFormatter = moneyFormatter;
    }

    private String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }

    @Override
    @Async
    public void sendReservationHeldEmail(Reservation reservation) {
        if (reservation == null || reservation.getCustomerEmail() == null || reservation.getCustomerEmail().isBlank()) {
            return;
        }
        String subject = "【VietTravel Hub】Xác nhận giữ chỗ thành công mã: " + reservation.getBookingCode();
        String content = "<div style='font-family: Arial, sans-serif; max-width: 600px; line-height: 1.6; color: #333;'>" +
                "<h2 style='color: #0f2942;'>Kính chào Quý khách " + esc(reservation.getCustomerName()) + "!</h2>" +
                "<p>Quý khách vừa thực hiện giữ chỗ thành công trên hệ thống <b>VietTravel Hub</b>:</p>" +
                "<div style='background: #f1f5f9; padding: 16px; border-radius: 8px; margin: 16px 0;'>" +
                "<p style='margin: 4px 0;'>Mã đơn đặt chỗ: <b style='color: #0062d2; font-size: 16px;'>" + esc(reservation.getBookingCode()) + "</b></p>" +
                "<p>Chiều đi: " + esc(reservation.getDeparturePlace()) + " ➔ " + esc(reservation.getArrivalPlace()) + "</p>" +
                (Boolean.TRUE.equals(reservation.getIsRoundTrip()) ? "<p>Chiều về: " + esc(reservation.getArrivalPlace())
                        + " ➔ " + esc(reservation.getDeparturePlace()) + " · " + reservation.getReturnDate() + "</p>" : "") +
                "<p style='margin: 4px 0;'>Phương tiện: <b>" + esc(reservation.getTransportType().getFullName()) + "</b></p>" +
                "<p style='margin: 4px 0;'>Số lượng hành khách: <b>" + reservation.getPassengerCount() + " khách</b></p>" +
                "<p style='margin: 4px 0;'>Tổng tiền thanh toán: <b style='color: #d9531e; font-size: 16px;'>" + moneyFormatter.number(reservation.getTotalAmount()) + " VNĐ</b></p>" +
                "</div>" +
                "<p style='color: #b45309; font-weight: bold;'>Hạn thanh toán: " + reservation.getPaymentDeadline() + ".</p>" +
                "<p>Vui lòng hoàn tất thanh toán mô phỏng trước thời hạn để nhận vé điện tử và mã QR.</p>" +
                "<p>Trân trọng,<br><b>Đội ngũ VietTravel Hub</b></p>" +
                "</div>";
        sendHtmlEmail(reservation.getCustomerEmail(), subject, content);
    }

    @Override
    @Async
    public void sendReservationConfirmedEmail(Reservation reservation) {
        if (reservation == null || reservation.getCustomerEmail() == null || reservation.getCustomerEmail().isBlank()) {
            return;
        }
        String subject = "【VietTravel Hub】Vé điện tử mô phỏng mã: " + reservation.getBookingCode();
        String lookupUrl = UriComponentsBuilder.fromUriString(publicBaseUrl)
                .pathSegment("my-bookings", "lookup").queryParam("code", "{code}")
                .encode().buildAndExpand(reservation.getBookingCode()).toUriString();
        String content = "<div style='font-family: Arial, sans-serif; max-width: 600px; line-height: 1.6; color: #333;'>" +
                "<h2 style='color: #059669;'>Chúc mừng Quý khách " + esc(reservation.getCustomerName()) + "!</h2>" +
                "<p>Đơn đặt vé <b>" + esc(reservation.getBookingCode()) + "</b> đã thanh toán mô phỏng thành công.</p>" +
                "<div style='background: #f8fafc; padding: 16px; border: 1px solid #cbd5e1; border-radius: 8px; margin: 16px 0;'>" +
                "<p>Chiều đi: " + esc(reservation.getDeparturePlace()) + " ➔ " + esc(reservation.getArrivalPlace()) + "</p>" +
                (Boolean.TRUE.equals(reservation.getIsRoundTrip()) ? "<p>Chiều về: " + esc(reservation.getArrivalPlace())
                        + " ➔ " + esc(reservation.getDeparturePlace()) + " · " + reservation.getReturnDate() + "</p>" : "") +
                "<p style='margin: 4px 0;'>Ngày khởi hành: <b>" + reservation.getDepartureDate() + "</b></p>" +
                "<p style='margin: 4px 0;'>Trạng thái: <b style='color: #059669;'>ĐÃ XÁC NHẬN & PHÁT HÀNH VÉ</b></p>" +
                "</div>" +
                "<p><a href=\"" + esc(lookupUrl) + "\">Tra cứu vé điện tử mô phỏng và mã QR</a></p>" +
                "<p>Với đơn vãng lai, nhập số điện thoại đã dùng khi đặt vé. Với đơn gắn với tài khoản, đăng nhập đúng tài khoản đã đặt.</p>" +
                "<p>Chúc Quý khách có một hành trình an toàn và trọn vẹn!</p>" +
                "<p>Trân trọng,<br><b>Đội ngũ VietTravel Hub</b></p>" +
                "</div>";
        sendHtmlEmail(reservation.getCustomerEmail(), subject, content);
    }

    @Override
    @Async
    public void sendReservationCancelledEmail(Reservation reservation) {
        if (reservation == null || reservation.getCustomerEmail() == null || reservation.getCustomerEmail().isBlank()) {
            return;
        }
        String subject = "【VietTravel Hub】Thông báo hủy đơn vé: " + reservation.getBookingCode();
        String content = "<div style='font-family: Arial, sans-serif; max-width: 600px; line-height: 1.6; color: #333;'>" +
                "<h2 style='color: #dc2626;'>Kính gửi Quý khách " + esc(reservation.getCustomerName()) + ",</h2>" +
                "<p>Đơn đặt vé <b>" + esc(reservation.getBookingCode()) + "</b> (" + esc(reservation.getDeparturePlace()) + " ➔ " + esc(reservation.getArrivalPlace()) + ") đã được hủy trên hệ thống.</p>" +
                "<p>Lý do: " + (reservation.getCancelReason() != null ? esc(reservation.getCancelReason()) : "Theo yêu cầu của khách hàng hoặc hết hạn giữ chỗ") + ".</p>" +
                "<p>Nếu cần hỗ trợ thêm thông tin, vui lòng liên hệ hotline VietTravel Hub.</p>" +
                "<p>Trân trọng,<br><b>Đội ngũ VietTravel Hub</b></p>" +
                "</div>";
        sendHtmlEmail(reservation.getCustomerEmail(), subject, content);
    }

    @Override
    @Async
    public void sendConsultationConfirmedEmail(Reservation reservation) {
        if (reservation == null || reservation.getCustomerEmail() == null || reservation.getCustomerEmail().isBlank()) {
            return;
        }
        String subject = "【VietTravel Hub】Xác nhận đăng ký lịch hẹn tư vấn đơn vé: " + reservation.getBookingCode();
        String content = "<div style='font-family: Arial, sans-serif; max-width: 600px; line-height: 1.6; color: #333;'>" +
                "<h2 style='color: #0062d2;'>Kính chào Quý khách " + esc(reservation.getCustomerName()) + "!</h2>" +
                "<p>Hệ thống <b>VietTravel Hub</b> đã tiếp nhận yêu cầu đặt lịch hẹn tư vấn cho chuyến đi của Quý khách:</p>" +
                "<div style='background: #f0fdf4; padding: 16px; border: 1px solid #bbf7d0; border-radius: 8px; margin: 16px 0;'>" +
                "<p>Mã lịch hẹn: <b>" + esc(reservation.getConsultationCode()) + "</b></p>" +
                "<p style='margin: 4px 0;'>Mã đơn vé liên quan: <b style='color: #15803d; font-size: 16px;'>" + esc(reservation.getBookingCode()) + "</b></p>" +
                "<p>Chiều đi: " + esc(reservation.getDeparturePlace()) + " ➔ " + esc(reservation.getArrivalPlace()) + "</p>" +
                (Boolean.TRUE.equals(reservation.getIsRoundTrip()) ? "<p>Chiều về: " + esc(reservation.getArrivalPlace())
                        + " ➔ " + esc(reservation.getDeparturePlace()) + " · " + reservation.getReturnDate() + "</p>" : "") +
                "<p style='margin: 4px 0;'>Thời gian hẹn tư vấn: <b>" + reservation.getConsultationDate().format(APPOINTMENT_TIME) + "</b> (giờ Việt Nam)</p>" +
                "<p style='margin: 4px 0;'>Số điện thoại liên hệ: <b>" + esc(reservation.getCustomerPhone()) + "</b></p>" +
                "<p style='margin: 4px 0;'>Ghi chú yêu cầu: <i>" + (reservation.getConsultationNotes() != null ? esc(reservation.getConsultationNotes()) : "Tư vấn chuyến đi") + "</i></p>" +
                "</div>" +
                "<p>Chuyên viên điều hành của chúng tôi sẽ liên hệ lại với Quý khách trước giờ hẹn.</p>" +
                "<p>Trân trọng cảm ơn Quý khách,<br><b>Phòng Điều Hành Dịch Vụ - VietTravel Hub</b></p>" +
                "</div>";
        sendHtmlEmail(reservation.getCustomerEmail(), subject, content);
    }

    @Override
    @Async
    public void sendStandaloneConsultationConfirmedEmail(Appointment appointment) {
        if (appointment.getEmail() == null || appointment.getEmail().isBlank()) return;
        String time = appointment.getPreferredDate().format(APPOINTMENT_TIME);
        String content = "<p>Chào " + esc(appointment.getCustomerName()) + ",</p>"
                + "<p>TobiGo đã ghi nhận lịch hẹn tư vấn của bạn.</p>"
                + "<p>Mã lịch hẹn: <b>" + esc(appointment.getAppointmentCode()) + "</b></p>"
                + "<p>Giờ hẹn: " + time + " (giờ Việt Nam)</p>";
        sendHtmlEmail(appointment.getEmail(), "TobiGo · Lịch hẹn tư vấn " + appointment.getAppointmentCode(), content);
    }

    private void sendHtmlEmail(String toEmail, String subject, String htmlContent) {
        if (mailSender == null || mailPassword == null || mailPassword.isBlank()) {
            log.info("[MOCK MAIL / DEV MODE] Giả lập gửi email thành công tới {}: Tiêu đề: {}", toEmail, subject);
            return;
        }
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            String sender = (fromEmail != null && !fromEmail.isBlank() && !fromEmail.startsWith("${"))
                    ? fromEmail : "support@viettravelhub.vn";
            helper.setFrom(sender);
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(htmlContent, true);
            mailSender.send(message);
            log.info("Đã gửi email SMTP thành công tới {}", toEmail);
        } catch (Exception ex) {
            log.warn("Không thể gửi email tới {}: {}", toEmail, ex.getMessage());
        }
    }
}
