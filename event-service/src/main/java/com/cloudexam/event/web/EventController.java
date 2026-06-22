package com.cloudexam.event.web;

import com.cloudexam.event.model.Event;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

import java.util.*;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final DynamoDbClient db;
    private final String table;

    public EventController(DynamoDbClient db, @Value("${aws.events-table}") String table) {
        this.db = db;
        this.table = table;
    }

    @PostMapping
    public Event create(@RequestBody Event e) {
        e.id = UUID.randomUUID().toString();
        e.availableSeats = e.capacity;
        db.putItem(PutItemRequest.builder().tableName(table).item(toItem(e)).build());
        return e;
    }

    @GetMapping("/{id}")
    public Event get(@PathVariable String id) {
        GetItemResponse r = db.getItem(GetItemRequest.builder()
                .tableName(table)
                .key(Map.of("id", AttributeValue.fromS(id)))
                .build());
        if (!r.hasItem() || r.item().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Evenement introuvable");
        }
        return fromItem(r.item());
    }

    @GetMapping
    public List<Event> list() {
        ScanResponse r = db.scan(ScanRequest.builder().tableName(table).build());
        List<Event> out = new ArrayList<>();
        for (var item : r.items()) out.add(fromItem(item));
        return out;
    }

    @PostMapping("/{id}/seats/reserve")
    public ResponseEntity<Event> reserve(@PathVariable String id, @RequestBody Map<String, Integer> body) {
        int qty = body.getOrDefault("quantity", 0);
        if (qty <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quantite invalide");
        }
        Event e = get(id);
        try {
            db.updateItem(UpdateItemRequest.builder()
                    .tableName(table)
                    .key(Map.of("id", AttributeValue.fromS(id)))
                    .updateExpression("SET availableSeats = availableSeats - :q")
                    .conditionExpression("availableSeats >= :q")
                    .expressionAttributeValues(Map.of(
                            ":q", AttributeValue.fromN(String.valueOf(qty))))
                    .build());
        } catch (ConditionalCheckFailedException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Plus assez de places disponibles");
        }
        e.availableSeats -= qty;
        return ResponseEntity.ok(e);
    }

    private Map<String, AttributeValue> toItem(Event e) {
        Map<String, AttributeValue> m = new HashMap<>();
        m.put("id", AttributeValue.fromS(e.id));
        m.put("name", AttributeValue.fromS(e.name));
        m.put("venue", AttributeValue.fromS(e.venue));
        m.put("date", AttributeValue.fromS(e.date));
        m.put("capacity", AttributeValue.fromN(String.valueOf(e.capacity)));
        m.put("availableSeats", AttributeValue.fromN(String.valueOf(e.availableSeats)));
        m.put("unitPrice", AttributeValue.fromN(String.valueOf(e.unitPrice)));
        return m;
    }

    private Event fromItem(Map<String, AttributeValue> m) {
        Event e = new Event();
        e.id = m.get("id").s();
        e.name = m.get("name").s();
        e.venue = m.get("venue").s();
        e.date = m.get("date").s();
        e.capacity = Integer.parseInt(m.get("capacity").n());
        e.availableSeats = Integer.parseInt(m.get("availableSeats").n());
        e.unitPrice = Double.parseDouble(m.get("unitPrice").n());
        return e;
    }
}
