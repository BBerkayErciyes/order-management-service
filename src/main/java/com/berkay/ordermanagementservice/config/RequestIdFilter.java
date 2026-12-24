package com.berkay.ordermanagementservice.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/** Puts an id on every log line of a request and returns it, so a response can be matched to its logs. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter
{
    static final String HEADER = "X-Request-Id";
    static final String MDC_KEY = "requestId";

    /** Callers may send their own id, but not one that could fake log lines. */
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException
    {
        String id = request.getHeader(HEADER);
        if (id == null || !SAFE.matcher(id).matches())
        {
            id = UUID.randomUUID().toString();
        }

        response.setHeader(HEADER, id);
        MDC.put(MDC_KEY, id);
        try
        {
            filterChain.doFilter(request, response);
        }
        finally
        {
            MDC.remove(MDC_KEY);
        }
    }
}
