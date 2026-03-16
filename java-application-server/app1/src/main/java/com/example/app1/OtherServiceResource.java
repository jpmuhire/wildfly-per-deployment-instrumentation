package com.example.app1;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * GET http://localhost:8080/app1/otherservice
 * Calls app2, receives "TWO", and echoes it back to the caller.
 *
 * Uses Jakarta REST Client (ClientBuilder) instead of java.net.http.HttpClient
 * so that WildFly's OTel subsystem auto-injects the traceparent header,
 * linking app1 and app2 spans in the Splunk APM service map.
 */
@Path("/otherservice")
public class OtherServiceResource {

    // Context root matches the WAR filename: app2.war -> /app2
    private static final String APP2_URL = "http://localhost:8080/app2/value";

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public Response callApp2() {
        Client client = ClientBuilder.newClient();
        try {
            String body = client.target(APP2_URL)
                    .request(MediaType.TEXT_PLAIN)
                    .get(String.class);

            return Response.ok("Response from app2: " + body).build();

        } catch (Exception e) {
            return Response.serverError()
                    .entity("Failed to reach app2: " + e.getMessage())
                    .build();
        } finally {
            client.close();
        }
    }
}
