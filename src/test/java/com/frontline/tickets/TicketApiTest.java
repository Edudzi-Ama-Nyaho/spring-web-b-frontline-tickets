package com.frontline.tickets;

import static org.hamcrest.Matchers.endsWith;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** The HTTP contract for issuing and reading tickets (DESIGN.md sections 3, 4 and 7). */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TicketApiTest {

    private static final String ISSUED_AT = "2026-12-17T20:00:00Z";
    private static final String KEY = "00000000-0000-0000-0000-000000000001";
    private static final String OTHER_KEY = "00000000-0000-0000-0000-000000000002";
    private static final String TEST_EMAIL = "ama@example.com";
    private static final String OTHER_EMAIL = "kofi@example.com";

    @Autowired
    private MockMvc mockMvc;

    /** Replaces the system clock so every ticket is stamped with the same, readable time. */
    @TestConfiguration
    static class FixedClock {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse(ISSUED_AT), ZoneOffset.UTC);
        }
    }

    @Test
    void firstRequestIssuesATicketWith201AndLocation() throws Exception {
        MvcResult result = issue(1, 2, KEY, TEST_EMAIL)
                .andExpect(status().isCreated())
                .andReturn();

        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        assertTrue(result.getResponse().getHeader("Location").endsWith("/api/tickets/" + id));
    }

    @Test
    void ticketCopiesTheTicketTypeAndStampsTheTime() throws Exception {
        issue(1, 2, KEY, TEST_EMAIL)
                .andExpect(jsonPath("$.eventId").value(1))
                .andExpect(jsonPath("$.ticketTypeId").value(2))
                .andExpect(jsonPath("$.ticketTypeName").value("Early bird"))
                .andExpect(jsonPath("$.price").value(100.0))
                .andExpect(jsonPath("$.buyerEmail").value(TEST_EMAIL))
                .andExpect(jsonPath("$.issuedAt").value(ISSUED_AT))
                .andExpect(jsonPath("$.idempotencyKey").doesNotExist());
    }

    @Test
    void retryWithTheSameKeyReturns200AndTheSameTicket() throws Exception {
        String firstId = idOfIssued(1, 2, KEY, TEST_EMAIL);

        issue(1, 2, KEY, TEST_EMAIL)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId))
                .andExpect(header().string("Location", endsWith("/api/tickets/" + firstId)));
    }

    @Test
    void retryDoesNotIssueASecondTicket() throws Exception {
        issue(1, 2, KEY, TEST_EMAIL);
        issue(1, 2, KEY, TEST_EMAIL);

        mockMvc.perform(get("/api/tickets").param("buyerEmail", TEST_EMAIL))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void retryWithTheEmailInOtherCapitalsAndSpacesIsTheSameRequest() throws Exception {
        String firstId = idOfIssued(1, 2, KEY, TEST_EMAIL);

        issue(1, 2, KEY, "  Ama@Example.COM ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId));
    }

    @Test
    void sameKeyWithAnotherEmailIsRefusedWith422() throws Exception {
        issue(1, 2, KEY, TEST_EMAIL);

        issue(1, 2, KEY, OTHER_EMAIL)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(
                        "Idempotency-Key " + KEY + " was already used for a different request"));
    }

    @Test
    void sameKeyOnAnotherTicketTypeIsRefusedWith422() throws Exception {
        issue(1, 2, KEY, TEST_EMAIL);

        issue(1, 1, KEY, TEST_EMAIL).andExpect(status().isUnprocessableContent());
    }

    @Test
    void refusedReuseOfAKeyIssuesNothing() throws Exception {
        issue(1, 2, KEY, TEST_EMAIL);
        issue(1, 2, KEY, OTHER_EMAIL);

        mockMvc.perform(get("/api/tickets").param("buyerEmail", OTHER_EMAIL))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void missingKeyIsRefusedWith400NamingTheHeader() throws Exception {
        mockMvc.perform(post("/api/events/1/ticket-types/2/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(buyerBody(TEST_EMAIL)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").value("is required"));
    }

    @Test
    void keyThatIsNotAUuidIsRefusedWith400() throws Exception {
        issue(1, 2, "1-1-1-1-1", TEST_EMAIL)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['Idempotency-Key']").value("must be a UUID"));
    }

    @Test
    void invalidEmailIsRefusedWith400NamingTheField() throws Exception {
        issue(1, 2, KEY, "not-an-email")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.buyerEmail").exists());
    }

    @Test
    void blankEmailIsRefusedWith400NamingTheField() throws Exception {
        issue(1, 2, KEY, "   ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.buyerEmail").exists());
    }

    @Test
    void emailLongerThan254CharactersIsRefusedWith400() throws Exception {
        String tooLong = "a".repeat(243) + "@example.com";

        issue(1, 2, KEY, tooLong)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.buyerEmail").exists());
    }

    @Test
    void unknownEventIsRefusedWith404() throws Exception {
        issue(99, 2, KEY, TEST_EMAIL)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Event 99 not found"));
    }

    @Test
    void ticketTypeOfAnotherEventIsRefusedWith404() throws Exception {
        issue(2, 1, KEY, TEST_EMAIL)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Ticket type 1 not found for event 2"));
    }

    @Test
    void soldOutTicketTypeIsRefusedWith409() throws Exception {
        issueFiveConferencePasses();

        issue(2, 3, keyNumber(6), TEST_EMAIL)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Ticket type 3 for event 2 is sold out"));
    }

    @Test
    void soldOutRefusalIssuesNothing() throws Exception {
        issueFiveConferencePasses();
        issue(2, 3, keyNumber(6), TEST_EMAIL);

        mockMvc.perform(get("/api/tickets").param("buyerEmail", TEST_EMAIL))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void capacityCutBelowTheIssuedCountRefusesNewTickets() throws Exception {
        issue(2, 3, keyNumber(1), TEST_EMAIL);
        issue(2, 3, keyNumber(2), TEST_EMAIL);
        issue(2, 3, keyNumber(3), TEST_EMAIL);
        mockMvc.perform(put("/api/events/2/ticket-types/3")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Conference pass\",\"price\":300.00,\"capacity\":2}"));

        issue(2, 3, keyNumber(4), TEST_EMAIL).andExpect(status().isConflict());
    }

    @Test
    void capacityCutKeepsTheTicketsAlreadyIssued() throws Exception {
        issue(2, 3, keyNumber(1), TEST_EMAIL);
        issue(2, 3, keyNumber(2), TEST_EMAIL);
        issue(2, 3, keyNumber(3), TEST_EMAIL);
        mockMvc.perform(put("/api/events/2/ticket-types/3")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Conference pass\",\"price\":300.00,\"capacity\":2}"));

        mockMvc.perform(get("/api/tickets").param("buyerEmail", TEST_EMAIL))
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void retryAfterTheEventIsDeletedReturnsTheStoredTicket() throws Exception {
        String firstId = idOfIssued(1, 2, KEY, TEST_EMAIL);
        mockMvc.perform(delete("/api/events/1"));

        issue(1, 2, KEY, TEST_EMAIL)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId));
    }

    @Test
    void ticketCanBeReadByIdAfterItsEventIsDeleted() throws Exception {
        String id = idOfIssued(1, 2, KEY, TEST_EMAIL);
        mockMvc.perform(delete("/api/events/1"));

        mockMvc.perform(get("/api/tickets/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketTypeName").value("Early bird"));
    }

    @Test
    void unknownTicketIdIsRefusedWith404() throws Exception {
        mockMvc.perform(get("/api/tickets/" + KEY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Ticket " + KEY + " not found"));
    }

    @Test
    void ticketIdThatIsNotAUuidIsRefusedWith404() throws Exception {
        mockMvc.perform(get("/api/tickets/abc")).andExpect(status().isNotFound());
    }

    @Test
    void buyerLookupReturnsEveryTicketOfThatBuyer() throws Exception {
        issue(1, 2, KEY, TEST_EMAIL);
        issue(1, 1, OTHER_KEY, TEST_EMAIL.toUpperCase(Locale.ROOT));

        mockMvc.perform(get("/api/tickets").param("buyerEmail", " Ama@Example.com "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void buyerLookupWithNoTicketsReturnsAnEmptyList() throws Exception {
        mockMvc.perform(get("/api/tickets").param("buyerEmail", TEST_EMAIL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void buyerLookupWithoutAnEmailIsRefusedWith400() throws Exception {
        mockMvc.perform(get("/api/tickets"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.buyerEmail").value("is required"));
    }

    @Test
    void buyerLookupWithAnInvalidEmailIsRefusedWith400() throws Exception {
        mockMvc.perform(get("/api/tickets").param("buyerEmail", "not-an-email"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.buyerEmail").value("must be an email address"));
    }

    private ResultActions issue(long eventId, long ticketTypeId, String key, String email)
            throws Exception {
        return mockMvc.perform(post("/api/events/" + eventId + "/ticket-types/" + ticketTypeId
                + "/tickets")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(buyerBody(email)));
    }

    private String idOfIssued(long eventId, long ticketTypeId, String key, String email)
            throws Exception {
        String body = issue(eventId, ticketTypeId, key, email)
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private void issueFiveConferencePasses() throws Exception {
        for (int number = 1; number <= 5; number++) {
            issue(2, 3, keyNumber(number), "buyer" + number + "@example.com")
                    .andExpect(status().isCreated());
        }
    }

    private static String keyNumber(int number) {
        return String.format("00000000-0000-0000-0000-%012d", number);
    }

    private static String buyerBody(String email) {
        return "{\"buyerEmail\":\"" + email + "\"}";
    }
}
