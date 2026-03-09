package com.example.app2;

import io.opentelemetry.instrumentation.annotations.SpanAttribute;
import io.opentelemetry.instrumentation.annotations.WithSpan;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.concurrent.ThreadLocalRandom;

/**
 * CDI bean demonstrating annotation-based OpenTelemetry manual instrumentation.
 *
 * @WithSpan creates a child span scoped to the method call. The span name
 * matches the value passed to the annotation ("simulate-calculation").
 *
 * @SpanAttribute on a parameter automatically records the argument value
 * as a span attribute, keyed by the annotation value.
 *
 * The CDI interceptor backing these annotations is registered by WildFly's
 * SmallRye OpenTelemetry subsystem — no extra configuration is required.
 */
@ApplicationScoped
public class CalculationService {

    /**
     * Simulates a variable-duration calculation (50–300 ms random sleep).
     *
     * @param sleepMs duration recorded on the span as "calculation.sleep_ms"
     * @return the sleep duration used
     */
    @WithSpan("simulate-calculation")
    public long calculate(@SpanAttribute("calculation.sleep_ms") long sleepMs) {
        try {
            Thread.sleep(sleepMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return sleepMs;
    }

    public static long randomSleepMs() {
        return ThreadLocalRandom.current().nextLong(50, 301);
    }
}
