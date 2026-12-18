package com.restaurantwebsite.backend.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

// Locks every endpoint the public website does not need behind the
// X-Admin-Key header, compared against the ADMIN_API_KEY env variable.
//
// Public (what the website itself calls):
//   GET  /api/menu/**, GET /api/gallery
//   POST /api/pickup-orders, POST /api/reservations
// Everything else under /api/ needs the key: /api/admin/**, reading or
// deleting customer orders and reservations, adding/removing gallery images.
//
// If ADMIN_API_KEY is not set, those endpoints stay locked (fail closed) —
// they hold customers' names and phone numbers.
@Component
@Slf4j
public class AdminKeyFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Admin-Key";

    private final byte[] expectedKey;

    public AdminKeyFilter(@Value("${ADMIN_API_KEY:}") String adminKey) {
        this.expectedKey = adminKey.isBlank() ? null : adminKey.getBytes(StandardCharsets.UTF_8);
        if (expectedKey == null) {
            log.warn("ADMIN_API_KEY is not set - admin endpoints are locked for everyone.");
        }
    }

    static boolean isPublic(String method, String path) {
        if ("OPTIONS".equalsIgnoreCase(method) || !path.startsWith("/api/")) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method)) {
            return path.equals("/api/menu") || path.startsWith("/api/menu/") || path.equals("/api/gallery");
        }
        if ("POST".equalsIgnoreCase(method)) {
            return path.equals("/api/pickup-orders") || path.equals("/api/reservations");
        }
        return false;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return isPublic(request.getMethod(), request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER_NAME);
        // Constant-time comparison, so the key can't be guessed by timing responses.
        if (expectedKey != null && provided != null
                && MessageDigest.isEqual(expectedKey, provided.getBytes(StandardCharsets.UTF_8))) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"Missing or invalid admin key\"}");
    }
}
