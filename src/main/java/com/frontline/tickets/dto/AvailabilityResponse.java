package com.frontline.tickets.dto;

/** How many places of one ticket type are left, for a client to show before buying. */
public record AvailabilityResponse(
        Long ticketTypeId,
        int capacity,
        int issued,
        int placesLeft,
        boolean soldOut) {
}
