package com.frontline.tickets.repository;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * The sold-count step on its own (DESIGN.md D6). The capacity is read through a supplier, so a
 * test can change it at the exact moment it is read, with no threads and no timing.
 */
class TicketRepositoryTest {

    private static final Long COUNT_KEY = 3L;

    private final TicketRepository tickets = new TicketRepository();

    @Test
    void capacityCutDuringTheCapacityReadLetsAtMostOneTicketPast() {
        AtomicInteger capacity = new AtomicInteger(5);
        for (int place = 1; place <= 4; place++) {
            tickets.takePlaceIfAvailable(COUNT_KEY, capacity::get);
        }

        boolean racingRequest = tickets.takePlaceIfAvailable(COUNT_KEY, () -> {
            int read = capacity.get();
            capacity.set(4);
            return read;
        });
        boolean nextRequest = tickets.takePlaceIfAvailable(COUNT_KEY, capacity::get);

        assertAll(
                () -> assertTrue(racingRequest, "the request that read 5 takes the fifth place"),
                () -> assertFalse(nextRequest, "every request after the cut to 4 is refused"));
    }
}
