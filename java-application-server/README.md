# Per-deployment OpenTelemetry service.name in WildFly

## Problem

When multiple applications run in a single WildFly JVM, the Splunk Java agent sets
`service.name` once at JVM startup. All deployments share that single value, making
it impossible to distinguish traces by application in your observability backend.

## Solution: WildFly built-in OpenTelemetry subsystem

WildFly 27+ ships the `org.wildfly.extension.opentelemetry` module. Unlike a JVM-level
agent, this subsystem creates an isolated OpenTelemetry SDK instance **per deployment**.
Each deployment reads its own configuration from MicroProfile Config, allowing each WAR
to declare its own `service.name`.

### What changes

| Item                             | Before                            | After                                                       |
| -------------------------------- | --------------------------------- | ----------------------------------------------------------- |
| Instrumentation source           | Splunk Java agent (`-javaagent`)  | WildFly OpenTelemetry subsystem                             |
| `service.name` scope             | JVM-wide (one value for all apps) | Per-deployment                                              |
| Configuration location           | `standalone.conf`                 | `standalone.xml` + per-WAR `microprofile-config.properties` |
| Splunk Java agent                | Traces + JVM metrics              | **Removed**                                                 |
| JVM metrics source               | Splunk Java agent                 | OTel Collector Prometheus receiver                          |
| `Server-Timing` response headers | Splunk Java agent                 | Per-WAR JAX-RS `ContainerRequestFilter`                     |

### Summary of steps to implement

**WildFly (application server)**

1. Enable the OpenTelemetry subsystem in [`standalone.xml`](wildfly-39.0.1.Final/standalone/configuration/standalone.xml)
2. Remove the Splunk Java agent from [`standalone.conf`](wildfly-39.0.1.Final/bin/standalone.conf)

**Deployed applications**

3. Add per-deployment `service.name` via [`microprofile-config.properties`](app1/src/main/resources/META-INF/microprofile-config.properties)
4. Activate CDI in each WAR ([`beans.xml`](app1/src/main/webapp/WEB-INF/beans.xml))
5. Add `Server-Timing` response headers ([`ServerTimingFilter.java`](app1/src/main/java/com/example/app1/ServerTimingFilter.java))

**OTel Collector**

6. Check that the OTLP receiver has gRPC enabled (port 4317)
7. Add a Prometheus receiver to scrape WildFly's metrics endpoint ([`agent_config_debug.yaml`](../agent_config_debug.yaml))

**Build** 8. Build and redeploy

---

## WildFly (application server)

### Step 1 — Enable the OpenTelemetry subsystem in standalone.xml

**File:** [`wildfly-39.0.1.Final/standalone/configuration/standalone.xml`](wildfly-39.0.1.Final/standalone/configuration/standalone.xml)

Add the extension to the `<extensions>` block:

```xml
<extension module="org.wildfly.extension.opentelemetry"/>
```

Add the subsystem configuration (anywhere in the `<profile>` block):

```xml
<subsystem xmlns="urn:wildfly:opentelemetry:1.0">
    <exporter type="otlp" endpoint="http://localhost:4317"/>
    <span-processor type="batch"/>
    <sampler type="on"/>
</subsystem>
```

- `endpoint` must point to your OTel Collector OTLP gRPC receiver (default: 4317). WildFly's SmallRye OTel implementation uses gRPC (not HTTP) as its transport.
- `span-processor type="batch"` buffers and batches spans before export (recommended for production).
- `sampler type="on"` samples 100% of traces. Use `type="ratio" value="0.1"` to sample 10%.

---

### Step 2 — Remove the Splunk Java agent from standalone.conf

**File:** [`wildfly-39.0.1.Final/bin/standalone.conf`](wildfly-39.0.1.Final/bin/standalone.conf)

Remove the agent lines. No replacement JVM opts are needed — WildFly's built-in
metrics subsystem already exposes JVM metrics over HTTP (see Step 7).

```bash
# Remove these lines:
# JAVA_OPTS="$JAVA_OPTS -javaagent:/path/to/splunk-otel-javaagent.jar"
# JAVA_OPTS="$JAVA_OPTS -Dotel.service.name=wildfly ..."
```

> **Note:** Do NOT use `-Dcom.sun.management.jmxremote` with WildFly. It triggers
> JVM-level JMX initialization before WildFly's module system is ready, causing
> `WFLYLOG0078` and a fatal boot failure.

With the agent gone, `GlobalOpenTelemetry` is never claimed at JVM startup, so
WildFly's per-deployment SDK instances initialise without conflict.

---

## Deployed applications

### Step 3 — Add per-deployment service name via MicroProfile Config

**Files:** [`app1/src/main/resources/META-INF/microprofile-config.properties`](app1/src/main/resources/META-INF/microprofile-config.properties) · [`app2/src/main/resources/META-INF/microprofile-config.properties`](app2/src/main/resources/META-INF/microprofile-config.properties)

