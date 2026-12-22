package org.minijira.taskapi.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    private static final int CLIENT_ERROR_MIN_STATUS = 400;
    private static final int SERVER_ERROR_MIN_STATUS = 500;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long start = System.currentTimeMillis();
        boolean completed = false;
        try {
            filterChain.doFilter(request, response);
            completed = true;
        } finally {
            long durationMs = System.currentTimeMillis() - start;
            // On an unhandled exception the server sets the 500 status only after this filter
            int status = completed ? response.getStatus() : HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
            log.atLevel(levelFor(status))
                    .addKeyValue("httpMethod", request.getMethod())
                    .addKeyValue("path", request.getRequestURI())
                    .addKeyValue("status", status)
                    .addKeyValue("durationMs", durationMs)
                    .log("{} {} -> {} in {} ms", request.getMethod(), request.getRequestURI(), status, durationMs);
        }
    }

    private static Level levelFor(int status) {
        if (status >= SERVER_ERROR_MIN_STATUS) {
            return Level.ERROR;
        }
        if (status >= CLIENT_ERROR_MIN_STATUS) {
            return Level.WARN;
        }
        return Level.INFO;
    }
}
