package com.frontline.tickets.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/**
 * One ticket type's line in an event's sales. For a ticket type that has since been deleted,
 * capacity, placesLeft and soldOut are null: only its copied name and its sales are known.
 */
public record TicketTypeSales(
        Long ticketTypeId,
        @Schema(description = "The name the tickets were sold under") String name,
        @Schema(description = "null for a deleted ticket type") Integer capacity,
        int issued,
        @Schema(description = "null for a deleted ticket type") Integer placesLeft,
        @Schema(description = "null for a deleted ticket type") Boolean soldOut,
        @Schema(description = "Sum of the prices the tickets were sold at") BigDecimal revenue) {
}
