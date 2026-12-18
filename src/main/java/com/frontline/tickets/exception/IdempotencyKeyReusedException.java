package com.frontline.tickets.exception;

import java.util.UUID;

/** Refuses a request whose idempotency key was already used for a different request (422). */
public class IdempotencyKeyReusedException extends RuntimeException {

    private final UUID idempotencyKey;

    public IdempotencyKeyReusedException(UUID idempotencyKey) {
        super("Idempotency-Key " + idempotencyKey + " was already used for a different request");
        this.idempotencyKey = idempotencyKey;
    }

    public UUID getIdempotencyKey() {
        return idempotencyKey;
    }
}
