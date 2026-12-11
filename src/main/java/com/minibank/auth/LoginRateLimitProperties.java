package com.minibank.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limits on FAILED sign-ins within a time window (app.login-rate-limit.* in application.yml).
 *
 * @param maxFailuresPerEmail failed attempts for one email before it is paused; protects one user
 * @param maxFailuresPerIp    failed attempts from one IP before it is paused; stops one attacker
 *                            trying many emails
 * @param window              how long failures are remembered
 */
@ConfigurationProperties("app.login-rate-limit")
public record LoginRateLimitProperties(int maxFailuresPerEmail, int maxFailuresPerIp, Duration window) {
}
