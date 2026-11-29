package com.ulo.common.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    /** Paths whose query strings must NEVER be logged (approval tokens, etc.) */
    private static final Set<String> QUERY_REDACTED_PATHS = Set.of(
            "/public/approve"
    );

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long startTime = System.currentTimeMillis();
        String method = request.getMethod();
        String uri = request.getRequestURI();

        // Build safe request description — never log query strings for sensitive paths
        String requestDesc;
        if (shouldRedactQuery(uri)) {
            requestDesc = method + " " + uri + " [query redacted]";
        } else {
            String query = request.getQueryString();
            requestDesc = query != null ? method + " " + uri + "?" + query : method + " " + uri;
        }

        log.info(">>> {}", requestDesc);

        try {
            filterChain.doFilter(request, response);
        } finally {
            long duration = System.currentTimeMillis() - startTime;
            log.info("<<< {} {} {}ms", requestDesc, response.getStatus(), duration);
        }
    }

    private boolean shouldRedactQuery(String uri) {
        for (String path : QUERY_REDACTED_PATHS) {
            if (uri.contains(path)) {
                return true;
            }
        }
        return false;
    }
}
