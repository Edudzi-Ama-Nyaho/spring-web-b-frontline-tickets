package com.frontline.tickets;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.frontline.tickets.exception.IdempotencyKeyReusedException;
import com.frontline.tickets.exception.SoldOutException;
import com.frontline.tickets.service.IssuedTicket;
import com.frontline.tickets.service.TicketInput;
import com.frontline.tickets.service.TicketService;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

/**
 * Many requests released at the same instant (DESIGN.md D6): no duplicate, no oversell. A latch
 * starts every thread together; nothing waits on a sleep.
 */
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TicketConcurrencyTest {

    private static final int THREADS = 40;
    private static final int CONFERENCE_PASS_CAPACITY = 5;
    private static final String KEY = "00000000-0000-0000-0000-000000000001";
    private static final String TEST_EMAIL = "ama@example.com";

    @Autowired
    private TicketService tickets;

    @Test
    void simultaneousRequestsWithOneKeyIssueOneTicket() throws Exception {
        List<Future<IssuedTicket>> results = runTogether(THREADS,
                number -> () -> tickets.issue(new TicketInput(1L, 1L, KEY, TEST_EMAIL)));

        long distinctIds = resultsOf(results).stream().map(issued -> issued.ticket().id())
                .distinct().count();
        long newlyIssued = resultsOf(results).stream().filter(IssuedTicket::newlyIssued).count();
        assertAll(
                () -> assertEquals(1, distinctIds),
                () -> assertEquals(1, newlyIssued),
                () -> assertEquals(1, tickets.getBuyerTickets(TEST_EMAIL).size()));
    }

    @Test
    void simultaneousRequestsWithDifferentKeysIssueExactlyTheCapacity() throws Exception {
        List<Future<IssuedTicket>> results = runTogether(THREADS,
                number -> () -> tickets.issue(
                        new TicketInput(2L, 3L, keyNumber(number), TEST_EMAIL)));

        assertAll(
                () -> assertEquals(THREADS - CONFERENCE_PASS_CAPACITY,
                        countFailures(results, SoldOutException.class)),
                () -> assertEquals(CONFERENCE_PASS_CAPACITY,
                        tickets.getBuyerTickets(TEST_EMAIL).size()));
    }

    @Test
    void oneKeyOnTwoTicketTypesAtOnceIssuesOneTicketAndRefusesTheOther() throws Exception {
        List<Future<IssuedTicket>> results = runTogether(2,
                number -> () -> tickets.issue(new TicketInput(1L, number + 1L, KEY, TEST_EMAIL)));

        assertAll(
                () -> assertEquals(1, countFailures(results, IdempotencyKeyReusedException.class)),
                () -> assertEquals(1, tickets.getBuyerTickets(TEST_EMAIL).size()));
    }

    private static <T> List<Future<T>> runTogether(int threads, IntFunction<Callable<T>> task) {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int number = 0; number < threads; number++) {
                Callable<T> work = task.apply(number);
                futures.add(pool.submit(() -> {
                    start.await();
                    return work.call();
                }));
            }
            start.countDown();
        }
        return futures;
    }

    private static <T> List<T> resultsOf(List<Future<T>> futures)
            throws InterruptedException, ExecutionException {
        List<T> values = new ArrayList<>();
        for (Future<T> future : futures) {
            values.add(future.get());
        }
        return values;
    }

    private static long countFailures(List<? extends Future<?>> futures,
            Class<? extends Exception> expected) throws InterruptedException {
        long failures = 0;
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (ExecutionException failure) {
                if (!expected.isInstance(failure.getCause())) {
                    throw new AssertionError("Unexpected failure: " + failure.getCause(), failure);
                }
                failures++;
            }
        }
        return failures;
    }

    private static String keyNumber(int number) {
        return String.format("00000000-0000-0000-0000-%012d", number + 1);
    }
}
