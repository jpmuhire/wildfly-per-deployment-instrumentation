package com.example.app1;

import jakarta.ws.rs.ApplicationPath;
import jakarta.ws.rs.core.Application;

/**
 * Activates JAX-RS with a root path of "/".
 * Endpoints are therefore available directly at their @Path values
 * relative to the WAR context root:
 *   http://localhost:8080/app1/test
 *   http://localhost:8080/app1/otherservice
 */
@ApplicationPath("/")
public class RestApplication extends Application {
}
