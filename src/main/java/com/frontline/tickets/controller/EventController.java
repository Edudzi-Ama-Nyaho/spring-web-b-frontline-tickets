package com.frontline.tickets.controller;

import com.frontline.tickets.dto.EventRequest;
import com.frontline.tickets.dto.EventResponse;
import com.frontline.tickets.service.EventService;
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
@RequestMapping("/api/events")
@Tag(name = "Events", description = "Create, read, update and delete events")
public class EventController {

    private final EventService service;

    public EventController(EventService service) { this.service = service; }

    @GetMapping
    @Operation(summary = "List all events")
    @ApiResponses({
        @ApiResponse(responseCode = "200",
                description = "Every event",
                content = @Content(array = @ArraySchema(
                        schema = @Schema(implementation = EventResponse.class))))
    })
    public List<EventResponse> list() { return service.list(); }

    @GetMapping("/{id}")
    @Operation(summary = "Read one event")
    @ApiResponses({
        @ApiResponse(responseCode = "200",
                description = "The event",
                content = @Content(schema = @Schema(implementation = EventResponse.class))),
        @ApiResponse(responseCode = "404",
                description = "No event with this ID",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public EventResponse get(@PathVariable Long id) { return service.get(id); }

    @PostMapping
    @Operation(summary = "Create an event")
    @ApiResponses({
        @ApiResponse(responseCode = "201",
                description = "Event created",
                headers = @Header(name = "Location", description = "the new resource"),
                content = @Content(schema = @Schema(implementation = EventResponse.class))),
        @ApiResponse(responseCode = "400",
                description = "Invalid body, with field-level detail",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<EventResponse> create(@Valid @RequestBody EventRequest request) {
        EventResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace an event")
    @ApiResponses({
        @ApiResponse(responseCode = "200",
                description = "The updated event",
                content = @Content(schema = @Schema(implementation = EventResponse.class))),
        @ApiResponse(responseCode = "400",
                description = "Invalid body, with field-level detail",
                content = @Content(schema = @Schema(implementation = ApiError.class))),
        @ApiResponse(responseCode = "404",
                description = "No event with this ID",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public EventResponse update(@PathVariable Long id, @Valid @RequestBody EventRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete an event")
    @ApiResponses({
        @ApiResponse(responseCode = "204",
                description = "Event deleted"),
        @ApiResponse(responseCode = "404",
                description = "No event with this ID",
                content = @Content(schema = @Schema(implementation = ApiError.class)))
    })
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
