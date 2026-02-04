package com.fnb.tracking.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@Order(1)
public class RequestLoggingFilter implements Filter {
    
    private static final Logger logger = LoggerFactory.getLogger(RequestLoggingFilter.class);

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        String requestURI = httpRequest.getRequestURI();
        String method = httpRequest.getMethod();
        
        // Log ALL POST requests (to catch sign-off and other endpoints)
        if ("POST".equals(method)) {
            System.err.println("==========================================");
            System.err.println("=== REQUEST FILTER: POST REQUEST ===");
            System.err.println("Method: " + method);
            System.err.println("URI: " + requestURI);
            System.err.println("Query String: " + (httpRequest.getQueryString() != null ? httpRequest.getQueryString() : "null"));
            System.err.println("Content Type: " + httpRequest.getContentType());
            System.err.println("Has Auth Header: " + (httpRequest.getHeader("Authorization") != null ? "YES" : "NO"));
            if (requestURI.contains("/sign-off")) {
                System.err.println("*** THIS IS A SIGN-OFF REQUEST ***");
            }
            System.err.println("==========================================");
            logger.info("==========================================");
            logger.info("=== REQUEST FILTER: POST REQUEST ===");
            logger.info("Method: {}", method);
            logger.info("URI: {}", requestURI);
            logger.info("Query String: {}", httpRequest.getQueryString() != null ? httpRequest.getQueryString() : "null");
            logger.info("Content Type: {}", httpRequest.getContentType());
            logger.info("Has Auth Header: {}", httpRequest.getHeader("Authorization") != null ? "YES" : "NO");
            if (requestURI.contains("/sign-off")) {
                logger.info("*** THIS IS A SIGN-OFF REQUEST ***");
            }
            logger.info("==========================================");
        }
        
        chain.doFilter(request, response);
    }
}

