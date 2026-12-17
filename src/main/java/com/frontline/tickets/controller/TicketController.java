package com.frontline.tickets.controller;

import com.frontline.tickets.dto.TicketRequest;
import com.frontline.tickets.dto.TicketResponse;
import com.frontline.tickets.service.IssuedTicket;
import com.frontline.tickets.service.TicketInput;
import com.frontline.tickets.service.TicketService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** The HTTP side of tickets: claim one, read one, list a buyer's. */
@RestController
public class TicketController {

    private final TicketService tickets;

    public TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @PostMapping("/api/events/{eventId}/ticket-types/{ticketTypeId}/tickets")
    public ResponseEntity<TicketResponse> issue(
            @PathVariable Long eventId,
            @PathVariable Long ticketTypeId,
            @RequestHeader(name = TicketService.IDEMPOTENCY_KEY_HEADER, required = false)
            String idempotencyKey,
            @Valid @RequestBody TicketRequest request) {
        TicketInput input = new TicketInput(eventId, ticketTypeId, idempotencyKey,
                request.buyerEmail());
        IssuedTicket issued = tickets.issue(input);
        URI location = ticketLocation(issued.ticket());

        if (issued.newlyIssued()) {
            return ResponseEntity.created(location).body(issued.ticket());
        }
        return ResponseEntity.ok().location(location).body(issued.ticket());
    }

    @GetMapping("/api/tickets/{ticketId}")
    public TicketResponse getTicket(@PathVariable String ticketId) {
        return tickets.getTicket(ticketId);
    }

    @GetMapping("/api/tickets")
    public List<TicketResponse> getBuyerTickets(
            @RequestParam(name = TicketService.BUYER_EMAIL_PARAMETER, required = false)
            String buyerEmail) {
        return tickets.getBuyerTickets(buyerEmail);
    }

    private URI ticketLocation(TicketResponse ticket) {
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/tickets/{ticketId}")
                .buildAndExpand(ticket.id())
                .toUri();
    }
}
