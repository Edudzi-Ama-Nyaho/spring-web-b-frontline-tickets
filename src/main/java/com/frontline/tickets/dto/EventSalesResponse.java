package com.frontline.tickets.dto;

import java.math.BigDecimal;
import java.util.List;

/** An event's sales: one line per ticket type, and totals that add up those lines. */
public record EventSalesResponse(
        Long eventId,
        List<TicketTypeSales> ticketTypes,
        int totalIssued,
        BigDecimal totalRevenue) {
}
