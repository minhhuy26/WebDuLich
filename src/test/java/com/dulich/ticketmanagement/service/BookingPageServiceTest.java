package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.entity.Reservation;
import com.dulich.ticketmanagement.entity.Ticket;
import com.dulich.ticketmanagement.entity.enums.TicketStatus;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class BookingPageServiceTest {
    private final BookingPageService pages=new BookingPageService(null,null,null,new QrCodeService(),null);

    @Test void legacyQrPayloadRendersWithoutChangingTheStoredHistoricalValue(){
        var order=new Reservation();var ticket=new Ticket();ticket.setStatus(TicketStatus.ISSUED);
        ticket.setQrCodeData("LEGACY-ORIGINAL-PAYLOAD");order.setTickets(List.of(ticket));
        pages.issuedLegs(order);
        assertEquals("LEGACY-ORIGINAL-PAYLOAD",ticket.getQrCodeData());
        assertTrue(ticket.getDisplayQrCodeData().startsWith("data:image/png;base64,"));
    }

    @Test void existingQrImageIsUsedUnchangedAndCancelledTicketsAreNotReissued(){
        var order=new Reservation();var issued=new Ticket();issued.setStatus(TicketStatus.ISSUED);
        issued.setQrCodeData("data:image/png;base64,original-image");
        var cancelled=new Ticket();cancelled.setStatus(TicketStatus.CANCELLED);cancelled.setQrCodeData("old-cancelled-payload");
        order.setTickets(List.of(issued,cancelled));
        var legs = pages.issuedLegs(order);
        assertEquals(List.of(issued), legs.get(0).tickets().stream().map(TicketLeg.TravelerFare::ticket).toList());
        assertEquals(issued.getQrCodeData(),issued.getDisplayQrCodeData());
        assertEquals("old-cancelled-payload",cancelled.getQrCodeData());
        assertEquals("old-cancelled-payload",cancelled.getDisplayQrCodeData());
    }

    @Test void absentHistoricalQrAndTicketCodeStayAbsent() {
        var order = new Reservation();
        var ticket = new Ticket();
        ticket.setStatus(TicketStatus.ISSUED);
        order.setTickets(List.of(ticket));
        assertEquals(ticket, pages.issuedLegs(order).get(0).tickets().get(0).ticket());
        assertNull(ticket.getDisplayQrCodeData());
        assertNull(ticket.getQrCodeData());
    }
}
