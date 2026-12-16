package com.example.estateestimator.common;

import org.slf4j.MDC;

/** Единые имена trace ID для MDC, HTTP-заголовка и ответа API. */
public final class TraceContext {

    public static final String MDC_KEY = "traceId";
    public static final String HEADER = "X-Trace-Id";
    public static final String REQUEST_ATTRIBUTE = TraceContext.class.getName() + ".traceId";

    private TraceContext() {
    }

    public static String current() {
        return MDC.get(MDC_KEY);
    }
}
