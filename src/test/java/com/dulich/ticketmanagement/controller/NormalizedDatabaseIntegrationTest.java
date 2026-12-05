package com.dulich.ticketmanagement.controller;

import com.dulich.ticketmanagement.dto.*;
import com.dulich.ticketmanagement.entity.*;
import com.dulich.ticketmanagement.entity.enums.*;
import com.dulich.ticketmanagement.exception.BusinessException;
import com.dulich.ticketmanagement.repository.*;
import com.dulich.ticketmanagement.service.*;
import jakarta.persistence.EntityManager;
import org.hibernate.Session;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doCallRealMethod;

@SpringBootTest(properties={"app.tickets.first-departure=2000-01-01", "app.demo-data.enabled=false","spring.jpa.hibernate.ddl-auto=none"})
@EnabledIfSystemProperty(named="booking.sql.tests",matches="true")
class NormalizedDatabaseIntegrationTest {
    @Autowired EntityManager em;
    @Autowired PlatformTransactionManager manager;
    @Autowired TripSeatRepository seats;
    @Autowired ReservationRepository orders;
    @Autowired ReservationService reservations;
    @Autowired PaymentService payments;
    @Autowired AppointmentService appointments;
    @MockBean EmailService email;
    @MockBean TaskScheduler scheduler;
    @SpyBean QrCodeService qr;
    @Value("${spring.jpa.properties.hibernate.default_schema:dbo}")
    private String applicationSchema;
    private final List<Long> fixtureUsers=new ArrayList<>();
    private final List<Long> fixtureAppointments=new ArrayList<>();
    private final List<Long> fixtureSeats=new ArrayList<>();

    @BeforeEach void requireIsolatedDatabase() {
        tx(() -> {
            String catalog = em.unwrap(Session.class).doReturningWork(connection -> connection.getCatalog());
            assertTrue(catalog != null && catalog.toLowerCase(Locale.ROOT).matches("db10tests_[a-f0-9]{12}"),
                    "Committed integration fixtures require the isolated Db10Tests database");
            return null;
        });
    }

    @AfterEach void removeCommittedFixtures(){tx(()->{
        for(Long id:fixtureAppointments) em.createNativeQuery("DELETE FROM LichHenTuVan WHERE id=:id").setParameter("id",id).executeUpdate();
        for(Long id:fixtureUsers){
            em.createNativeQuery("DELETE FROM GiaoDich WHERE don_dat_cho_id IN (SELECT id FROM DonDatCho WHERE nguoi_dung_id=:id)").setParameter("id",id).executeUpdate();
            em.createNativeQuery("DELETE FROM Ve WHERE hanh_khach_id IN (SELECT p.id FROM HanhKhachDatCho p JOIN DonDatCho d ON d.id=p.don_dat_cho_id WHERE d.nguoi_dung_id=:id)").setParameter("id",id).executeUpdate();
            em.createNativeQuery("DELETE FROM HanhKhachDatCho WHERE don_dat_cho_id IN (SELECT id FROM DonDatCho WHERE nguoi_dung_id=:id)").setParameter("id",id).executeUpdate();
            em.createNativeQuery("DELETE FROM DonDatCho WHERE nguoi_dung_id=:id").setParameter("id",id).executeUpdate();
            em.createNativeQuery("DELETE FROM LichLamViecTuVan WHERE nhan_vien_id=:id").setParameter("id",id).executeUpdate();
            em.createNativeQuery("DELETE FROM NguoiDung WHERE id=:id").setParameter("id",id).executeUpdate();
        }
        var tripIds=new HashSet<Long>();
        for(Long id:fixtureSeats){var seat=em.find(TripSeat.class,id);tripIds.add(seat.getTrip().getId());em.remove(seat);}
        em.flush();for(Long id:tripIds)em.remove(em.find(Trip.class,id));
        return null;
    });}

