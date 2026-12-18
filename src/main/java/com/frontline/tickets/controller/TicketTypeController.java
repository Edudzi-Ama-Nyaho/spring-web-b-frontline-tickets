package com.frontline.tickets.controller;

import com.frontline.tickets.dto.TicketTypeRequest;
import com.frontline.tickets.dto.TicketTypeResponse;
import com.frontline.tickets.service.TicketTypeService;
import com.frontline.tickets.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/events/{eventId}/ticket-types")
@Tag(name = "Ticket types", description = "The ticket types on sale for an event")
public class TicketTypeController {

    private final TicketTypeService service;

    public TicketTypeController(TicketTypeService service) { this.service = service; }

    @GetMapping
    @Operation(summary = "List an event's ticket types")
    @ApiResponses({
        @ApiResponse(responseCode = "200",
                description = "The event's ticket types",
                content = @Content(array = @ArraySchema(
                        schema = @Schema(implementation = TicketTypeResponse.class)))),
        @ApiResponse(responseCode = "404",
                description = "No event with this ID",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public List<TicketTypeResponse> list(@PathVariable Long eventId) { return service.listForEvent(eventId); }

    @GetMapping("/{id}")
    @Operation(summary = "Read one ticket type")
    @ApiResponses({
        @ApiResponse(responseCode = "200",
                description = "The ticket type",
                content = @Content(schema = @Schema(implementation = TicketTypeResponse.class))),
        @ApiResponse(responseCode = "404",
                description = "Unknown event or ticket type, or a ticket type of another event",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public TicketTypeResponse get(@PathVariable Long eventId, @PathVariable Long id) { return service.get(eventId, id); }

    @PostMapping
    @Operation(summary = "Add a ticket type to an event")
    @ApiResponses({
        @ApiResponse(responseCode = "201",
                description = "Ticket type created",
                headers = @Header(name = "Location", description = "the new resource"),
                content = @Content(schema = @Schema(implementation = TicketTypeResponse.class))),
        @ApiResponse(responseCode = "400",
                description = "Invalid body, with field-level detail",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404",
                description = "No event with this ID",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<TicketTypeResponse> create(@PathVariable Long eventId,
                                                     @Valid @RequestBody TicketTypeRequest request) {
        TicketTypeResponse created = service.create(eventId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace a ticket type")
    @ApiResponses({
        @ApiResponse(responseCode = "200",
                description = "The updated ticket type",
                content = @Content(schema = @Schema(implementation = TicketTypeResponse.class))),
        @ApiResponse(responseCode = "400",
                description = "Invalid body, with field-level detail",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404",
                description = "Unknown event or ticket type, or a ticket type of another event",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public TicketTypeResponse update(@PathVariable Long eventId, @PathVariable Long id,
                                     @Valid @RequestBody TicketTypeRequest request) {
        return service.update(eventId, id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a ticket type")
    @ApiResponses({
        @ApiResponse(responseCode = "204",
                description = "Ticket type deleted"),
        @ApiResponse(responseCode = "404",
                description = "Unknown event or ticket type, or a ticket type of another event",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<Void> delete(@PathVariable Long eventId, @PathVariable Long id) {
        service.delete(eventId, id);
        return ResponseEntity.noContent().build();
    }
}
