package com.faster360.orderservice.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Autentica la petición con un JWT firmado por Google Cloud Identity Platform (firma RS256, iss,
 * aud, exp, tenant; ver {@link GoogleJwtVerifier}) y le asigna un rol según la configuración:
 * ADMIN y OPERADOR por lista de correos; cualquier otra cuenta autenticada es CLIENTE.
 */
@Component
public class JwtTokenValidator {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenValidator.class);

    private final GoogleJwtVerifier verifier;
    private final Set<String> adminEmails;
    private final Set<String> operatorEmails;

    public JwtTokenValidator(GoogleJwtVerifier verifier,
                             @Value("${faster360.security.admin-emails:om.nieto@duocuc.cl}") String adminEmails,
                             @Value("${faster360.security.operator-emails:}") String operatorEmails) {
        this.verifier = verifier;
        this.adminEmails = parse(adminEmails);
        this.operatorEmails = parse(operatorEmails);
    }

    private static Set<String> parse(String csv) {
        return Arrays.stream(csv.split(","))
                .map(s -> s.trim().toLowerCase())
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }

    public Optional<AuthenticatedUser> authenticate(String token) {
        try {
            GoogleJwtVerifier.Claims c = verifier.verify(token);
            Role role = adminEmails.contains(c.email()) ? Role.ADMIN
                    : operatorEmails.contains(c.email()) ? Role.OPERADOR : Role.CLIENTE;
            return Optional.of(new AuthenticatedUser(c.email(), c.tenant(), role));
        } catch (GoogleJwtVerifier.InvalidTokenException e) {
            log.warn("JWT rechazado: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
