package com.frontline.tickets.exception;

/** Refuses a ticket because its ticket type has no place left (409). */
public class SoldOutException extends RuntimeException {

    private final Long eventId;
    private final Long ticketTypeId;

    public SoldOutException(Long eventId, Long ticketTypeId) {
        super("Ticket type " + ticketTypeId + " for event " + eventId + " is sold out");
        this.eventId = eventId;
        this.ticketTypeId = ticketTypeId;
    }

    public Long getEventId() {
        return eventId;
    }

    public Long getTicketTypeId() {
        return ticketTypeId;
    }
}
