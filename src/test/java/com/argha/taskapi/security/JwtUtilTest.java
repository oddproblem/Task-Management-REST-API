package com.argha.taskapi.security;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTest {

    private static final String SECRET = Base64.getEncoder().encodeToString(new byte[48]);

    @Test
    void roundTrip_keepsSubjectAndRole() {
        JwtUtil jwt = new JwtUtil(SECRET, 60_000);
        String token = jwt.generateToken("a@test.com", "ADMIN");

        assertTrue(jwt.isTokenValid(token));
        assertEquals("a@test.com", jwt.extractEmail(token));
        assertEquals("ADMIN", jwt.extractRole(token));
    }

    @Test
    void tokenSignedWithAnotherKey_isInvalid() {
        JwtUtil issuer = new JwtUtil(Base64.getEncoder().encodeToString("another-key-another-key-another-key!".getBytes()), 60_000);
        JwtUtil verifier = new JwtUtil(SECRET, 60_000);

        assertFalse(verifier.isTokenValid(issuer.generateToken("a@test.com", "USER")));
    }

    @Test
    void expiredToken_isInvalid() {
        JwtUtil jwt = new JwtUtil(SECRET, -1_000);
        assertFalse(jwt.isTokenValid(jwt.generateToken("a@test.com", "USER")));
    }

    @Test
    void shortSecret_isRejectedAtStartup() {
        String tooShort = Base64.getEncoder().encodeToString(new byte[16]);
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> new JwtUtil(tooShort, 60_000));
        assertTrue(ex.getMessage().contains("at least 32 bytes"));
    }

    @Test
    void nonBase64Secret_isRejectedAtStartup() {
        assertThrows(IllegalStateException.class, () -> new JwtUtil("not base64 !!!", 60_000));
    }
}
