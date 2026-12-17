package com.frontline.tickets.exception;

/** Refuses a request whose idempotency key was already used for a different request (422). */
public class IdempotencyKeyReusedException extends RuntimeException {

    public IdempotencyKeyReusedException(String message) {
        super(message);
    }
}
