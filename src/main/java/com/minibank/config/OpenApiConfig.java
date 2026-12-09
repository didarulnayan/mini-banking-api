package com.minibank.config;

import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;

/**
 * Swagger / OpenAPI setup. springdoc scans the controllers and builds the API
 * description at /v3/api-docs; Swagger UI at /swagger-ui.html renders it.
 *
 * <p>The SecurityScheme named "bearerAuth" adds the "Authorize" button: paste the
 * accessToken from /auth/login there and Swagger sends it on protected requests.
 */
@Configuration
@OpenAPIDefinition(info = @Info(
        title = "Mini Banking API",
        version = "v1",
        description = "Banking REST API with JWT authentication and role-based access"))
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT")
public class OpenApiConfig {
}
