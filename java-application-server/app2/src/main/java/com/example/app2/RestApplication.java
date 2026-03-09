package com.example.app2;

import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Application;

/**
 * Activates JAX-RS. Endpoint is available at:
 *   http://localhost:8080/app2/value
 */
@ApplicationPath("/")
public class RestApplication extends Application {
}