In each WAR, create `src/main/resources/META-INF/microprofile-config.properties`:

**app1:**

```properties
otel.service.name=app1
```

**app2:**

```properties
otel.service.name=app2
```

> If this file is absent, WildFly defaults the service name to the deployment filename
> (e.g. `app1.war` → `app1`). The explicit file makes the intent clear and is recommended.

> **Other OTel properties can be set here too.** MicroProfile Config is the standard
> way to configure any `otel.*` property per deployment. Useful additions include:
>
> ```properties
> otel.resource.attributes=service.version=1.2.0,deployment.environment=production
> ```
>
> `service.version` and `deployment.environment` are OpenTelemetry semantic convention
> resource attributes recommended for all services. They appear alongside `service.name`
> on every span and make it easy to filter traces by version or environment in your
> observability backend.

---

### Step 4 — Activate CDI in each WAR

**Files:** [`app1/src/main/webapp/WEB-INF/beans.xml`](app1/src/main/webapp/WEB-INF/beans.xml) · [`app2/src/main/webapp/WEB-INF/beans.xml`](app2/src/main/webapp/WEB-INF/beans.xml)

CDI (Contexts and Dependency Injection) is the Jakarta EE mechanism for managing
bean lifecycles and wiring components together at runtime. WildFly's OTel subsystem
registers its JAX-RS tracing filter as a CDI bean. Without CDI being active in the
deployment, the filter is never registered and no spans are produced.

Add `src/main/webapp/WEB-INF/beans.xml` to each WAR:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<beans xmlns="https://jakarta.ee/xml/ns/jakartaee"
       xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
       xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee https://jakarta.ee/xml/ns/jakartaee/beans_4_0.xsd"
       version="4.0"
       bean-discovery-mode="all">
</beans>
```

`bean-discovery-mode="all"` tells the CDI container to scan all classes in the
deployment for beans, including WildFly's subsystem-provided filter and any
`@WithSpan`-annotated CDI beans in your own code.

---

### Step 5 — Add Server-Timing response headers

**Files:** [`app1/pom.xml`](app1/pom.xml) · [`app2/pom.xml`](app2/pom.xml) · [`app1/.../ServerTimingFilter.java`](app1/src/main/java/com/example/app1/ServerTimingFilter.java) · [`app2/.../ServerTimingFilter.java`](app2/src/main/java/com/example/app2/ServerTimingFilter.java)

The Splunk Java agent automatically adds `Server-Timing` headers containing the trace
context, which browsers and APM tools use to correlate frontend and backend traces.
WildFly's built-in subsystem does not add these headers, so they must be replicated
manually via a JAX-RS filter.

#### Add opentelemetry-api dependency to each WAR's pom.xml

```xml
<!-- Provided by WildFly OpenTelemetry subsystem at runtime -->
<dependency>
    <groupId>io.opentelemetry</groupId>
    <artifactId>opentelemetry-api</artifactId>
    <version>1.40.0</version>
    <scope>provided</scope>
</dependency>
```

#### Create ServerTimingFilter.java in each WAR

```java
package com.example.app1; // adjust package per WAR

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.ext.Provider;

@Provider
@Priority(Priorities.USER)
public class ServerTimingFilter implements ContainerRequestFilter, ContainerResponseFilter {

    private static final String SPAN_CONTEXT_PROP = "otel.span.context";

    @Override
    public void filter(ContainerRequestContext requestContext) {
        SpanContext spanContext = Span.current().getSpanContext();
        if (spanContext.isValid()) {
            requestContext.setProperty(SPAN_CONTEXT_PROP, spanContext);
        }
    }

    @Override
    public void filter(ContainerRequestContext requestContext, ContainerResponseContext responseContext) {
        SpanContext spanContext = (SpanContext) requestContext.getProperty(SPAN_CONTEXT_PROP);
        if (spanContext != null) {
            String traceparent = "00-" + spanContext.getTraceId() + "-" + spanContext.getSpanId() + "-01";
            responseContext.getHeaders().add("Server-Timing", "traceparent;desc=\"" + traceparent + "\"");
            responseContext.getHeaders().add("Access-Control-Expose-Headers", "Server-Timing");
        }
    }
}
```

> **Why implement both interfaces?**
> WildFly's OTel response filter may end the active span before a plain
> `ContainerResponseFilter` runs, making `Span.current()` return a no-op span.
> By also implementing `ContainerRequestFilter` at `Priorities.USER` (which runs
> after the OTel request filter sets up the span), we capture the `SpanContext`
> while it is guaranteed to be valid and store it as a request property for use
> in the response phase.

The response will now include:

```
Server-Timing: traceparent;desc="00-<traceId>-<spanId>-01"
Access-Control-Expose-Headers: Server-Timing
```

---

## OTel Collector

### Step 6 — Check that the OTLP receiver has gRPC enabled

**File:** [`../agent_config_debug.yaml`](../agent_config_debug.yaml)

WildFly's SmallRye OTel implementation exports over **gRPC** (port 4317), not HTTP (4318).
Most default OTel Collector configurations — including the Splunk distribution — already
enable both protocols on these ports. Verify your collector config includes:

```yaml
receivers:
    otlp:
        protocols:
            grpc:
                endpoint: "0.0.0.0:4317"
            http:
                endpoint: "0.0.0.0:4318"
