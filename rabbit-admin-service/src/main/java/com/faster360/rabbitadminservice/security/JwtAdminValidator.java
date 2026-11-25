package com.faster360.rabbitadminservice.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Autentica y autoriza el acceso a la API de administración: el JWT debe estar firmado por
 * Google Cloud Identity Platform (ver {@link GoogleJwtVerifier}) y la cuenta debe estar entre las
 * administradoras (rol ADMIN).
 */
@Component
public class JwtAdminValidator {

    public enum Result { OK, UNAUTHENTICATED, FORBIDDEN }

    public record Outcome(Result result, String email, String reason) {
        static Outcome ok(String email) { return new Outcome(Result.OK, email, null); }
        static Outcome unauthenticated(String reason) { return new Outcome(Result.UNAUTHENTICATED, null, reason); }
        static Outcome forbidden(String email, String reason) { return new Outcome(Result.FORBIDDEN, email, reason); }
    }

    private final GoogleJwtVerifier verifier;
    private final Set<String> adminEmails;

    public JwtAdminValidator(GoogleJwtVerifier verifier,
                             @Value("${faster360.security.admin-emails}") String adminEmails) {
        this.verifier = verifier;
        this.adminEmails = Arrays.stream(adminEmails.split(","))
                .map(s -> s.trim().toLowerCase())
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }

    public Outcome validate(String token) {
        GoogleJwtVerifier.Claims claims;
        try {
            claims = verifier.verify(token);
        } catch (GoogleJwtVerifier.InvalidTokenException e) {
            return Outcome.unauthenticated(e.getMessage());
        }
        if (!adminEmails.contains(claims.email())) {
            return Outcome.forbidden(claims.email(), "La cuenta no tiene rol de administrador");
        }
        return Outcome.ok(claims.email());
    }
}
