package com.example.app2;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

/**
 * Pricing Service — calculates prices using the enhanced CalculationService
 * and persists pricing records to H2.
 *
 * Trace flow (when called from app1):
 *   HTTP span (app2) → @WithSpan "calculate-total-price"
 *                       → @WithSpan "lookup-unit-price"
 *                       → @WithSpan "apply-discount"
 *                     → DB INSERT span (Hibernate)
 */
@Path("/price")
@Produces(MediaType.APPLICATION_JSON)
public class PricingResource {

    @Inject
    CalculationService calculationService;

    @Inject
    EntityManager em;

    /**
     * POST /app2/price
     * Body: {"productName":"widget","quantity":3}
     *
     * Returns: {"unitPrice":9.99,"totalPrice":29.97,"calculationTimeMs":185}
     */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response calculatePrice(PriceRequest req) {
        long start = System.currentTimeMillis();

        // Multi-step calculation with @WithSpan instrumentation
        CalculationService.PriceResult result =
                calculationService.calculateTotal(req.productName, req.quantity);

        long elapsed = System.currentTimeMillis() - start;

        // Persist pricing record (generates DB span)
        PricingRecord record = new PricingRecord(
                req.productName, result.unitPrice, req.quantity,
                result.totalPrice, elapsed);
        em.persist(record);

        return Response.ok(String.format(
            "{\"unitPrice\":%.2f,\"totalPrice\":%.2f,\"calculationTimeMs\":%d}",
            result.unitPrice, result.totalPrice, elapsed))
            .build();
    }

    /**
     * GET /app2/prices — list all pricing calculations
     */
    @GET
    @Path("/history")
    @Transactional
    public Response listPrices() {
        List<PricingRecord> records = em.createNamedQuery("PricingRecord.findAll", PricingRecord.class)
                .getResultList();
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < records.size(); i++) {
            PricingRecord r = records.get(i);
            if (i > 0) sb.append(",");
            sb.append(String.format(
                "{\"id\":%d,\"productName\":\"%s\",\"unitPrice\":%.2f,\"quantity\":%d,\"totalPrice\":%.2f,\"calculationTimeMs\":%d}",
                r.getId(), r.getProductName(), r.getUnitPrice(), r.getQuantity(),
                r.getTotalPrice(), r.getCalculationTimeMs()));
        }
        sb.append("]");
        return Response.ok(sb.toString()).build();
    }

    /** Simple DTO for incoming price request */
    public static class PriceRequest {
        public String productName;
        public int quantity;
    }
}
