package com.example.app1;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * GET http://localhost:8080/app1/otherservice
 * Calls app2, receives "TWO", and echoes it back to the caller.
 */
@Path("/otherservice")
public class OtherServiceResource {

    // Context root matches the WAR filename: app2.war -> /app2
    private static final String APP2_URL = "http://localhost:8080/app2/value";

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public Response callApp2() {
        try {
            HttpClient client = HttpClient.newHttpClient();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(APP2_URL))
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            return Response.ok("Response from app2: " + response.body()).build();

        } catch (Exception e) {
            return Response.serverError()
                    .entity("Failed to reach app2: " + e.getMessage())
                    .build();
        }
    }
}
