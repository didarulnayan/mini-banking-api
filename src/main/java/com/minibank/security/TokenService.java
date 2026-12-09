package com.minibank.security;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.minibank.user.User;

/**
 * Creates signed access tokens after a successful login.
 *
 * <p>A JWT has three Base64 parts separated by dots: header.payload.signature.
 * The payload (claims) is readable by anyone, so it holds only non-secret facts:
 * who the user is, their role and when the token expires. The signature proves
 * the server created it and nobody changed it.
 */
@Service
public class TokenService {

    private final JwtEncoder jwtEncoder;
    private final JwtProperties properties;
    private final Clock clock;

    public TokenService(JwtEncoder jwtEncoder, JwtProperties properties, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    public IssuedToken issue(User user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.expiration());

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())               // "iss": who created it
                .subject(String.valueOf(user.getId()))     // "sub": which user
                .issuedAt(now)                             // "iat"
                .expiresAt(expiresAt)                      // "exp": rejected after this
                .id(UUID.randomUUID().toString())          // "jti": unique token id
                .claim("email", user.getEmail())
                .claim(JwtConfig.ROLE_CLAIM, user.getRole().name())
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, expiresAt, properties.expiration().toSeconds());
    }

    public record IssuedToken(String value, Instant expiresAt, long expiresInSeconds) {
    }
}
