package com.example.jira.security;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    // These paths can be used without a token.
    // /ws is the WebSocket door: a browser cannot send a header there,
    // so the token is checked later, inside the STOMP CONNECT message.
    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/",
            "/health",
            "/api/users/login",
            "/api/users/signup",
            "/api/users/confirm-email",
            "/ws");

    private final TokenChecker tokenChecker;

    public JwtAuthFilter(TokenChecker tokenChecker) {
        this.tokenChecker = tokenChecker;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {

        // Browser pre-flight requests and public paths are always allowed
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())
                || PUBLIC_PATHS.contains(request.getRequestURI())) {
            chain.doFilter(request, response);
            return;
        }

        Map<String, String> claims = null;
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            claims = tokenChecker.check(header.substring(7));
        }

        if (claims == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType("application/json");
            response.getWriter().write("{\"status\":401,\"message\":\"Please log in again\"}");
            return;
        }

        // Controllers can read who is calling from these attributes
        request.setAttribute("userId", claims.get("id"));
        request.setAttribute("userEmail", claims.get("email"));
        request.setAttribute("userRole", claims.get("role"));

        chain.doFilter(request, response);
    }
}