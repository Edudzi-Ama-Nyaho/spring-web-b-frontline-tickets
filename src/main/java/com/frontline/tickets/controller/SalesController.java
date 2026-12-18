package com.frontline.tickets.controller;

import com.frontline.tickets.dto.AvailabilityResponse;
import com.frontline.tickets.dto.EventSalesResponse;
import com.frontline.tickets.service.SalesService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The HTTP side of the live sales view: places left, and an event's sales. */
@RestController
public class SalesController {

    private final SalesService sales;

    public SalesController(SalesService sales) {
        this.sales = sales;
    }

    @GetMapping("/api/events/{eventId}/ticket-types/{ticketTypeId}/availability")
    public AvailabilityResponse getAvailability(
            @PathVariable Long eventId, @PathVariable Long ticketTypeId) {
        return sales.getAvailability(eventId, ticketTypeId);
    }

    @GetMapping("/api/events/{eventId}/sales")
    public EventSalesResponse getEventSales(@PathVariable Long eventId) {
        return sales.getEventSales(eventId);
    }
}
