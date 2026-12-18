package com.frontline.tickets.repository;

import com.frontline.tickets.model.Ticket;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import org.springframework.stereotype.Repository;

/** Keeps issued tickets in memory and counts the places used per ticket type (DESIGN.md D6). */
@Repository
public class TicketRepository {

    private final Map<UUID, Ticket> ticketsByKey = new ConcurrentHashMap<>();
    private final Map<UUID, Ticket> ticketsById = new ConcurrentHashMap<>();
    private final Map<Long, Integer> ticketCounts = new ConcurrentHashMap<>();

    /**
     * Returns the ticket stored for this key; if there is none, runs the issuer and stores the
     * ticket it returns. Both happen as one step for that key.
     */
    public Ticket issueIfAbsent(UUID idempotencyKey, Supplier<Ticket> issuer) {
        return ticketsByKey.computeIfAbsent(idempotencyKey, key -> issueAndIndex(issuer));
    }

    private Ticket issueAndIndex(Supplier<Ticket> issuer) {
        Ticket ticket = issuer.get();
        ticketsById.put(ticket.id(), ticket);
        return ticket;
    }

    /**
     * Adds one to the places used if fewer than the capacity are used, reading the capacity in
     * the same step. Returns false, changing nothing, when no place is left.
     */
    public boolean takePlaceIfAvailable(Long countKey, IntSupplier capacity) {
        AtomicBoolean placeTaken = new AtomicBoolean(false);
        ticketCounts.compute(countKey, (key, issued) -> {
            int used = (issued == null) ? 0 : issued;
            if (used < capacity.getAsInt()) {
                placeTaken.set(true);
                return used + 1;
            }
            return issued;
        });
        return placeTaken.get();
    }

    public Optional<Ticket> findById(UUID id) {
        return Optional.ofNullable(ticketsById.get(id));
    }

    public List<Ticket> findByBuyerEmail(String buyerEmail) {
        return ticketsById.values().stream()
                .filter(ticket -> ticket.buyerEmail().equals(buyerEmail))
                .sorted(Comparator.comparing(Ticket::issuedAt))
                .toList();
    }

    public List<Ticket> findByEventId(Long eventId) {
        return ticketsById.values().stream()
                .filter(ticket -> ticket.eventId().equals(eventId))
                .sorted(Comparator.comparing(Ticket::issuedAt))
                .toList();
    }
}
