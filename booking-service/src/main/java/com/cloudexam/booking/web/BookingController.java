package com.cloudexam.booking.web;

import com.cloudexam.booking.model.Booking;
import com.cloudexam.booking.model.BookingRequest;
import com.cloudexam.booking.model.Event;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

import java.util.*;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final RestClient http;
    private final DynamoDbClient db;
    private final String table;
    private final String eventUrl;
    private final String ticketUrl;

    public BookingController(RestClient http, DynamoDbClient db, @Value("${aws.bookings-table}") String table, @Value("${services.event-url}") String eventUrl, @Value("${services.ticket-url}") String ticketUrl) {
        this.http = http;
        this.db = db;
        this.table = table;
        this.eventUrl = eventUrl;
        this.ticketUrl = ticketUrl;
    }

    @PostMapping
    public Booking create(@RequestBody BookingRequest req) {
        if (req.quantity <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantite invalide");
        }

        Event ev;
        try {
            ev = http.get()
                    .uri(eventUrl + "/api/events/{id}", req.eventId)
                    .retrieve()
                    .onStatus(s -> s.value() == 404, (rq, rs) -> {
                        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Evenement inconnu");
                    })
                    .body(Event.class);
        } catch (ResourceAccessException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "event-service injoignable");
        }

        try {
            http.post()
                    .uri(eventUrl + "/api/events/{id}/seats/reserve", req.eventId)
                    .body(Map.of("quantity", req.quantity))
                    .retrieve()
                    .onStatus(s -> s.value() == 409, (rq, rs) -> {
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Plus assez de places disponibles");
                    })
                    .toBodilessEntity();
        } catch (ResourceAccessException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "event-service injoignable");
        }

        double amount = ev.unitPrice * req.quantity;
        String bookingId = UUID.randomUUID().toString();

        Map<String, Object> ticketReq = new HashMap<>();
        ticketReq.put("bookingId", bookingId);
        ticketReq.put("customerName", req.customerName);
        ticketReq.put("eventName", ev.name);
        ticketReq.put("venue", ev.venue);
        ticketReq.put("date", ev.date);
        ticketReq.put("quantity", req.quantity);
        ticketReq.put("amount", amount);

        Map<?, ?> ticket;
        try {
            ticket = http.post()
                    .uri(ticketUrl + "/api/tickets")
                    .body(ticketReq)
                    .retrieve()
                    .body(Map.class);
        } catch (ResourceAccessException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ticket-service injoignable");
        }

        String ticketKey = ticket != null ? String.valueOf(ticket.get("ticketKey")) : null;
        String downloadUrl = ticket != null ? String.valueOf(ticket.get("downloadUrl")) : null;

        Booking b = new Booking(bookingId, req.customerName, req.eventId, req.quantity, amount, ticketKey, downloadUrl);
        db.putItem(PutItemRequest.builder().tableName(table).item(toItem(b)).build());
        return b;
    }

    @GetMapping("/{id}")
    public Booking get(@PathVariable String id) {
        GetItemResponse r = db.getItem(GetItemRequest.builder()
                .tableName(table)
                .key(Map.of("id", AttributeValue.fromS(id)))
                .build());
        if (!r.hasItem() || r.item().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reservation introuvable");
        }
        return fromItem(r.item());
    }

    @GetMapping
    public List<Booking> byCustomer(@RequestParam String customer) {
        QueryResponse r = db.query(QueryRequest.builder()
                .tableName(table)
                .indexName("customer-index")
                .keyConditionExpression("customerName = :c")
                .expressionAttributeValues(Map.of(":c", AttributeValue.fromS(customer)))
                .build());
        List<Booking> out = new ArrayList<>();
        for (var item : r.items()) out.add(fromItem(item));
        return out;
    }

    private Map<String, AttributeValue> toItem(Booking b) {
        Map<String, AttributeValue> m = new HashMap<>();
        m.put("id", AttributeValue.fromS(b.id));
        m.put("customerName", AttributeValue.fromS(b.customerName));
        m.put("eventId", AttributeValue.fromS(b.eventId));
        m.put("quantity", AttributeValue.fromN(String.valueOf(b.quantity)));
        m.put("amount", AttributeValue.fromN(String.valueOf(b.amount)));
        if (b.ticketKey != null)   m.put("ticketKey", AttributeValue.fromS(b.ticketKey));
        if (b.downloadUrl != null) m.put("downloadUrl", AttributeValue.fromS(b.downloadUrl));
        return m;
    }

    private Booking fromItem(Map<String, AttributeValue> m) {
        Booking b = new Booking();
        b.id = m.get("id").s();
        b.customerName = m.get("customerName").s();
        b.eventId = m.get("eventId").s();
        b.quantity = Integer.parseInt(m.get("quantity").n());
        b.amount = Double.parseDouble(m.get("amount").n());
        b.ticketKey = m.containsKey("ticketKey") ? m.get("ticketKey").s() : null;
        b.downloadUrl = m.containsKey("downloadUrl") ? m.get("downloadUrl").s() : null;
        return b;
    }
}
