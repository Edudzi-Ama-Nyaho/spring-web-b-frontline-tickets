package com.frontline.tickets.exception;

/** Refuses a ticket because its ticket type has no place left (409). */
public class SoldOutException extends RuntimeException {

    public SoldOutException(String message) {
        super(message);
    }
}