    private <T> T tx(java.util.function.Supplier<T> action){return new TransactionTemplate(manager).execute(s->action.get());}
    private record Fixture(TripSeat seat,User user){}
    private Fixture fixture(){return fixture(TransportType.AIR);}
    private Fixture fixture(TransportType type){return tx(()->{
        String code="DB10-"+UUID.randomUUID().toString().substring(0,8);
        User user=new User(code,"test-only","Audit",code+"@example.invalid","0900000000",UserRole.ROLE_TRAVELER);em.persist(user);
        TripSeat seat=new TripSeat();seat.setTransportType(type);seat.setVehicleCode(code);seat.setVehicleName("SQL test");
        seat.setDeparturePlace("A");seat.setArrivalPlace("B");seat.setDepartureTime(LocalDateTime.now().plusDays(3));seat.setArrivalTime(seat.getDepartureTime().plusHours(2));
        seat.setSeatNumber("12A");seat.setSeatClass(type==TransportType.AIR?"ECONOMY":"SOFT_SEAT");seat.setBasePrice(BigDecimal.valueOf(500000));seats.saveAndFlush(seat);
        fixtureUsers.add(user.getId());fixtureSeats.add(seat.getId());return new Fixture(seat,user);
    });}
    private ReservationRequestDto request(Fixture f){
        var dto=new ReservationRequestDto();dto.setTicketId(f.seat().getId());dto.setCustomerName("Audit");dto.setCustomerPhone("0900000000");dto.setCustomerEmail("audit@example.invalid");dto.setQuotedTotal(BigDecimal.valueOf(620000));
        var pax=new PassengerDto("AUDIT PASSENGER","001200001234",PassengerType.ADULT,f.seat().getTransportType()==TransportType.AIR?"AUTO":"12A");pax.setTitle(PassengerTitle.MALE);pax.setBirthDate(LocalDate.of(1990,1,1));dto.setPassengers(List.of(pax));return dto;
    }
    private PassengerDto baby(Fixture f) {
        var p=new PassengerDto("AUDIT BABY",null,PassengerType.INFANT,"SHARED");p.setTitle(PassengerTitle.FEMALE);
        p.setBirthDate(f.seat().getDepartureTime().toLocalDate().minusYears(1));p.setAccompanyingPassengerIndex(0);return p;
    }
    private ReservationRequestDto airFamily(Fixture f) {
        var dto = request(f);
        var adult = dto.getPassengers().get(0);
        adult.setSeatNumber(f.seat().getSeatNumber());
        dto.setPassengers(List.of(adult, baby(f)));
        dto.setQuotedTotal(BigDecimal.valueOf(710000));
        return dto;
    }
    private void addPosition(Fixture f) {tx(()->{
        TripSeat source=seats.findById(f.seat().getId()).orElseThrow();TripSeat second=new TripSeat();second.setTrip(source.getTrip());
        second.setSeatNumber("12B");second.setSeatClass(source.getSeatClass());second.setBasePrice(source.getBasePrice());seats.saveAndFlush(second);
        // Cleanup removes each shared trip only after its last position.
        fixtureSeats.add(second.getId());return null;
    });}
    @Test void adultAndInfantUseOneAirSeatButBothReceiveTicketsAndQr() {
        Fixture f=fixture();var dto=airFamily(f);
        String code=reservations.createHoldReservation(dto,f.user()).getBookingCode();payments.processPayment(new PaymentRequestDto(code,PaymentMethod.CASH,BigDecimal.ONE));
        tx(()->{var order=orders.findByBookingCode(code).orElseThrow();assertEquals(2,order.getTickets().size());
            assertEquals(1,order.getTickets().stream().filter(Ticket::occupiesSeat).count());
            assertEquals(1,order.getTickets().stream().map(t->t.getSeat().getId()).distinct().count());
            assertTrue(order.getTickets().stream().allMatch(t->t.getStatus()==TicketStatus.ISSUED && t.getQrCodeData().startsWith("data:image")));
            var child=order.getTickets().stream().filter(Ticket::isSharingSeat).findFirst().orElseThrow();assertTrue(child.getCustomerSeatLabel().contains("Không chiếm chỗ"));
            assertEquals(0,child.getExtraFee().signum());return null;});
    }
    @Test void trainChildUnderSixSharesWithoutFareOrBaggageFee() {
        Fixture f=fixture(TransportType.TRAIN);var dto=request(f);dto.setPassengers(List.of(dto.getPassengers().get(0),baby(f)));dto.setQuotedTotal(BigDecimal.valueOf(510000));
        String code=reservations.createHoldReservation(dto,f.user()).getBookingCode();
        tx(()->{var order=orders.findByBookingCode(code).orElseThrow();assertEquals(1,order.getTickets().stream().filter(Ticket::occupiesSeat).count());
            assertEquals(0,order.getTickets().stream().filter(Ticket::isSharingSeat).findFirst().orElseThrow().getFinalPrice().signum());return null;});
        reservations.cancelReservation(code,"test");tx(()->{assertEquals(TicketStatus.AVAILABLE,seats.findById(f.seat().getId()).orElseThrow().getStatus());return null;});
    }
    @Test void trainChildUnderSixCanBuyASeparateSeatAtChildFare() {
        Fixture f=fixture(TransportType.TRAIN);addPosition(f);var dto=request(f);var baby=baby(f);baby.setSeparateSeat(true);baby.setSeatNumber("12B");
        dto.setPassengers(List.of(dto.getPassengers().get(0),baby));dto.setQuotedTotal(BigDecimal.valueOf(895000));
        String code=reservations.createHoldReservation(dto,f.user()).getBookingCode();
        tx(()->{var order=orders.findByBookingCode(code).orElseThrow();assertEquals(2,order.getTickets().stream().filter(Ticket::occupiesSeat).count());assertEquals(0,order.getTotalAmount().compareTo(BigDecimal.valueOf(895000)));return null;});
    }
    @Test void repeatedConcurrentAutoSeatRequestCreatesExactlyOneOrder() throws Exception {
        Fixture f=fixture();addPosition(f);var one=request(f);var two=request(f);two.setRequestKey(one.getRequestKey());
        var pool=Executors.newFixedThreadPool(2);var start=new CountDownLatch(1);
        try {
            var first=pool.submit(()->{start.await();return reservations.createHoldReservation(one,f.user()).getBookingCode();});
            var second=pool.submit(()->{start.await();return reservations.createHoldReservation(two,f.user()).getBookingCode();});start.countDown();
            String code=first.get(20,TimeUnit.SECONDS);assertEquals(code,second.get(20,TimeUnit.SECONDS));
            tx(()->{assertEquals(1,orders.findByUserIdOrderByCreatedAtDesc(f.user().getId()).size());
                assertEquals(1,seats.findByVehicleAndDepartureTime(f.seat().getVehicleCode(),f.seat().getDepartureTime()).stream().filter(s->s.getStatus()!=TicketStatus.AVAILABLE).count());return null;});
            two.setCustomerName("Changed payload");assertThrows(BusinessException.class,()->reservations.createHoldReservation(two,f.user()));
        }finally{pool.shutdownNow();}
    }
    @Test void infantFirstInTheFormStillReferencesTheCorrectAdult() {
        Fixture f=fixture();var dto=airFamily(f);var baby=dto.getPassengers().get(1);baby.setAccompanyingPassengerIndex(1);
        dto.setPassengers(List.of(baby,dto.getPassengers().get(0)));
        String code=reservations.createHoldReservation(dto,f.user()).getBookingCode();
        tx(()->{var order=orders.findByBookingCode(code).orElseThrow();assertEquals("AUDIT BABY",order.getTickets().get(0).getPassengerName());var child=order.getTickets().stream().filter(Ticket::isSharingSeat).findFirst().orElseThrow();
            assertEquals("AUDIT PASSENGER",child.getAccompanyingTicket().getPassengerName());return null;});
    }
    @Test void twelveYearOldPaysAdultAirFareWithoutRequiringAnAdultDocumentNumber() {
        Fixture f=fixture();addPosition(f);var dto=request(f);var child=new PassengerDto("AUDIT CHILD",null,PassengerType.ADULT,"12B");
        child.setTitle(PassengerTitle.MALE);child.setBirthDate(f.seat().getDepartureTime().toLocalDate().minusYears(12));
        child.setAccompanyingPassengerIndex(0);
        dto.getPassengers().get(0).setSeatNumber("12A");
        dto.setPassengers(List.of(dto.getPassengers().get(0),child));dto.setQuotedTotal(BigDecimal.valueOf(1280000));
        String code=reservations.createHoldReservation(dto,f.user()).getBookingCode();
        tx(()->{assertEquals(2,orders.findByBookingCode(code).orElseThrow().getTickets().stream().filter(Ticket::occupiesSeat).count());return null;});
    }
    @Test void failedPaymentAndExpiredHoldReleaseTheOnlySeatForAdultAndInfant() {
        for(boolean expired:List.of(false,true)) {
            Fixture f=fixture();var dto=airFamily(f);
            String code=reservations.createHoldReservation(dto,f.user()).getBookingCode();
            if(expired) tx(()->{orders.findByBookingCode(code).orElseThrow().setHoldExpiresAt(LocalDateTime.now().minusSeconds(5));return null;});
            var payment=new PaymentRequestDto(code,PaymentMethod.CASH,BigDecimal.ONE);payment.setSimulateFailure(!expired);payments.processPayment(payment);
            tx(()->{var order=orders.findByBookingCode(code).orElseThrow();assertEquals(ReservationStatus.CANCELLED,order.getStatus());
                assertTrue(order.getTickets().stream().allMatch(t->t.getStatus()==TicketStatus.CANCELLED && t.getQrCodeData()==null));
                assertEquals(TicketStatus.AVAILABLE,seats.findById(f.seat().getId()).orElseThrow().getStatus());return null;});
        }
    }
    @Test void exchangingAdultAndInfantUsesOneReplacementSeatAndPreservesOldQr() {
        Fixture original=fixture();Fixture replacement=fixture();
        tx(()->{var next=seats.findById(replacement.seat().getId()).orElseThrow();next.setDepartureTime(original.seat().getDepartureTime().plusDays(1));next.setArrivalTime(next.getDepartureTime().plusHours(2));return null;});
        var dto=airFamily(original);
        String code=reservations.createHoldReservation(dto,original.user()).getBookingCode();payments.processPayment(new PaymentRequestDto(code,PaymentMethod.CASH,BigDecimal.ONE));
        List<String> oldQr=tx(()->orders.findByBookingCode(code).orElseThrow().getTickets().stream().map(Ticket::getQrCodeData).toList());
        var quote=reservations.quoteExchange(code,false,replacement.seat().getId());
        reservations.exchangeTickets(code,false,replacement.seat().getId(),quote.previousSeatId(),quote.adjustment());
        tx(()->{var order=orders.findByBookingCode(code).orElseThrow();assertEquals(4,order.getTicketHistory().size());
            assertEquals(1,order.getTickets().stream().filter(Ticket::occupiesSeat).count());
            assertEquals(1,order.getTickets().stream().map(t->t.getSeat().getId()).distinct().count());
            assertEquals(oldQr,order.getTicketHistory().stream().filter(t->t.getStatus()==TicketStatus.REPLACED).map(Ticket::getQrCodeData).toList());
            assertEquals(TicketStatus.AVAILABLE,seats.findById(original.seat().getId()).orElseThrow().getStatus());return null;});
    }
    @Test void schemaContainsOnlyTheTenApprovedApplicationTables() {
        tx(() -> {
            List<?> actual = em.createNativeQuery("""
                    SELECT LOWER(table_name) FROM information_schema.tables
                    WHERE table_schema = :schema AND table_type = 'BASE TABLE' AND LOWER(table_name) <> 'sysdiagrams'
                    """).setParameter("schema", applicationSchema).getResultList();
            assertEquals(Set.of("nguoidung", "chuyendi", "chochuyen", "dondatcho", "hanhkhachdatcho",
                    "ve", "giaodich", "lichlamviectuvan", "lichhentuvan", "quytacgiave"), new HashSet<>(actual));
            return null;
        });
    }

