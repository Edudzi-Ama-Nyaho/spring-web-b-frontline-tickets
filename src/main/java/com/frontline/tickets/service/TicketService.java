package com.frontline.tickets.service;

import com.frontline.tickets.dto.TicketRequest;
import com.frontline.tickets.dto.TicketResponse;
import com.frontline.tickets.dto.TicketTypeResponse;
import com.frontline.tickets.exception.IdempotencyKeyReusedException;
import com.frontline.tickets.exception.InvalidParameterException;
import com.frontline.tickets.exception.NotFoundException;
import com.frontline.tickets.exception.SoldOutException;
import com.frontline.tickets.model.Ticket;
import com.frontline.tickets.repository.TicketRepository;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Issues tickets once per idempotency key and refuses when a ticket type is sold out. */
@Service
public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);

    /** The request header that carries the client's idempotency key (DESIGN.md D3). */
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    /** The query parameter that names the buyer in a ticket lookup. */
    public static final String BUYER_EMAIL_PARAMETER = "buyerEmail";

    private static final Pattern EMAIL_SHAPE = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private static final Pattern UUID_FORMAT = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private final TicketRepository tickets;
    private final TicketTypeService ticketTypes;
    private final Clock clock;

    public TicketService(TicketRepository tickets, TicketTypeService ticketTypes, Clock clock) {
        this.tickets = tickets;
        this.ticketTypes = ticketTypes;
        this.clock = clock;
    }

    /** Issues one ticket, or returns the ticket an earlier request with the same key got. */
    public IssuedTicket issue(TicketInput input) {
        UUID key = parseKey(input.idempotencyKey());
        AtomicBoolean newlyIssued = new AtomicBoolean(false);

        Ticket ticket = tickets.issueIfAbsent(key, () -> {
            Ticket issued = issueNewTicket(key, input);
            newlyIssued.set(true);
            return issued;
        });

        if (newlyIssued.get()) {
            log.info("Issued ticket {} for key {}", ticket.id(), key);
            return new IssuedTicket(toResponse(ticket), true);
        }
        if (!isSameRequest(ticket, input)) {
            log.info("Refused key {}: already used for a different request", key);
            throw new IdempotencyKeyReusedException(
                    "Idempotency-Key " + key + " was already used for a different request");
        }
        log.info("Returned ticket {} again for retried key {}", ticket.id(), key);
        return new IssuedTicket(toResponse(ticket), false);
    }

    /** Returns one ticket, even if its event or ticket type has since been deleted. */
    public TicketResponse getTicket(String ticketId) {
        if (!UUID_FORMAT.matcher(ticketId).matches()) {
            throw ticketNotFound(ticketId);
        }
        return tickets.findById(UUID.fromString(ticketId))
                .map(TicketService::toResponse)
                .orElseThrow(() -> ticketNotFound(ticketId));
    }

    /** Returns every ticket issued to this buyer, oldest first; an empty list if none. */
    public List<TicketResponse> getBuyerTickets(String buyerEmail) {
        String email = requireEmail(buyerEmail);
        return tickets.findByBuyerEmail(email).stream()
                .map(TicketService::toResponse)
                .toList();
    }

    private Ticket issueNewTicket(UUID key, TicketInput input) {
        TicketTypeResponse ticketType = placeOnSale(input.eventId(), input.ticketTypeId());
        Ticket ticket = new Ticket(
                UUID.randomUUID(),
                key,
                input.eventId(),
                input.ticketTypeId(),
                ticketType.name(),
                ticketType.price(),
                normaliseEmail(input.buyerEmail()),
                clock.instant());

        boolean placeTaken = tickets.takePlaceIfAvailable(
                soldCountKey(input.ticketTypeId()),
                () -> placeOnSale(input.eventId(), input.ticketTypeId()).capacity());
        if (!placeTaken) {
            log.info("Refused key {}: ticket type {} of event {} is sold out",
                    key, input.ticketTypeId(), input.eventId());
            throw new SoldOutException("Ticket type " + input.ticketTypeId()
                    + " for event " + input.eventId() + " is sold out");
        }
        return ticket;
    }

    private UUID parseKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new InvalidParameterException(IDEMPOTENCY_KEY_HEADER, "is required");
        }
        if (!UUID_FORMAT.matcher(idempotencyKey).matches()) {
            throw new InvalidParameterException(IDEMPOTENCY_KEY_HEADER, "must be a UUID");
        }
        return UUID.fromString(idempotencyKey);
    }

    private String requireEmail(String buyerEmail) {
        if (buyerEmail == null || buyerEmail.isBlank()) {
            throw new InvalidParameterException(BUYER_EMAIL_PARAMETER, "is required");
        }
        String email = normaliseEmail(buyerEmail);
        boolean tooLong = email.length() > TicketRequest.MAX_EMAIL_LENGTH;
        if (tooLong || !EMAIL_SHAPE.matcher(email).matches()) {
            throw new InvalidParameterException(BUYER_EMAIL_PARAMETER, "must be an email address");
        }
        return email;
    }

    private NotFoundException ticketNotFound(String ticketId) {
        return new NotFoundException("Ticket " + ticketId + " not found");
    }

    private String normaliseEmail(String buyerEmail) {
        return buyerEmail.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isSameRequest(Ticket stored, TicketInput input) {
        boolean sameEvent = stored.eventId().equals(input.eventId());
        boolean sameTicketType = stored.ticketTypeId().equals(input.ticketTypeId());
        boolean sameBuyer = stored.buyerEmail().equals(normaliseEmail(input.buyerEmail()));
        return sameEvent && sameTicketType && sameBuyer;
    }

    private Long soldCountKey(Long ticketTypeId) {
        return ticketTypeId;
    }

    private TicketTypeResponse placeOnSale(Long eventId, Long ticketTypeId) {
        return ticketTypes.get(eventId, ticketTypeId);
    }

    static TicketResponse toResponse(Ticket ticket) {
        return new TicketResponse(
                ticket.id(),
                ticket.eventId(),
                ticket.ticketTypeId(),
                ticket.ticketTypeName(),
                ticket.price(),
                ticket.buyerEmail(),
                ticket.issuedAt());
    }
}
