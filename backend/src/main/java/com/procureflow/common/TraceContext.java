package com.procureflow.common;

import org.slf4j.MDC;

public final class TraceContext {

    public static final String MDC_KEY = "traceId";
    public static final String HEADER = "X-Trace-Id";

    private TraceContext() {
    }

    public static String traceId() {
        String id = MDC.get(MDC_KEY);
        return id == null ? "-" : id;
    }
}
