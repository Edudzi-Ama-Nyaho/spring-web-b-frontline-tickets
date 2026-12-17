package com.frontline.tickets.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One issued ticket. The ticket type's name and price are copied in when it is issued, so the
 * ticket still reads correctly after its ticket type is edited or deleted (DESIGN.md D7).
 */
public record Ticket(
        UUID id,
        UUID idempotencyKey,
        Long eventId,
        Long ticketTypeId,
        String ticketTypeName,
        BigDecimal price,
        String buyerEmail,
        Instant issuedAt) {
}
