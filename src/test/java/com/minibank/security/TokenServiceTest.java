package com.minibank.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

import com.minibank.user.Role;
import com.minibank.user.User;

/**
 * Checks the full token round trip with the real encoder and decoder:
 * a token we issue verifies, an edited token does not, an expired one does not.
 */
class TokenServiceTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes());
    private static final JwtProperties PROPERTIES =
            new JwtProperties(SECRET, Duration.ofMinutes(30), "mini-banking-api");

    private final JwtConfig config = new JwtConfig();
    private final SecretKey key = config.jwtSigningKey(PROPERTIES);
    private final JwtDecoder decoder = config.jwtDecoder(key, PROPERTIES);

    private TokenService tokenServiceAt(Instant now) {
        return new TokenService(config.jwtEncoder(key), PROPERTIES, Clock.fixed(now, ZoneOffset.UTC));
    }

    private static User customerWithId(long id) {
        User user = new User("Ayesha", "ayesha@example.com", "hash", Role.CUSTOMER);
        ReflectionTestUtils.setField(user, "id", id); // the database would normally set this
        return user;
    }

    @Test
    void issuedTokenVerifiesAndCarriesUserIdAndRole() {
        String token = tokenServiceAt(Instant.now()).issue(customerWithId(42)).value();

        Jwt jwt = decoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("CUSTOMER");
        assertThat(CurrentUser.id(jwt)).isEqualTo(42L);
    }

    @Test
    void tamperedTokenIsRejected() {
        String token = tokenServiceAt(Instant.now()).issue(customerWithId(42)).value();
        String[] parts = token.split("\\.");
        // Swap in a payload claiming to be an ADMIN, keeping the original signature.
        String forgedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
                new String(Base64.getUrlDecoder().decode(parts[1])).replace("CUSTOMER", "ADMIN").getBytes());
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThatThrownBy(() -> decoder.decode(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        Instant twoHoursAgo = Instant.now().minus(Duration.ofHours(2));
        String token = tokenServiceAt(twoHoursAgo).issue(customerWithId(42)).value();

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretIsRejectedAtStartup() {
        String tooShort = Base64.getEncoder().encodeToString("only-16-bytes!!!".getBytes());

        assertThatThrownBy(() -> JwtConfig.toSigningKey(tooShort))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }
}
