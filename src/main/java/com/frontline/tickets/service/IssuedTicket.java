package com.frontline.tickets.service;

import com.frontline.tickets.dto.TicketResponse;

/** A ticket and whether this request issued it (201) or found it from an earlier one (200). */
public record IssuedTicket(TicketResponse ticket, boolean newlyIssued) {
}
