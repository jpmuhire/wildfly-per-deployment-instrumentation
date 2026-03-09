package com.example.app1;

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
