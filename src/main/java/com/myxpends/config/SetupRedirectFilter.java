package com.myxpends.config;

import com.myxpends.service.UserAccountService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Until the account exists, sends every request to /setup; afterwards, closes /setup.
 * Registered only inside the security filter chain (not a @Component, so it never runs twice).
 */
public class SetupRedirectFilter extends OncePerRequestFilter {

    private final UserAccountService userAccountService;

    public SetupRedirectFilter(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Request URI, not servlet path: the servlet path is empty under MockMvc and some servlet mappings.
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean setupPage = path.equals("/setup");
        boolean hasUser = userAccountService.hasAnyUser();
        if (!hasUser && path.startsWith("/api/")) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "No account yet: open /setup");
            return;
        }
        if (!hasUser && !setupPage && !path.equals("/error") && !path.equals("/favicon.svg")) {
            response.sendRedirect(request.getContextPath() + "/setup");
            return;
        }
        if (hasUser && setupPage) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }
        chain.doFilter(request, response);
    }
}
