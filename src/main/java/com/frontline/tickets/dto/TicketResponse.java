package com.frontline.tickets.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** An issued ticket as the client sees it: every field except the idempotency key. */
public record TicketResponse(
        UUID id,
        Long eventId,
        Long ticketTypeId,
        String ticketTypeName,
        BigDecimal price,
        String buyerEmail,
        Instant issuedAt) {
}
