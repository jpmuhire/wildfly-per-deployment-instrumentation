package com.example.app1;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * JPA entity stored in WildFly's built-in H2 database (ExampleDS).
 * WildFly's OTel subsystem auto-instruments Hibernate, so every
 * INSERT / SELECT generates a db.statement span under service.name=app1.
 */
@Entity
@Table(name = "orders")
@NamedQuery(name = "Order.findAll", query = "SELECT o FROM Order o ORDER BY o.createdAt DESC")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String productName;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private double totalPrice;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public Order() {}

    public Order(String productName, int quantity) {
        this.productName = productName;
        this.quantity = quantity;
        this.status = "PENDING";
        this.createdAt = LocalDateTime.now();
    }

    // --- Getters and Setters ---

    public Long getId()                     { return id; }
    public String getProductName()          { return productName; }
    public int getQuantity()                { return quantity; }
    public double getTotalPrice()           { return totalPrice; }
    public String getStatus()               { return status; }
    public LocalDateTime getCreatedAt()     { return createdAt; }

    public void setTotalPrice(double totalPrice) { this.totalPrice = totalPrice; }
    public void setStatus(String status)         { this.status = status; }
}
