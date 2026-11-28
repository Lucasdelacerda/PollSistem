package com.scrimet.polls.users.services;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.scrimet.polls.users.infrastructure.models.Users;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JwtServiceTest {
    @Test
    void issuedTokensExpireAfterOneHour() {
        SecretKey key = new SecretKeySpec(
                "test-secret-key-with-at-least-32-bytes".getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        JwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        Users user = new Users();
        user.setId(42L);
        user.setEmail("user@example.test");
        user.setName("Test user");

        Jwt token = decoder.decode(new JwtService(encoder).issueToken(user));

        assertEquals("42", token.getSubject());
        assertEquals(Duration.ofHours(1), Duration.between(token.getIssuedAt(), token.getExpiresAt()));
    }
}
