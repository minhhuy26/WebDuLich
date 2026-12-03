package com.dulich.ticketmanagement.entity;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.dulich.ticketmanagement.entity.enums.*;
/** Read contract shared by an inventory position and a historical ticket. */
public interface TravelItem {
 Long getId(); TransportType getTransportType(); String getVehicleCode(); String getVehicleName();
 String getDeparturePlace(); String getArrivalPlace(); LocalDateTime getDepartureTime(); LocalDateTime getArrivalTime();
 LocalDateTime getEffectiveDepartureTime(); LocalDateTime getEffectiveArrivalTime();
 String getSeatNumber(); String getSeatClass(); BigDecimal getBasePrice(); BigDecimal getExtraFee(); TicketStatus getStatus();
 default String getDisplayVehicleName() { return getVehicleName().replaceFirst("(?iu)^Demo đổi vé\\s*·\\s*", ""); }
 default String getDisplayVehicleCode() { return getVehicleCode().replaceFirst("(?i)^DEMO-", ""); }
 default String getPassengerName(){return null;} default String getIdCard(){return null;}
 default PassengerType getPassengerType(){return PassengerType.ADULT;}
 default java.time.LocalDate getBirthDate(){return null;}
}
