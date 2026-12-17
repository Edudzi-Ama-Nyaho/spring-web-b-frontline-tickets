package com.frontline.tickets.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** What a buyer sends to claim one ticket. */
public record TicketRequest(
        @NotBlank @Email @Size(max = TicketRequest.MAX_EMAIL_LENGTH) String buyerEmail) {

    /** The longest email address the standard allows. */
    public static final int MAX_EMAIL_LENGTH = 254;

    /** Trims the email before validation runs, so surrounding spaces don't make it invalid. */
    public TicketRequest {
        if (buyerEmail != null) {
            buyerEmail = buyerEmail.trim();
        }
    }
}
