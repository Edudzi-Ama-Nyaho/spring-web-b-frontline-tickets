package com.frontline.tickets;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

/** The live sales view (DESIGN.md D9): places left per ticket type, and sales per event. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class SalesApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void availabilityShowsPlacesLeftAfterTwoOfFiveIssued() throws Exception {
        issue(2, 3, 1);
        issue(2, 3, 2);

        mockMvc.perform(get("/api/events/2/ticket-types/3/availability"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(5))
                .andExpect(jsonPath("$.issued").value(2))
                .andExpect(jsonPath("$.placesLeft").value(3))
                .andExpect(jsonPath("$.soldOut").value(false));
    }

    @Test
    void availabilityShowsSoldOutWhenEveryPlaceIsIssued() throws Exception {
        for (int number = 1; number <= 5; number++) {
            issue(2, 3, number);
        }

        mockMvc.perform(get("/api/events/2/ticket-types/3/availability"))
                .andExpect(jsonPath("$.placesLeft").value(0))
                .andExpect(jsonPath("$.soldOut").value(true));
    }

    @Test
    void availabilityNeverGoesBelowZeroAfterACapacityCut() throws Exception {
        issue(2, 3, 1);
        issue(2, 3, 2);
        mockMvc.perform(put("/api/events/2/ticket-types/3")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Conference pass\",\"price\":300.00,\"capacity\":1}"));

        mockMvc.perform(get("/api/events/2/ticket-types/3/availability"))
                .andExpect(jsonPath("$.placesLeft").value(0))
                .andExpect(jsonPath("$.soldOut").value(true));
    }

    @Test
    void availabilityOfATicketTypeOfAnotherEventIsRefusedWith404() throws Exception {
        mockMvc.perform(get("/api/events/2/ticket-types/1/availability"))
                .andExpect(status().isNotFound());
    }

    @Test
    void availabilityOfAnUnknownTicketTypeIsRefusedWith404() throws Exception {
        mockMvc.perform(get("/api/events/1/ticket-types/99/availability"))
                .andExpect(status().isNotFound());
    }

    @Test
    void salesRevenueKeepsThePricePaidAfterAPriceEdit() throws Exception {
        issue(1, 2, 1);
        issue(1, 2, 2);
        mockMvc.perform(put("/api/events/1/ticket-types/2")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Early bird\",\"price\":120.00,\"capacity\":50}"));

        mockMvc.perform(get("/api/events/1/sales"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketTypes[1].revenue").value(200.00));
    }

    @Test
    void salesShowATicketTypeWithNoTicketsAsZero() throws Exception {
        mockMvc.perform(get("/api/events/1/sales"))
                .andExpect(jsonPath("$.ticketTypes[0].name").value("General admission"))
                .andExpect(jsonPath("$.ticketTypes[0].issued").value(0))
                .andExpect(jsonPath("$.ticketTypes[0].revenue").value(0.00));
    }

    @Test
    void salesShowASoldOutTicketTypeAsSoldOut() throws Exception {
        for (int number = 1; number <= 5; number++) {
            issue(2, 3, number);
        }

        mockMvc.perform(get("/api/events/2/sales"))
                .andExpect(jsonPath("$.ticketTypes[0].placesLeft").value(0))
                .andExpect(jsonPath("$.ticketTypes[0].soldOut").value(true));
    }

    @Test
    void salesStillCountTicketsOfADeletedTicketType() throws Exception {
        issue(1, 2, 1);
        mockMvc.perform(delete("/api/events/1/ticket-types/2"));

        mockMvc.perform(get("/api/events/1/sales"))
                .andExpect(jsonPath("$.ticketTypes[1].name").value("Early bird"))
                .andExpect(jsonPath("$.ticketTypes[1].issued").value(1))
                .andExpect(jsonPath("$.ticketTypes[1].capacity").isEmpty())
                .andExpect(jsonPath("$.ticketTypes[1].revenue").value(100.00));
    }

    @Test
    void salesTotalsAddUpEveryTicketTypeLine() throws Exception {
        issue(1, 1, 1);
        issue(1, 2, 2);

        mockMvc.perform(get("/api/events/1/sales"))
                .andExpect(jsonPath("$.totalIssued").value(2))
                .andExpect(jsonPath("$.totalRevenue").value(250.00));
    }

    @Test
    void salesOfAnUnknownEventAreRefusedWith404() throws Exception {
        mockMvc.perform(get("/api/events/99/sales"))
                .andExpect(status().isNotFound());
    }

    private void issue(long eventId, long ticketTypeId, int keyNumber) throws Exception {
        String key = "00000000-0000-0000-0000-" + "%012d".formatted(keyNumber);
        mockMvc.perform(post("/api/events/" + eventId + "/ticket-types/" + ticketTypeId
                        + "/tickets")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"buyerEmail\":\"buyer" + keyNumber + "@example.com\"}"))
                .andExpect(status().isCreated());
    }
}
