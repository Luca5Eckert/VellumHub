package com.vellumhub.auth.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

final class PkceS256Filter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if ("/oauth2/authorize".equals(request.getServletPath())
                && "code".equals(request.getParameter("response_type"))
                && !hasS256Challenge(request)) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "PKCE S256 required");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean hasS256Challenge(HttpServletRequest request) {
        if (!"S256".equals(request.getParameter("code_challenge_method"))) {
            return false;
        }
        String challenge = request.getParameter("code_challenge");
        return challenge != null && !challenge.isBlank();
    }
}