```

---

### Step 7 — Add a Prometheus receiver to scrape WildFly's metrics endpoint

**File:** [`../agent_config_debug.yaml`](../agent_config_debug.yaml)

WildFly's `metrics` subsystem already exposes JVM and server metrics in Prometheus
format at `http://localhost:9990/metrics` — no extra JVM opts or JARs required.

Add a `prometheus` receiver to your collector config and wire it into the metrics pipeline:

```yaml
receivers:
    prometheus/wildfly:
        config:
            scrape_configs:
                - job_name: wildfly
                  scrape_interval: 10s
                  static_configs:
                      - targets: ["localhost:9990"]
                  metrics_path: /metrics

service:
    pipelines:
        metrics:
            receivers: [otlp, prometheus/wildfly]
```

This provides JVM metrics (heap, GC, threads, class loading) plus WildFly subsystem
metrics (thread pools, datasources, deployments) with no additional dependencies.

---

## Step 8 — Build and redeploy

```bash
./build.sh
```

---

## Verification

Restart WildFly (picks up `standalone.xml` changes), then make a request:

```bash
curl http://localhost:8080/app1/otherservice
```

In the collector output you should now see **two separate ResourceSpans**, each with
a different `service.name`:

```
Resource attributes:
    -> service.name: Str(app1)   ← spans from app1

Resource attributes:
    -> service.name: Str(app2)   ← spans from app2
```

Trace context propagation (the parent/child span relationship) is preserved.

---

## Notes

- The WildFly OpenTelemetry subsystem instruments **all deployed WARs** automatically.
- JVM metrics (heap, GC, threads) are collected by scraping WildFly's built-in Prometheus metrics endpoint (`http://localhost:9990/metrics`) — no Java agent or extra JARs required.
- Do NOT use `-Dcom.sun.management.jmxremote` with WildFly; it breaks WildFly's logging subsystem boot.
- **The Splunk Java agent cannot coexist with this setup.** It claims `GlobalOpenTelemetry`
  at JVM startup even with `otel.sdk.disabled=true`, which prevents WildFly's per-deployment
  SDK instances from initialising. See the appendix for details. As an alternative for
  profiling, JDK Flight Recorder (JFR) is built into the JDK, requires no agent, and has
  zero OTel interaction: `-XX:StartFlightRecording=name=wildfly,settings=profile,disk=true,maxage=1h,filename=/tmp/wildfly-jfr`.
- **Manual instrumentation coexists with this setup.** Annotation-based instrumentation
  (`@WithSpan`, `@SpanAttribute`) works alongside the automatic JAX-RS tracing provided
  by the subsystem. Child spans created via annotations are correctly nested under the
  parent span opened by WildFly's tracing filter, and all spans share the same trace ID.
  See [`app2/src/main/java/com/example/app2/CalculationService.java`](app2/src/main/java/com/example/app2/CalculationService.java) for a working example:
  a CDI bean method annotated with `@WithSpan("simulate-calculation")` that records a
  span attribute via `@SpanAttribute("calculation.sleep_ms")`, invoked from `ValueResource`.

---

## Appendix — Profiling: Splunk agent incompatibility and JFR alternative

### Why the Splunk Java agent cannot be used

The Splunk Java agent is fundamentally incompatible with WildFly's per-deployment
OpenTelemetry subsystem. The root cause is `GlobalOpenTelemetry`:

- At JVM startup the agent always calls `GlobalOpenTelemetry.set()` — even when
  `otel.sdk.disabled=true`. It registers a disabled/no-op SDK instance as the global.
- WildFly's SmallRye OTel subsystem detects that `GlobalOpenTelemetry` is already set
  and defers to it instead of initialising its own per-deployment SDK instances.
- Result: no spans are produced, regardless of `otel.sdk.disabled` or
  `otel.instrumentation.common.default-enabled` settings.

There is no Splunk agent flag that prevents it from claiming `GlobalOpenTelemetry`.

If Splunk AlwaysOn Profiling is a hard requirement, the only compatible option is to
run each application in a separate WildFly instance so the Splunk agent can own the
full OTel stack per JVM.

### What each signal source does in this setup

| Signal               | Source                                                        |
| -------------------- | ------------------------------------------------------------- |
| Traces               | WildFly OpenTelemetry subsystem (per-deployment)              |
| JVM metrics          | OTel Collector Prometheus receiver → `localhost:9990/metrics` |
| Profiling (optional) | JDK Flight Recorder — no agent, no OTel interaction           |
