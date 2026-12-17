package com.frontline.tickets.service;

/** Everything the buyer sent for one ticket: where from the path, who from the body. */
public record TicketInput(
        Long eventId,
        Long ticketTypeId,
        String idempotencyKey,
        String buyerEmail) {
}
