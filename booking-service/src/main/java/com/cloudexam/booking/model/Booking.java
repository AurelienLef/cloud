package com.cloudexam.booking.model;

public class Booking {
    public String id;
    public String customerName;
    public String eventId;
    public int quantity;
    public double amount;
    public String ticketKey;
    public String downloadUrl;

    public Booking() {}

    public Booking(String id, String customerName, String eventId, int quantity, double amount, String ticketKey, String downloadUrl) {
        this.id = id;
        this.customerName = customerName;
        this.eventId = eventId;
        this.quantity = quantity;
        this.amount = amount;
        this.ticketKey = ticketKey;
        this.downloadUrl = downloadUrl;
    }
}
