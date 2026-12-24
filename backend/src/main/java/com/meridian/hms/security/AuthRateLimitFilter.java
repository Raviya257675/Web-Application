package com.meridian.hms.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.meridian.hms.common.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Slows down password and code guessing: a fixed number of attempts per visitor, page and minute. */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> PATHS = Set.of("/api/auth/login", "/api/auth/register", "/api/auth/register/verify",
            "/api/auth/register/resend", "/api/auth/password/forgot", "/api/auth/password/reset");

    private record Window(long start, int count) {
    }

    private final Map<String, Window> windows = new HashMap<>();
    private final ObjectMapper mapper;
    private final int limit;

    public AuthRateLimitFilter(ObjectMapper mapper, @Value("${app.rate-limit.auth-per-minute}") int limit) {
        this.mapper = mapper;
        this.limit = limit;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod()) || !PATHS.contains(path(request));
    }

    /** The decoded path, so that an encoded address cannot slip past the limit. */
    private static String path(HttpServletRequest request) {
        return request.getServletPath() + (request.getPathInfo() == null ? "" : request.getPathInfo());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (allowed(request.getRemoteAddr() + " " + path(request))) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(429);
        response.setHeader("Retry-After", "60");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(response.getWriter(), ApiResponse.fail("RATE_LIMITED", "Too many attempts. Please wait a minute and try again."));
    }

    private synchronized boolean allowed(String key) {
        long now = System.currentTimeMillis();
        if (windows.size() > 5000) {
            windows.values().removeIf(w -> now - w.start() >= 60_000);
        }
        Window window = windows.get(key);
        if (window == null || now - window.start() >= 60_000) {
            window = new Window(now, 0);
        }
        windows.put(key, new Window(window.start(), window.count() + 1));
        return window.count() < limit;
    }
}