    @Test void twoConcurrentTransactionsCannotSellTheSamePhysicalPosition() throws Exception {
        Fixture fixture=fixture();var ready=new CountDownLatch(2);var start=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
        try {
            Callable<Object> compete=()->{ready.countDown();start.await();try{return reservations.createHoldReservation(request(fixture),fixture.user()).getBookingCode();}catch(RuntimeException e){return e;}};
            Future<Object> first=pool.submit(compete),second=pool.submit(compete);assertTrue(ready.await(5,TimeUnit.SECONDS));start.countDown();
            List<Object> outcomes=List.of(first.get(25,TimeUnit.SECONDS),second.get(25,TimeUnit.SECONDS));
            assertEquals(1,outcomes.stream().filter(String.class::isInstance).count());
            var failure=(RuntimeException)outcomes.stream().filter(RuntimeException.class::isInstance).findFirst().orElseThrow();
            assertTrue(failure instanceof BusinessException || failure instanceof org.springframework.dao.DataIntegrityViolationException || failure instanceof org.springframework.dao.CannotAcquireLockException,failure.toString());
            tx(()->{assertEquals(1L,em.createQuery("SELECT COUNT(t) FROM Ticket t WHERE t.seat.id=:seat AND t.status IN ('HELD','ISSUED')",Long.class).setParameter("seat",fixture.seat().getId()).getSingleResult());return null;});
        } finally {pool.shutdownNow();}
    }
    @Test void failureDuringQrIssuanceRollsBackTheWholePayment(){
        Fixture fixture = fixture();
        String code = reservations.createHoldReservation(airFamily(fixture), fixture.user()).getBookingCode();
        doCallRealMethod().doReturn("").when(qr).generateBase64QrCode(anyString(), anyInt(), anyInt());
        assertThrows(BusinessException.class, () -> payments.processPayment(new PaymentRequestDto(code, PaymentMethod.CASH, BigDecimal.ONE)));
        tx(() -> {
            Reservation order = orders.findByBookingCode(code).orElseThrow();
            assertEquals(ReservationStatus.CREATED, order.getStatus());
            assertTrue(order.getTransDetails().isEmpty());
            assertEquals(2, order.getTickets().size());
            for (Ticket ticket : order.getTickets()) {
                assertEquals(TicketStatus.HELD, ticket.getStatus());
                assertNull(ticket.getTicketCode());
                assertNull(ticket.getQrCodeData());
            }
            return null;
        });
    }
    @Test void expiredPaymentCommitsCancellationAndOneFailedAttemptAcrossTransactions(){
        Fixture fixture=fixture();String code=reservations.createHoldReservation(request(fixture),fixture.user()).getBookingCode();
        tx(()->{orders.findByBookingCode(code).orElseThrow().setHoldExpiresAt(LocalDateTime.now().minusSeconds(5));return null;});
        var first=payments.processPayment(new PaymentRequestDto(code,PaymentMethod.VNPAY,BigDecimal.ONE));
        var retry=payments.processPayment(new PaymentRequestDto(code,PaymentMethod.VNPAY,BigDecimal.ONE));
        assertEquals(first.getId(),retry.getId());assertEquals(PaymentStatus.FAILED,first.getPaymentStatus());
        tx(()->{var order=orders.findByBookingCode(code).orElseThrow();assertEquals(ReservationStatus.CANCELLED,order.getStatus());
            assertEquals(1,order.getTransDetails().size());assertTrue(order.getTickets().stream().allMatch(t->t.getStatus()==TicketStatus.CANCELLED && t.getQrCodeData()==null));
            assertEquals(TicketStatus.AVAILABLE,seats.findById(fixture.seat().getId()).orElseThrow().getStatus());return null;});
    }
    @Test void unifiedAppointmentsRejectOverlappingBookingsAndConflictingDayOff() throws Exception {
        LocalDate day=LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(14);while(day.getDayOfWeek()==DayOfWeek.SUNDAY)day=day.plusDays(1);LocalDateTime slot=day.atTime(10,0);
        User operator=tx(()->{String id="OP-"+UUID.randomUUID().toString().substring(0,8);User user=new User(id,"test-only","Operator",id+"@example.invalid","0900000000",UserRole.ROLE_OPERATOR);em.persist(user);return user;});
        Appointment form=new Appointment();form.setCustomerName("SQL appointment");form.setPhone("0"+String.format("%09d",Math.floorMod(UUID.randomUUID().hashCode(),1000000000)));form.setPreferredDate(slot);
        fixtureUsers.add(operator.getId());
        appointments.setWorkingDay(operator.getId(), day, false, LocalTime.of(10, 0), LocalTime.of(10, 30));
        assertEquals(List.of("10:00"), appointments.availableSlots(day, null).times());
        var competing = new Appointment();
        competing.setCustomerName("SQL competing appointment");
        competing.setPhone(form.getPhone().charAt(9) == '9' ? form.getPhone().substring(0,9) + "8" : form.getPhone().substring(0,9) + "9");
        competing.setPreferredDate(slot);
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        Appointment saved;
        try {
            Callable<Appointment> first = () -> { start.await(); try { return appointments.scheduleStandalone(form); } catch (BusinessException ex) { return null; } };
            Callable<Appointment> second = () -> { start.await(); try { return appointments.scheduleStandalone(competing); } catch (BusinessException ex) { return null; } };
            var firstResult = executor.submit(first);
            var secondResult = executor.submit(second);
            start.countDown();
            List<Appointment> successful = java.util.stream.Stream.of(firstResult.get(20, TimeUnit.SECONDS), secondResult.get(20, TimeUnit.SECONDS))
                    .filter(Objects::nonNull).toList();
            successful.forEach(booking -> fixtureAppointments.add(booking.getId()));
            assertEquals(1, successful.size());
            saved = successful.get(0);
        } finally {
            executor.shutdownNow();
        }
        assertTrue(saved.getAppointmentCode().startsWith("APPT-"));
        assertTrue(appointments.availableSlots(day, null).times().isEmpty());
        assertThrows(BusinessException.class,()->appointments.scheduleStandalone(form));
        long assigned=tx(()->em.find(Appointment.class,saved.getId()).getAssignedOperator().getId());
        LocalDate finalDay=day;assertThrows(BusinessException.class,()->appointments.setWorkingDay(assigned,finalDay,true,null,null));
    }
}
