package com.meridian.hms.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Makes getRemoteAddr() return the visitor instead of the host's proxy. The header is read only when
 * APP_CLIENT_IP_HEADER names one that the host itself sets, because visitors can forge any other.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ClientIpFilter extends OncePerRequestFilter {

    private final String header;

    public ClientIpFilter(@Value("${app.client-ip-header}") String header) {
        this.header = header.strip();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String value = header.isEmpty() ? null : request.getHeader(header);
        if (value == null || !value.strip().matches("[0-9a-fA-F:.]{3,45}")) {
            chain.doFilter(request, response);
            return;
        }
        String address = value.strip();
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override
            public String getRemoteAddr() {
                return address;
            }
        }, response);
    }
}
