package com.example.app2;

import io.opentelemetry.instrumentation.annotations.SpanAttribute;
import io.opentelemetry.instrumentation.annotations.WithSpan;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Enhanced pricing calculation service with @WithSpan instrumentation.
 * Simulates variable-latency price lookups and discount calculations.
 *
 * Each method generates a child span visible in Splunk APM under service.name=app2.
 * The CDI interceptor backing these annotations is registered by WildFly's
 * SmallRye OpenTelemetry subsystem — no extra configuration is required.
 */
@ApplicationScoped
public class CalculationService {

    // Simple product catalog with base prices
    private static final Map<String, Double> CATALOG = Map.of(
        "widget",      9.99,
        "gadget",     24.99,
        "gizmo",      14.50,
        "doohickey",   7.25,
        "thingamajig", 19.99
    );

    /**
     * Look up the unit price for a product.
     * Simulates a slow catalog lookup (30-150ms).
     */
    @WithSpan("lookup-unit-price")
    public double lookupPrice(@SpanAttribute("product.name") String productName) {
        simulateLatency(30, 150);
        return CATALOG.getOrDefault(productName.toLowerCase(), 5.00);
    }

    /**
     * Apply discount based on quantity (bulk pricing).
     * Simulates discount engine processing (20-100ms).
     */
    @WithSpan("apply-discount")
    public double applyDiscount(
            @SpanAttribute("pricing.unit_price") double unitPrice,
            @SpanAttribute("pricing.quantity") int quantity) {
        simulateLatency(20, 100);
        double discount = 1.0;
        if (quantity >= 100) discount = 0.80;       // 20% off
        else if (quantity >= 50) discount = 0.90;   // 10% off
        else if (quantity >= 10) discount = 0.95;   // 5% off
        return Math.round(unitPrice * quantity * discount * 100.0) / 100.0;
    }

    /**
     * Full price calculation pipeline: lookup → discount → total.
     * Generates a parent span wrapping the two child spans above.
     */
    @WithSpan("calculate-total-price")
    public PriceResult calculateTotal(
            @SpanAttribute("order.product") String productName,
            @SpanAttribute("order.quantity") int quantity) {
        double unitPrice = lookupPrice(productName);
        double totalPrice = applyDiscount(unitPrice, quantity);
        return new PriceResult(unitPrice, totalPrice);
    }

    /** Backward compatibility — original method from the demo */
    @WithSpan("simulate-calculation")
    public long calculate(@SpanAttribute("calculation.sleep_ms") long sleepMs) {
        try { Thread.sleep(sleepMs); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return sleepMs;
    }

    public static long randomSleepMs() {
        return ThreadLocalRandom.current().nextLong(50, 301);
    }

    private void simulateLatency(int minMs, int maxMs) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(minMs, maxMs + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Simple result holder */
    public static class PriceResult {
        public final double unitPrice;
        public final double totalPrice;
        public PriceResult(double unitPrice, double totalPrice) {
            this.unitPrice = unitPrice;
            this.totalPrice = totalPrice;
        }
    }
}
