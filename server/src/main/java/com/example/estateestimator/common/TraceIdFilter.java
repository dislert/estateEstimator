package com.example.estateestimator.common;

import java.io.IOException;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Назначает UUID каждому HTTP-запросу, кладёт его в MDC и отдаёт клиенту
 * в заголовке X-Trace-Id. Тот же ID попадает в ApiError и серверные логи.
 */
public class TraceIdFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TraceIdFilter.class);

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // При error-dispatch переиспользуем traceId исходного запроса, чтобы
        // заголовок и тело ошибки ссылались на одну и ту же трассировку.
        Object existing = request.getAttribute(TraceContext.REQUEST_ATTRIBUTE);
        String traceId = existing instanceof String value && !value.isBlank()
                ? value
                : UUID.randomUUID().toString();
        MDC.put(TraceContext.MDC_KEY, traceId);
        request.setAttribute(TraceContext.REQUEST_ATTRIBUTE, traceId);
        response.setHeader(TraceContext.HEADER, traceId);

        try {
            filterChain.doFilter(request, response);
            if (response.getStatus() >= 500) {
                log.error("Request {} {} failed with status {} [traceId={}]",
                        request.getMethod(), request.getRequestURI(), response.getStatus(), traceId);
            }
        } catch (ServletException | IOException | RuntimeException e) {
            log.error("Request {} {} failed [traceId={}]",
                    request.getMethod(), request.getRequestURI(), traceId, e);
            throw e;
        } finally {
            MDC.remove(TraceContext.MDC_KEY);
        }
    }
}
