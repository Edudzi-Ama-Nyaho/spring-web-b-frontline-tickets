package com.frontline.tickets.controller;

import com.frontline.tickets.dto.TicketRequest;
import com.frontline.tickets.dto.TicketResponse;
import com.frontline.tickets.service.TicketService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The HTTP side of tickets: claim one, read one, list a buyer's. */
@RestController
public class TicketController {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final TicketService tickets;

    public TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @PostMapping("/api/events/{eventId}/ticket-types/{ticketTypeId}/tickets")
    public ResponseEntity<TicketResponse> issue(
            @PathVariable Long eventId,
            @PathVariable Long ticketTypeId,
            @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
            @Valid @RequestBody TicketRequest request) {
        throw new UnsupportedOperationException("Not built yet");
    }

    @GetMapping("/api/tickets/{ticketId}")
    public TicketResponse getTicket(@PathVariable String ticketId) {
        throw new UnsupportedOperationException("Not built yet");
    }

    @GetMapping("/api/tickets")
    public List<TicketResponse> getBuyerTickets(
            @RequestParam(required = false) String buyerEmail) {
        throw new UnsupportedOperationException("Not built yet");
    }
}
