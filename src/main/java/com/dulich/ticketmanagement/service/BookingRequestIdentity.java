package com.dulich.ticketmanagement.service;

import com.dulich.ticketmanagement.dto.ReservationRequestDto;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;

/** Stores only a digest; passenger and contact details never become lock names. */
public final class BookingRequestIdentity {
    private BookingRequestIdentity() {}
    public static String fingerprint(ReservationRequestDto request) {
        StringBuilder data=new StringBuilder();
        append(data, request.getTicketId(),request.getReturnTicketId(),request.isRoundTrip(),request.getReturnDate(),
                request.getCustomerName(),request.getCustomerPhone(),request.getCustomerEmail(),request.isBookerIsPassenger(),
                request.getQuotedTotal()==null?null:request.getQuotedTotal().stripTrailingZeros().toPlainString());
        int index=0;
        if(request.getTripId()!=null || request.getReturnTripId()!=null)
            append(data,request.getTripId(),request.getSeatClass(),request.getReturnTripId(),request.getReturnSeatClass());
        for(var passenger:request.getPassengers()) {
            String name=request.isBookerIsPassenger() && index++==0?request.getCustomerName():passenger.getFullName();
            name=name==null?null:Normalizer.normalize(name,Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                    .replace('đ','d').replace('Đ','D').strip().replaceAll("\\s+"," ").toUpperCase(Locale.ROOT);
            append(data,name,passenger.getIdCard()==null?"":passenger.getIdCard().strip().toUpperCase(Locale.ROOT),
                    passenger.getTitle(),passenger.getBirthDate(),passenger.getPassengerType(),passenger.getSeatNumber(),
                    passenger.getReturnSeatNumber(),passenger.getBaggageKg(),passenger.getAccompanyingPassengerIndex(),passenger.isSeparateSeat());
        }
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data.toString().getBytes(StandardCharsets.UTF_8))); }
        catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static void append(StringBuilder target,Object... fields) {
        for(Object field:fields) { String value=field==null?"<null>":field.toString();target.append(value.length()).append(':').append(value); }
    }
}
