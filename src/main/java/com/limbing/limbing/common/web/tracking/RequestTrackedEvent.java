package com.limbing.limbing.common.web.tracking;

import java.time.Instant;
import java.util.Map;

public record RequestTrackedEvent(
        String requestId,
        Long userId,
        String role,
        String method,
        String path,
        String routePattern,
        Map<String, String> pathVariables,
        String queryString,
        String contentType,
        byte[] rawBody,
        BodyOmittedReason bodyOmittedReason,
        int status,
        long durationMs,
        String userAgent,
        Map<String, String> clientMeta,
        Instant occurredAt
) {
    public RequestTrackedEvent {
        pathVariables = pathVariables == null ? Map.of() : Map.copyOf(pathVariables);
        clientMeta = clientMeta == null ? Map.of() : Map.copyOf(clientMeta);
        rawBody = rawBody == null ? null : rawBody.clone();
    }

    @Override
    public byte[] rawBody() {
        return rawBody == null ? null : rawBody.clone();
    }
}
