package com.frontline.tickets.repository;

import com.frontline.tickets.model.Ticket;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import org.springframework.stereotype.Repository;

/** Keeps issued tickets in memory and counts the places used per ticket type (DESIGN.md D6). */
@Repository
public class TicketRepository {

    private final Map<UUID, Ticket> ticketsByKey = new ConcurrentHashMap<>();
    private final Map<UUID, Ticket> ticketsById = new ConcurrentHashMap<>();
    private final Map<Long, Integer> issuedCounts = new ConcurrentHashMap<>();

    /**
     * Returns the ticket stored for this key; if there is none, runs the issuer and stores the
     * ticket it returns. Both happen as one step for that key.
     */
    public Ticket issueIfAbsent(UUID idempotencyKey, Supplier<Ticket> issuer) {
        throw new UnsupportedOperationException("Not built yet");
    }

    /**
     * Adds one to the places used if fewer than the capacity are used, reading the capacity in
     * the same step. Returns false, changing nothing, when no place is left.
     */
    public boolean takePlaceIfAvailable(Long countKey, IntSupplier capacity) {
        throw new UnsupportedOperationException("Not built yet");
    }

    public Optional<Ticket> findById(UUID id) {
        throw new UnsupportedOperationException("Not built yet");
    }

    public List<Ticket> findByBuyerEmail(String buyerEmail) {
        throw new UnsupportedOperationException("Not built yet");
    }
}
