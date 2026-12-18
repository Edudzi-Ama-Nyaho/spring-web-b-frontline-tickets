package com.frontline.tickets.controller;

import com.frontline.tickets.dto.AvailabilityResponse;
import com.frontline.tickets.dto.EventSalesResponse;
import com.frontline.tickets.service.SalesService;
import com.frontline.tickets.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** The HTTP side of the live sales view: places left, and an event's sales. */
@RestController
@Tag(name = "Sales", description = "The live sales view (DESIGN.md D9)")
public class SalesController {

    private final SalesService sales;

    public SalesController(SalesService sales) {
        this.sales = sales;
    }

    @GetMapping("/api/events/{eventId}/ticket-types/{ticketTypeId}/availability")
    @Operation(summary = "Places left for one ticket type",
            description = "A snapshot to show before buying; claiming a ticket can still "
                    + "answer 409 if the last place goes in the meantime.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Capacity, issued, places left",
                content = @Content(schema = @Schema(implementation = AvailabilityResponse.class))),
        @ApiResponse(responseCode = "404",
                description = "Unknown event or ticket type, or a ticket type of another event",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public AvailabilityResponse getAvailability(
            @PathVariable Long eventId, @PathVariable Long ticketTypeId) {
        return sales.getAvailability(eventId, ticketTypeId);
    }

    @GetMapping("/api/events/{eventId}/sales")
    @Operation(summary = "An event's sales and revenue per ticket type",
            description = "Revenue uses the price each ticket was sold at. Ticket types deleted "
                    + "after selling still appear, with capacity, placesLeft and soldOut null.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "One line per ticket type, and totals",
                content = @Content(schema = @Schema(implementation = EventSalesResponse.class))),
        @ApiResponse(responseCode = "404", description = "Unknown event",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public EventSalesResponse getEventSales(@PathVariable Long eventId) {
        return sales.getEventSales(eventId);
    }
}
