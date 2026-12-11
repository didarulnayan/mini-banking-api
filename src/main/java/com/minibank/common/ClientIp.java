package com.minibank.common;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * The IP address of the client making the current HTTP request, used by the audit log and
 * the login rate limiter.
 *
 * <p>This is the servlet's remote address. X-Forwarded-For is NOT read here: anyone can send
 * that header. When the app runs behind a proxy that overwrites it (as Vercel and hosting
 * platforms do), setting {@code server.forward-headers-strategy=framework} makes Spring replace
 * the remote address with the forwarded client address before this code runs.
 */
public final class ClientIp {

    private ClientIp() {
    }

    /** The client IP, or null outside an HTTP request (e.g. at startup). */
    public static String current() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servlet) {
            return servlet.getRequest().getRemoteAddr();
        }
        return null;
    }
}
