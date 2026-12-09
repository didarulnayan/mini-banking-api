package com.minibank;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point. {@code @SpringBootApplication} turns on auto-configuration and scans
 * this package (and sub-packages) for components such as controllers and services.
 * {@code @ConfigurationPropertiesScan} finds the {@code @ConfigurationProperties} records
 * (for example {@code JwtProperties}) and binds them from application.yml / environment.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class MiniBankingApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(MiniBankingApiApplication.class, args);
	}

}
