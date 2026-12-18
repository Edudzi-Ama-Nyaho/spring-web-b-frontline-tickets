package com.frontline.tickets.service;

import com.frontline.tickets.dto.AvailabilityResponse;
import com.frontline.tickets.dto.EventSalesResponse;
import com.frontline.tickets.dto.TicketTypeResponse;
import com.frontline.tickets.dto.TicketTypeSales;
import com.frontline.tickets.model.Ticket;
import com.frontline.tickets.repository.TicketRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** The live sales view (DESIGN.md D9): places left per ticket type, and sales per event. */
@Service
public class SalesService {

    private static final int MONEY_SCALE = 2;

    private final TicketRepository tickets;
    private final TicketTypeService ticketTypes;

    public SalesService(TicketRepository tickets, TicketTypeService ticketTypes) {
        this.tickets = tickets;
        this.ticketTypes = ticketTypes;
    }

    /** Places left for one ticket type; never below zero, even after a capacity cut. */
    public AvailabilityResponse getAvailability(Long eventId, Long ticketTypeId) {
        TicketTypeResponse ticketType = ticketTypes.get(eventId, ticketTypeId);
        int issued = ticketsOfType(tickets.findByEventId(eventId), ticketTypeId).size();
        int placesLeft = placesLeft(ticketType.capacity(), issued);
        return new AvailabilityResponse(
                ticketTypeId, ticketType.capacity(), issued, placesLeft, placesLeft == 0);
    }

    /** One line per ticket type on sale, then one per deleted ticket type that sold tickets. */
    public EventSalesResponse getEventSales(Long eventId) {
        List<TicketTypeResponse> onSale = ticketTypes.listForEvent(eventId);
        List<Ticket> eventTickets = tickets.findByEventId(eventId);

        List<TicketTypeSales> lines = new ArrayList<>(salesOfCurrentTypes(onSale, eventTickets));
        lines.addAll(salesOfDeletedTypes(eventTickets, onSale));

        return new EventSalesResponse(
                eventId, lines, eventTickets.size(), calculateTotalRevenue(eventTickets));
    }

    private List<TicketTypeSales> salesOfCurrentTypes(
            List<TicketTypeResponse> onSale, List<Ticket> eventTickets) {
        List<TicketTypeSales> lines = new ArrayList<>();
        for (TicketTypeResponse ticketType : onSale) {
            List<Ticket> sold = ticketsOfType(eventTickets, ticketType.id());
            int placesLeft = placesLeft(ticketType.capacity(), sold.size());
            lines.add(new TicketTypeSales(ticketType.id(), ticketType.name(),
                    ticketType.capacity(), sold.size(), placesLeft, placesLeft == 0,
                    calculateTotalRevenue(sold)));
        }
        return lines;
    }

    private List<TicketTypeSales> salesOfDeletedTypes(
            List<Ticket> eventTickets, List<TicketTypeResponse> onSale) {
        Set<Long> onSaleIds = onSale.stream()
                .map(TicketTypeResponse::id)
                .collect(Collectors.toSet());
        Map<Long, List<Ticket>> soldByDeletedType = new LinkedHashMap<>();
        for (Ticket ticket : eventTickets) {
            if (!onSaleIds.contains(ticket.ticketTypeId())) {
                soldByDeletedType
                        .computeIfAbsent(ticket.ticketTypeId(), id -> new ArrayList<>())
                        .add(ticket);
            }
        }

        List<TicketTypeSales> lines = new ArrayList<>();
        for (List<Ticket> sold : soldByDeletedType.values()) {
            Ticket first = sold.get(0);
            lines.add(new TicketTypeSales(first.ticketTypeId(), first.ticketTypeName(),
                    null, sold.size(), null, null, calculateTotalRevenue(sold)));
        }
        return lines;
    }

    private List<Ticket> ticketsOfType(List<Ticket> eventTickets, Long ticketTypeId) {
        return eventTickets.stream()
                .filter(ticket -> ticket.ticketTypeId().equals(ticketTypeId))
                .toList();
    }

    private int placesLeft(int capacity, int issued) {
        return Math.max(0, capacity - issued);
    }

    private BigDecimal calculateTotalRevenue(List<Ticket> sold) {
        BigDecimal total = BigDecimal.ZERO;
        for (Ticket ticket : sold) {
            total = total.add(ticket.price());
        }
        return total.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
