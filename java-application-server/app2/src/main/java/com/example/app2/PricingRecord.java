package com.example.app2;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * JPA entity for pricing calculations.
 * Stored in H2 via ExampleDS — Hibernate operations are auto-instrumented
 * by WildFly's OTel subsystem under service.name=app2.
 */
@Entity
@Table(name = "pricing_records")
@NamedQuery(name = "PricingRecord.findAll", query = "SELECT p FROM PricingRecord p ORDER BY p.calculatedAt DESC")
public class PricingRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String productName;

    @Column(nullable = false)
    private double unitPrice;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private double totalPrice;

    @Column(nullable = false)
    private long calculationTimeMs;

    @Column(nullable = false)
    private LocalDateTime calculatedAt;

    public PricingRecord() {}

    public PricingRecord(String productName, double unitPrice, int quantity, double totalPrice, long calculationTimeMs) {
        this.productName = productName;
        this.unitPrice = unitPrice;
        this.quantity = quantity;
        this.totalPrice = totalPrice;
        this.calculationTimeMs = calculationTimeMs;
        this.calculatedAt = LocalDateTime.now();
    }

    // --- Getters ---

    public Long getId()              { return id; }
    public String getProductName()   { return productName; }
    public double getUnitPrice()     { return unitPrice; }
    public int getQuantity()         { return quantity; }
    public double getTotalPrice()    { return totalPrice; }
    public long getCalculationTimeMs() { return calculationTimeMs; }
    public LocalDateTime getCalculatedAt() { return calculatedAt; }
}
