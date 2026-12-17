package com.frontline.tickets.service;

import com.frontline.tickets.dto.TicketResponse;
import com.frontline.tickets.dto.TicketTypeResponse;
import com.frontline.tickets.model.Ticket;
import com.frontline.tickets.repository.TicketRepository;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Issues tickets once per idempotency key and refuses when a ticket type is sold out. */
@Service
public class TicketService {

    private final TicketRepository tickets;
    private final TicketTypeService ticketTypes;
    private final Clock clock;

    public TicketService(TicketRepository tickets, TicketTypeService ticketTypes, Clock clock) {
        this.tickets = tickets;
        this.ticketTypes = ticketTypes;
        this.clock = clock;
    }

    public IssuedTicket issue(TicketInput input) {
        throw new UnsupportedOperationException("Not built yet");
    }

    public TicketResponse getTicket(String ticketId) {
        throw new UnsupportedOperationException("Not built yet");
    }

    public List<TicketResponse> getBuyerTickets(String buyerEmail) {
        throw new UnsupportedOperationException("Not built yet");
    }

    private UUID parseKey(String idempotencyKey) {
        throw new UnsupportedOperationException("Not built yet");
    }

    private String normaliseEmail(String buyerEmail) {
        throw new UnsupportedOperationException("Not built yet");
    }

    private boolean isSameRequest(Ticket stored, TicketInput input) {
        throw new UnsupportedOperationException("Not built yet");
    }

    private Long soldCountKey(Long ticketTypeId) {
        throw new UnsupportedOperationException("Not built yet");
    }

    private TicketTypeResponse placeOnSale(Long eventId, Long ticketTypeId) {
        throw new UnsupportedOperationException("Not built yet");
    }

    static TicketResponse toResponse(Ticket ticket) {
        throw new UnsupportedOperationException("Not built yet");
    }
}
