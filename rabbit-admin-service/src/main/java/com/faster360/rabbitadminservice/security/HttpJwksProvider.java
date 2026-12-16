package com.faster360.rabbitadminservice.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Descarga las claves públicas de firma de Identity Platform / Firebase Auth (formato JWK) y las
 * guarda en memoria. Se renuevan cada hora, o (como máximo una vez por minuto) si llega un 'kid'
 * desconocido, para tolerar la rotación de claves de Google.
 */
@Component
public class HttpJwksProvider implements JwksProvider {

    private static final Logger log = LoggerFactory.getLogger(HttpJwksProvider.class);
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final long TTL_MS = 60 * 60 * 1000L;
    private static final long MIN_RETRY_MS = 60 * 1000L;

    private final String url;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private Map<String, PublicKey> cache = Map.of();
    private long fetchedAt = 0;
    private long lastAttempt = 0;

    public HttpJwksProvider(@Value("${faster360.security.jwks-url:https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com}") String url) {
        this.url = url;
    }

    @Override
    public synchronized PublicKey find(String kid) {
        long now = System.currentTimeMillis();
        boolean stale = now - fetchedAt > TTL_MS;
        boolean unknown = !cache.containsKey(kid);
        if ((stale || unknown) && now - lastAttempt > MIN_RETRY_MS) {
            lastAttempt = now;
            refresh(now);
        }
        return cache.get(kid);
    }

    private void refresh(long now) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5)).GET().build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                log.warn("No se pudieron obtener las claves JWKS: HTTP {}", res.statusCode());
                return;
            }
            cache = parse(res.body());
            fetchedAt = now;
            log.info("Claves JWKS actualizadas: {} claves", cache.size());
        } catch (Exception e) {
            log.warn("No se pudieron obtener las claves JWKS: {}", e.getMessage());
        }
    }

    static Map<String, PublicKey> parse(String jwks) throws Exception {
        Map<String, PublicKey> out = new HashMap<>();
        JsonNode keys = MAPPER.readTree(jwks).path("keys");
        KeyFactory kf = KeyFactory.getInstance("RSA");
        for (JsonNode k : keys) {
            if (!"RSA".equals(k.path("kty").textValue()) || !k.path("kid").isTextual()) {
                continue;
            }
            BigInteger n = new BigInteger(1, Base64.getUrlDecoder().decode(k.path("n").textValue()));
            BigInteger e = new BigInteger(1, Base64.getUrlDecoder().decode(k.path("e").textValue()));
            out.put(k.path("kid").textValue(), kf.generatePublic(new RSAPublicKeySpec(n, e)));
        }
        return out;
    }
}
