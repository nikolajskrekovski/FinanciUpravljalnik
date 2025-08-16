package org.example.model;

public class Transaction {
    private int id;
    private String date;
    private String description;
    private double amount;
    private String type;

    public Transaction(int id, String date, String description, double amount, String type) {
        this.id = id;
        this.date = date;
        this.description = description;
        this.amount = amount;
        this.type = type;
    }

    public int getId() { return id; }
    public String getDate() { return date; }
    public String getDescription() { return description; }
    public double getAmount() { return amount; }
    public String getType() { return type; }
}
