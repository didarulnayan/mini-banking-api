package com.minibank.security;

import java.io.IOException;
import java.time.Instant;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 401 and 403 errors are produced by the security filters BEFORE any controller runs,
 * so the GlobalExceptionHandler never sees them. This class gives them the same JSON
 * shape as every other error.
 *
 * <p>We first call Spring's standard bearer-token handlers: they set the status and the
 * standard {@code WWW-Authenticate} header (which says why a token was rejected).
 * Then we add a JSON body. The messages are fixed text, so nothing from the request
 * is echoed back.
 */
@Component
public class JsonSecurityErrorHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final BearerTokenAuthenticationEntryPoint entryPoint = new BearerTokenAuthenticationEntryPoint();
    private final BearerTokenAccessDeniedHandler accessDeniedHandler = new BearerTokenAccessDeniedHandler();

    /** No token, a malformed token, a bad signature or an expired token. */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        entryPoint.commence(request, response, authException);
        writeBody(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                "Authentication required: send a valid Bearer token");
    }

    /** A valid token, but the role is not allowed (e.g. a customer calling /admin). */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        accessDeniedHandler.handle(request, response, accessDeniedException);
        writeBody(response, HttpStatus.FORBIDDEN, "FORBIDDEN", "You are not allowed to do this");
    }

    private static void writeBody(HttpServletResponse response, HttpStatus status,
                                  String code, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("""
                {"detail":"%s","status":%d,"title":"%s","code":"%s","timestamp":"%s"}"""
                .formatted(detail, status.value(), status.getReasonPhrase(), code, Instant.now()));
    }
}
