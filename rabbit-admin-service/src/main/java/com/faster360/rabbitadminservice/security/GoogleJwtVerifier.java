package com.faster360.rabbitadminservice.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.security.Signature;
import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Verifica criptográficamente un ID token emitido por Google Cloud Identity Platform:
 * firma RS256 contra las claves públicas (JWKS) de Google, y los claims exp, iat, iss, aud, sub,
 * email y el tenant multi-inquilino (firebase.tenant). Falla cerrado ante cualquier duda.
 */
@Component
public class GoogleJwtVerifier {

    public record Claims(String email, String tenant, String subject) { }

    public static class InvalidTokenException extends Exception {
        public InvalidTokenException(String message) { super(message); }
    }

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final long CLOCK_SKEW_SECONDS = 60;

    private final JwksProvider keys;
    private final String projectId;
    private final Set<String> allowedTenants;
    private final Clock clock;

    @Autowired
    public GoogleJwtVerifier(JwksProvider keys,
                             @Value("${faster360.security.firebase-project-id:cloud-511800}") String projectId,
                             @Value("${faster360.security.allowed-tenants:OmarNieto-npke9,SergioVelasquez-dnfj9}") String allowedTenants) {
        this(keys, projectId, allowedTenants, Clock.systemUTC());
    }

    GoogleJwtVerifier(JwksProvider keys, String projectId, String allowedTenants, Clock clock) {
        this.keys = keys;
        this.projectId = projectId;
        this.allowedTenants = Arrays.stream(allowedTenants.split(","))
                .map(String::trim).filter(t -> !t.isEmpty()).collect(Collectors.toSet());
        this.clock = clock;
    }

    public Claims verify(String token) throws InvalidTokenException {
        if (token == null || token.isBlank()) {
            throw new InvalidTokenException("Token ausente");
        }
        String[] parts = token.split("\\.", -1);
        if (parts.length != 3 || parts[0].isEmpty() || parts[1].isEmpty() || parts[2].isEmpty()) {
            throw new InvalidTokenException("Estructura JWT inválida");
        }

        JsonNode header;
        JsonNode payload;
        byte[] signature;
        try {
            header = json(parts[0]);
            payload = json(parts[1]);
            signature = Base64.getUrlDecoder().decode(parts[2]);
        } catch (Exception e) {
            throw new InvalidTokenException("Token no procesable");
        }

        // Solo RS256: se rechazan 'none', HS256 y cualquier otro (evita confusión de algoritmo)
        if (!"RS256".equals(text(header, "alg"))) {
            throw new InvalidTokenException("Algoritmo de firma no aceptado");
        }
        String kid = text(header, "kid");
        if (kid.isEmpty()) {
            throw new InvalidTokenException("Token sin 'kid'");
        }
        PublicKey key = keys.find(kid);
        if (key == null) {
            throw new InvalidTokenException("Clave de firma desconocida");
        }
        boolean signatureOk;
        try {
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initVerify(key);
            sig.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
            signatureOk = sig.verify(signature);
        } catch (Exception e) {
            signatureOk = false;
        }
        if (!signatureOk) {
            throw new InvalidTokenException("Firma inválida");
        }

        long now = clock.instant().getEpochSecond();
        if (!payload.path("exp").isNumber() || now > payload.path("exp").longValue()) {
            throw new InvalidTokenException("Token expirado o sin 'exp'");
        }
        if (!payload.path("iat").isNumber() || payload.path("iat").longValue() > now + CLOCK_SKEW_SECONDS) {
            throw new InvalidTokenException("Token con 'iat' inválido");
        }
        if (!("https://securetoken.google.com/" + projectId).equals(text(payload, "iss"))) {
            throw new InvalidTokenException("Emisor no confiable");
        }
        if (!projectId.equals(text(payload, "aud"))) {
            throw new InvalidTokenException("Audiencia no válida");
        }
        String subject = text(payload, "sub");
        if (subject.isEmpty()) {
            throw new InvalidTokenException("Token sin 'sub'");
        }
        String email = text(payload, "email").trim().toLowerCase();
        if (email.isEmpty() || !email.contains("@")) {
            throw new InvalidTokenException("Token sin 'email'");
        }
        if (payload.has("email_verified") && !payload.get("email_verified").asBoolean(false)) {
            throw new InvalidTokenException("Correo no verificado");
        }
        String tenant = text(payload.path("firebase"), "tenant");
        if (!allowedTenants.contains(tenant)) {
            throw new InvalidTokenException("Tenant no autorizado");
        }
        return new Claims(email, tenant, subject);
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.path(field);
        return v.isTextual() ? v.textValue() : "";
    }

    private static JsonNode json(String segment) throws Exception {
        return MAPPER.readTree(new String(Base64.getUrlDecoder().decode(segment), StandardCharsets.UTF_8));
    }
}
