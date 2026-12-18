package com.frontline.tickets.dto;

import java.math.BigDecimal;

/**
 * One ticket type's line in an event's sales. For a ticket type that has since been deleted,
 * capacity, placesLeft and soldOut are null: only its copied name and its sales are known.
 */
public record TicketTypeSales(
        Long ticketTypeId,
        String name,
        Integer capacity,
        int issued,
        Integer placesLeft,
        Boolean soldOut,
        BigDecimal revenue) {
}
