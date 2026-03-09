package com.example.app2;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * GET http://localhost:8080/app2/value
 * Returns HTTP 200 with body "TWO" after a simulated calculation.
 */
@Path("/value")
public class ValueResource {

    @Inject
    CalculationService calculationService;

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public Response getValue() {
        long sleepMs = CalculationService.randomSleepMs();
        calculationService.calculate(sleepMs);
        return Response.ok("TWO").build();
    }
}
