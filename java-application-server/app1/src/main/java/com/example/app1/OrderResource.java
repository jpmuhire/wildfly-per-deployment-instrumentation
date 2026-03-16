package com.example.app1;

import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

/**
 * Order Service — creates orders by calling app2's Pricing Service,
 * then persists the order with the calculated price.
 *
 * Trace flow:
 *   POST /orders → HTTP span (app1) → call app2/price → DB INSERT (app2) →
 *                  ← price response → DB INSERT (app1) ← response to client
 */
@Path("/orders")
@Produces(MediaType.APPLICATION_JSON)
public class OrderResource {

    @Inject
    EntityManager em;

    private static final String APP2_PRICE_URL = "http://localhost:8080/app2/price";

    /**
     * POST /app1/orders
     * Body: {"productName":"widget","quantity":3}
     *
     * Calls app2 to calculate the price, then saves the order.
     */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    public Response createOrder(OrderRequest req) {
        try {
            // 1. Call app2 Pricing Service (generates cross-service trace)
            HttpClient client = HttpClient.newHttpClient();
            String body = String.format(
                "{\"productName\":\"%s\",\"quantity\":%d}",
                req.productName, req.quantity);

            HttpRequest priceReq = HttpRequest.newBuilder()
                    .uri(URI.create(APP2_PRICE_URL))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> priceResp = client.send(priceReq, HttpResponse.BodyHandlers.ofString());

            if (priceResp.statusCode() != 200) {
                return Response.status(Response.Status.BAD_GATEWAY)
                        .entity("{\"error\":\"Pricing service returned " + priceResp.statusCode() + "\"}")
                        .build();
            }

            // 2. Parse total price from app2's response (simple JSON parse)
            double totalPrice = parsePrice(priceResp.body());

            // 3. Persist order (generates JPA/Hibernate DB span)
            Order order = new Order(req.productName, req.quantity);
            order.setTotalPrice(totalPrice);
            order.setStatus("CONFIRMED");
            em.persist(order);

            return Response.status(Response.Status.CREATED)
                    .entity(String.format(
                        "{\"id\":%d,\"productName\":\"%s\",\"quantity\":%d,\"totalPrice\":%.2f,\"status\":\"%s\"}",
                        order.getId(), order.getProductName(), order.getQuantity(),
                        order.getTotalPrice(), order.getStatus()))
                    .build();

        } catch (Exception e) {
            return Response.serverError()
                    .entity("{\"error\":\"" + e.getMessage() + "\"}")
                    .build();
        }
    }

    /**
     * GET /app1/orders — list all orders (generates DB SELECT span)
     */
    @GET
    @Transactional
    public Response listOrders() {
        List<Order> orders = em.createNamedQuery("Order.findAll", Order.class).getResultList();
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < orders.size(); i++) {
            Order o = orders.get(i);
            if (i > 0) sb.append(",");
            sb.append(String.format(
                "{\"id\":%d,\"productName\":\"%s\",\"quantity\":%d,\"totalPrice\":%.2f,\"status\":\"%s\"}",
                o.getId(), o.getProductName(), o.getQuantity(), o.getTotalPrice(), o.getStatus()));
        }
        sb.append("]");
        return Response.ok(sb.toString()).build();
    }

    /**
     * GET /app1/orders/{id} — get single order
     */
    @GET
    @Path("/{id}")
    @Transactional
    public Response getOrder(@PathParam("id") Long id) {
        Order o = em.find(Order.class, id);
        if (o == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("{\"error\":\"Order not found\"}").build();
        }
        return Response.ok(String.format(
            "{\"id\":%d,\"productName\":\"%s\",\"quantity\":%d,\"totalPrice\":%.2f,\"status\":\"%s\"}",
            o.getId(), o.getProductName(), o.getQuantity(), o.getTotalPrice(), o.getStatus()))
            .build();
    }

    private double parsePrice(String json) {
        // Simple extraction of "totalPrice":123.45 from JSON
        int idx = json.indexOf("\"totalPrice\":");
        if (idx < 0) idx = json.indexOf("\"total_price\":");
        if (idx < 0) return 0.0;
        String remainder = json.substring(idx);
        int colonIdx = remainder.indexOf(':');
        int endIdx = remainder.indexOf(',', colonIdx);
        if (endIdx < 0) endIdx = remainder.indexOf('}', colonIdx);
        return Double.parseDouble(remainder.substring(colonIdx + 1, endIdx).trim());
    }

    /** Simple DTO for incoming order request */
    public static class OrderRequest {
        public String productName;
        public int quantity;
    }
}
