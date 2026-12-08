package com.karan.studysessiontracker.security;

import jakarta.servlet.http.HttpServletRequest;

/** Where a request came from, recorded with sessions and audit entries. */
public record ClientInfo(String ipAddress, String userAgent) {

    public static final ClientInfo UNKNOWN = new ClientInfo(null, null);

    public static ClientInfo from(HttpServletRequest request) {
        String agent = request.getHeader("User-Agent");
        if (agent != null && agent.length() > 255) {
            agent = agent.substring(0, 255);
        }
        return new ClientInfo(request.getRemoteAddr(), agent);
    }
}
