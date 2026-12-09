package com.minibank.user;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The {@code app.admin.*} settings used to create the first administrator. */
@ConfigurationProperties(prefix = "app.admin")
public record AdminProperties(String email, String password, String fullName) {

    public boolean isConfigured() {
        return email != null && !email.isBlank() && password != null && !password.isBlank();
    }
}
