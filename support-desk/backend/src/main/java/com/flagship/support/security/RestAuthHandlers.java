package com.flagship.support.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flagship.support.error.Problems;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** Renders 401/403 from the security filter chain in the same RFC 7807 format as the API. */
@Component
public class RestAuthHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper mapper;

    public RestAuthHandlers(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public void commence(HttpServletRequest req, HttpServletResponse res, AuthenticationException ex)
            throws IOException {
        res.setHeader("WWW-Authenticate", "Bearer");
        write(req, res, Problems.of(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                "Authentication is required or the token is invalid/expired"));
    }

    @Override
    public void handle(HttpServletRequest req, HttpServletResponse res, AccessDeniedException ex)
            throws IOException {
        write(req, res, Problems.of(HttpStatus.FORBIDDEN, "FORBIDDEN", "You do not have permission for this action"));
    }

    private void write(HttpServletRequest req, HttpServletResponse res, ProblemDetail pd) throws IOException {
        pd.setInstance(java.net.URI.create(req.getRequestURI()));
        res.setStatus(pd.getStatus());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(res.getOutputStream(), pd);
    }
}
