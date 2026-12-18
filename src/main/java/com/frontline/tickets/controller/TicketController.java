package com.frontline.tickets.controller;

import com.frontline.tickets.dto.TicketRequest;
import com.frontline.tickets.dto.TicketResponse;
import com.frontline.tickets.service.IssuedTicket;
import com.frontline.tickets.service.TicketInput;
import com.frontline.tickets.service.TicketService;
import com.frontline.tickets.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** The HTTP side of tickets: claim one, read one, list a buyer's. */
@RestController
@Tag(name = "Tickets", description = "Claim a ticket safely under retries, and read tickets")
public class TicketController {

    private final TicketService tickets;

    public TicketController(TicketService tickets) {
        this.tickets = tickets;
    }

    @PostMapping("/api/events/{eventId}/ticket-types/{ticketTypeId}/tickets")
    @Operation(summary = "Claim one ticket of a ticket type",
            description = "Issues at most one ticket per Idempotency-Key. Sending the same "
                    + "request again with the same key returns the ticket already issued (200), "
                    + "never a second one (DESIGN.md D3 to D5).")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Ticket issued",
                headers = @Header(name = "Location", description = "/api/tickets/{ticketId}"),
                content = @Content(schema = @Schema(implementation = TicketResponse.class))),
        @ApiResponse(responseCode = "200", description = "Retry: the ticket already issued",
                headers = @Header(name = "Location", description = "/api/tickets/{ticketId}"),
                content = @Content(schema = @Schema(implementation = TicketResponse.class))),
        @ApiResponse(responseCode = "400",
                description = "Idempotency-Key missing or not a UUID, or an invalid body",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404",
                description = "Unknown event or ticket type, or a ticket type of another event",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "409", description = "The ticket type is sold out",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "422",
                description = "The Idempotency-Key was already used for a different request",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<TicketResponse> issue(
            @PathVariable Long eventId,
            @PathVariable Long ticketTypeId,
            @Parameter(required = true, schema = @Schema(format = "uuid"),
                    description = "Made by the client once per purchase; sent again on retries")
            @RequestHeader(name = TicketService.IDEMPOTENCY_KEY_HEADER, required = false)
            String idempotencyKey,
            @Valid @RequestBody TicketRequest request) {
        TicketInput input = new TicketInput(eventId, ticketTypeId, idempotencyKey,
                request.buyerEmail());
        IssuedTicket issued = tickets.issue(input);
        URI location = ticketLocation(issued.ticket());

        if (issued.newlyIssued()) {
            return ResponseEntity.created(location).body(issued.ticket());
        }
        return ResponseEntity.ok().location(location).body(issued.ticket());
    }

    @GetMapping("/api/tickets/{ticketId}")
    @Operation(summary = "Read one ticket",
            description = "Works even after the ticket's event or ticket type is deleted.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The ticket",
                content = @Content(schema = @Schema(implementation = TicketResponse.class))),
        @ApiResponse(responseCode = "404", description = "No ticket with this ID",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public TicketResponse getTicket(@PathVariable String ticketId) {
        return tickets.getTicket(ticketId);
    }

    @GetMapping("/api/tickets")
    @Operation(summary = "Internal: list a buyer's tickets, oldest first",
            description = "For the support team handling disputes. There is no authentication, "
                    + "so this endpoint must not be reachable from the public website "
                    + "(DESIGN.md section 9). The email is compared trimmed and ignoring case.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "The buyer's tickets; empty if none",
                content = @Content(array = @ArraySchema(
                        schema = @Schema(implementation = TicketResponse.class)))),
        @ApiResponse(responseCode = "400", description = "buyerEmail missing or not an email",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<TicketResponse> getBuyerTickets(
            @Parameter(required = true, description = "The buyer's email address")
            @RequestParam(name = TicketService.BUYER_EMAIL_PARAMETER, required = false)
            String buyerEmail) {
        return tickets.getBuyerTickets(buyerEmail);
    }

    private URI ticketLocation(TicketResponse ticket) {
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/tickets/{ticketId}")
                .buildAndExpand(ticket.id())
                .toUri();
    }
}
