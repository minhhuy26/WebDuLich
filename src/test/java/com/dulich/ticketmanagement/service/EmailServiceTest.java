package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Appointment;
import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.service.impl.EmailServiceImpl;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Properties;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

class EmailServiceTest {
    @Test
    void heldConfirmationPreservesTheFractionalAmount() throws Exception {
        JavaMailSender mail=mock(JavaMailSender.class);
        when(mail.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        var emails=new EmailServiceImpl(mail);ReflectionTestUtils.setField(emails,"mailPassword","mock-only");
        var order=new Reservation();order.setBookingCode("RES-FRACTION");order.setCustomerName("Audit");order.setCustomerEmail("audit@example.invalid");
        order.setTransportType(com.dulich.ticketmanagement.entity.enums.TransportType.AIR);
        order.setTotalAmount(new java.math.BigDecimal("1620000.25"));order.setHoldExpiresAt(java.time.LocalDateTime.now().plusMinutes(15));
        emails.sendReservationHeldEmail(order);
        var sent=ArgumentCaptor.forClass(MimeMessage.class);verify(mail).send(sent.capture());sent.getValue().saveChanges();
        assertTrue(htmlPart(sent.getValue()).contains("1.620.000,25 VNĐ"));
    }

    @Test
    void confirmationContainsLookupLinkWithCodeButWithoutPhone() throws Exception {
        JavaMailSender mail = mock(JavaMailSender.class);
        when(mail.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        EmailServiceImpl emails = new EmailServiceImpl(mail);
        ReflectionTestUtils.setField(emails, "mailPassword", "mock-only");
        ReflectionTestUtils.setField(emails, "publicBaseUrl", "https://tickets.example.invalid/tobigo/");
        Reservation order = new Reservation();
        order.setBookingCode("RES-EXAMPLE");
        order.setCustomerEmail("guest@example.invalid");
        order.setCustomerPhone("0912345678");

        emails.sendReservationConfirmedEmail(order);

        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail).send(sent.capture());
        sent.getValue().saveChanges();
        String html = htmlPart(sent.getValue());
        assertTrue(html.contains("href=\"https://tickets.example.invalid/tobigo/my-bookings/lookup?code=RES-EXAMPLE\""));
        assertTrue(html.contains("nhập số điện thoại đã dùng khi đặt vé"));
        assertFalse(html.contains(order.getCustomerPhone()));
    }

    @Test
    void bothAppointmentEmailsUseTheSameVietnameseDateAndTime() throws Exception {
        JavaMailSender mail = mock(JavaMailSender.class);
        when(mail.createMimeMessage()).thenAnswer(invocation -> new MimeMessage(Session.getInstance(new Properties())));
        var emails = new EmailServiceImpl(mail);
        ReflectionTestUtils.setField(emails, "mailPassword", "mock-only");
        LocalDateTime slot = LocalDateTime.of(2026, 12, 5, 9, 30);
        var order = new Reservation();
        order.setBookingCode("RES-CONSULTATION");
        order.setCustomerEmail("guest@example.invalid");
        order.setConsultationDate(slot);
        var appointment = new Appointment();
        appointment.setEmail("guest@example.invalid");
        appointment.setPreferredDate(slot);

        emails.sendConsultationConfirmedEmail(order);
        emails.sendStandaloneConsultationConfirmedEmail(appointment);

        var sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mail, times(2)).send(sent.capture());
        for (MimeMessage message : sent.getAllValues()) {
            message.saveChanges();
            String html = htmlPart(message);
            assertTrue(html.contains("09:30 - 05/12/2026"));
            assertTrue(html.contains("giờ Việt Nam"));
            assertFalse(html.contains("2026-12-05T09:30"));
        }
    }

    private String htmlPart(Part part) throws Exception {
        if (part.isMimeType("text/html")) return (String) part.getContent();
        if (!(part.getContent() instanceof Multipart multipart)) return "";
        for (int index = 0; index < multipart.getCount(); index++) {
            String html = htmlPart(multipart.getBodyPart(index));
            if (!html.isEmpty()) return html;
        }
        return "";
    }
}
